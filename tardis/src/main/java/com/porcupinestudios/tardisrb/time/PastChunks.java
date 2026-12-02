package com.porcupinestudios.tardisrb.time;

import com.porcupinestudios.tardisrb.TardisRB;

import com.porcupinestudios.ringbearer.api.record.BlockChange;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * A past world's chunks, kept at the past's moment from the block recorder. A new chunk is made by the source
 * dimension's generator (the land as it was made) and then every block the recorder knows about is set to what it was
 * at the moment: the {@code before} of its first change after the moment, else the {@code after} of its last change
 * up to it (and a container gets its contents before that later change). Every {@code due_every} ticks the loaded
 * chunks are brought on to the moment as it moves, the changes that came due set around the crew, except where the
 * crew has changed the past themselves. Each chunk remembers the moment it was brought to, in its own saved data.
 */
final class PastChunks {
    private static final String TAG = "tardis_rb_past_moment";

    /** One past level's chunk bookkeeping. */
    private static final class State {
        final Long2LongOpenHashMap applied = new Long2LongOpenHashMap();
        final LongOpenHashSet edited = new LongOpenHashSet();
    }

    private static final Map<ResourceKey<Level>, State> STATES = new ConcurrentHashMap<>();

    private PastChunks() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && PastWorlds.isPast(level.dimension())
                    && e.getChunk() instanceof LevelChunk chunk) {
                if (e.isNewChunk()) {
                    fill(level, chunk);
                } else {
                    bringOn(level, chunk, true);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((ChunkDataEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel level && PastWorlds.isPast(level.dimension())) {
                State s = STATES.get(level.dimension());
                if (s != null) {
                    synchronized (s) {
                        long k = e.getChunk().getPos().toLong();
                        if (s.applied.containsKey(k)) {
                            e.getData().putLong(TAG, s.applied.get(k));
                        }
                    }
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((ChunkDataEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && PastWorlds.isPast(level.dimension())
                    && e.getData().contains(TAG)) {
                State s = state(level.dimension());
                synchronized (s) {
                    s.applied.put(e.getChunk().getPos().toLong(), e.getData().getLong(TAG));
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            int every = Math.max(1, PastTuning.get().dueEvery());
            if (e.getServer().getTickCount() % every == 0) {
                tick(e.getServer());
            }
        });
        // the crew's own changes to a past are theirs: changes coming due don't overwrite them
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
            if (!e.isCanceled() && e.getLevel() instanceof ServerLevel l) {
                edited(l, e.getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.EntityPlaceEvent e) -> {
            if (!e.isCanceled() && e.getLevel() instanceof ServerLevel l) {
                edited(l, e.getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((ExplosionEvent.Detonate e) -> {
            if (e.getLevel() instanceof ServerLevel l) {
                e.getAffectedBlocks().forEach(p -> edited(l, p));
            }
        });
    }

    static void forget(ResourceKey<Level> key) {
        STATES.remove(key);
    }

    /** Marks a block of a past as changed by the crew (changes coming due leave it alone). */
    static void edited(ServerLevel level, BlockPos pos) {
        if (PastWorlds.isPast(level.dimension())) {
            State s = state(level.dimension());
            synchronized (s) {
                s.edited.add(pos.asLong());
            }
        }
    }

    private static State state(ResourceKey<Level> key) {
        return STATES.computeIfAbsent(key, k -> new State());
    }

    /** Sets a new chunk to the past's moment. */
    static void fill(ServerLevel level, LevelChunk chunk) {
        MinecraftServer server = level.getServer();
        Optional<PastWorlds.Info> info = PastWorlds.info(server, level.dimension());
        if (info.isEmpty()) {
            return;
        }
        long moment = info.get().moment(TimeTravel.now(server));
        ChunkPos cp = chunk.getPos();
        // two questions, not one: a block in a recorder loop is answered by the loop's last beat up to the moment and
        // its first beat after it (a whole loop's beats in one list would be too many)
        BlockLog log = BlockLog.get(server);
        Map<BlockPos, BlockState> state = new HashMap<>();
        Map<BlockPos, CompoundTag> data = new HashMap<>();
        Map<BlockPos, Boolean> settled = new HashMap<>();
        for (BlockChange c : log.changes(info.get().source(), cp, 0, moment)) {
            state.put(c.pos(), c.after());
        }
        for (BlockChange c : log.changes(info.get().source(), cp, moment + 1, Long.MAX_VALUE)) {
            if (settled.putIfAbsent(c.pos(), true) == null) {
                state.put(c.pos(), c.before()); // the first change after the moment: what it was then
                if (c.beforeData() != null) {
                    data.put(c.pos(), c.beforeData());
                }
            }
        }
        ServerLevel present = server.getLevel(info.get().source());
        state.forEach((pos, s) -> {
            CompoundTag d = data.get(pos);
            if (d == null && s.hasBlockEntity() && !settled.containsKey(pos) && present != null
                    && present.isLoaded(pos)) {
                // unchanged since the moment: it holds what the present's holds
                BlockEntity now = present.getBlockEntity(pos);
                try {
                    d = now == null ? null : now.saveWithoutMetadata(server.registryAccess());
                } catch (RuntimeException ex) { // a block entity that can't save (a book too long...) stays empty
                    TardisRB.LOG.warn("Past {}: could not copy the block entity at {}: {}", level.dimension()
                            .location(), pos, ex.getMessage() == null ? ex : ex.getMessage().lines().findFirst()
                            .orElse(""));
                    d = null;
                }
            }
            if (chunk.getBlockState(pos) != s || d != null) {
                put(level, chunk, pos, s, d);
            }
        });
        chunk.setUnsaved(true);
        State s = state(level.dimension());
        synchronized (s) {
            s.applied.put(cp.toLong(), moment);
        }
    }

    /**
     * Sets a block of a chunk being loaded straight into its section, with its light, heightmaps and block entity: no
     * block updates, no {@code onPlace}/{@code onRemove} (a chest would spill, a neighbour's chunk would be asked for
     * while this one is still loading, and that waits forever).
     */
    private static void put(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState state,
            @Nullable CompoundTag data) {
        int index = chunk.getSectionIndex(pos.getY());
        if (index < 0 || index >= chunk.getSections().length) {
            return;
        }
        net.minecraft.world.level.chunk.LevelChunkSection section = chunk.getSection(index);
        boolean wasEmpty = section.hasOnlyAir();
        section.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
        if (wasEmpty != section.hasOnlyAir()) {
            level.getChunkSource().getLightEngine().updateSectionStatus(pos, section.hasOnlyAir());
        }
        for (var e : chunk.getHeightmaps()) {
            e.getValue().update(pos.getX() & 15, pos.getY(), pos.getZ() & 15, state);
        }
        level.getChunkSource().getLightEngine().checkBlock(pos);
        chunk.removeBlockEntity(pos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock eb) {
            BlockEntity be = eb.newBlockEntity(pos, state);
            if (be != null) {
                if (data != null) {
                    be.loadWithComponents(data, level.registryAccess());
                }
                chunk.addAndRegisterBlockEntity(be);
            }
        }
    }

    /** Brings a loaded chunk on from the moment it was at to the past's moment now. */
    static int bringOn(ServerLevel level, LevelChunk chunk, boolean loading) {
        MinecraftServer server = level.getServer();
        Optional<PastWorlds.Info> info = PastWorlds.info(server, level.dimension());
        if (info.isEmpty()) {
            return 0;
        }
        long moment = info.get().moment(TimeTravel.now(server));
        State s = state(level.dimension());
        long from;
        synchronized (s) {
            long k = chunk.getPos().toLong();
            if (!s.applied.containsKey(k)) {
                s.applied.put(k, moment); // made before we kept count: as it is
                return 0;
            }
            from = s.applied.get(k);
            if (from >= moment) {
                return 0;
            }
            s.applied.put(k, moment);
        }
        int n = 0;
        for (BlockChange c : BlockLog.get(server).changes(info.get().source(), chunk.getPos(), from + 1, moment)) {
            boolean mine;
            synchronized (s) {
                mine = s.edited.contains(c.pos().asLong());
            }
            if (!mine && level.getBlockState(c.pos()) != c.after()) {
                if (loading) {
                    put(level, chunk, c.pos(), c.after(), null); // mid-load: no updates (see put)
                } else {
                    level.setBlock(c.pos(), c.after(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
                n++;
            }
        }
        return n;
    }

    private static void tick(MinecraftServer server) {
        for (PastWorlds.Info info : PastWorlds.all(server)) {
            ServerLevel level = server.getLevel(info.key());
            State s = STATES.get(info.key());
            if (level == null || s == null || level.players().isEmpty()) {
                continue;
            }
            long[] keys;
            synchronized (s) {
                keys = s.applied.keySet().toLongArray();
            }
            for (long k : keys) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(k), ChunkPos.getZ(k));
                if (chunk != null) {
                    bringOn(level, chunk, false);
                }
            }
        }
    }

    /** The moment a past chunk was brought to (tests), or null. */
    @Nullable
    static Long applied(ResourceKey<Level> key, ChunkPos pos) {
        State s = STATES.get(key);
        if (s == null) {
            return null;
        }
        synchronized (s) {
            return s.applied.containsKey(pos.toLong()) ? s.applied.get(pos.toLong()) : null;
        }
    }
}
