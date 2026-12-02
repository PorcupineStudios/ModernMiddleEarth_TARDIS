package com.porcupinestudios.tardisrb.time.gear;

import com.porcupinestudios.ringbearer.api.record.BlockChange;
import com.porcupinestudios.ringbearer.api.record.BlockLog;
import com.porcupinestudios.ringbearer.api.record.EntityLog;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The Chrono-Glasses' view of the past (the 1.7.10 PastView, rebuilt on the shared API's block recorder): round the
 * wearer, the blocks as they were at a playhead are sent to their client to be drawn over the present's (collisions,
 * clicks and light stay the present's), with the recorded creatures and players as ghosts. The playhead plays,
 * pauses, rewinds and fast-forwards; playing into the present ends the view, as do taking the glasses off and
 * leaving the dimension.
 *
 * <p>The server keeps, per viewer, the blocks that differ from the present ({@link View#over}): a chunk coming into
 * view is worked out from the first change after the playhead at each block ({@code changes(head+1, ...)}); moving the
 * playhead only looks at the changes it passes; the present's own new changes are taken in every
 * {@code refresh_ticks}.
 */
public final class PastView {
    /** A viewer's state. */
    static final class View {
        final ResourceKey<Level> dim;
        long head;
        int speed;
        int resume;
        ChunkPos centre;
        final LongOpenHashSet loaded = new LongOpenHashSet();
        final LongArrayList queue = new LongArrayList();
        /** Section key -> block index -> state id of the past, where it differs from the present. */
        final Long2ObjectOpenHashMap<Int2IntOpenHashMap> over = new Long2ObjectOpenHashMap<>();
        /** Changes to send this tick: section key -> block index -> state id (-1 present). */
        final Long2ObjectOpenHashMap<Int2IntOpenHashMap> delta = new Long2ObjectOpenHashMap<>();
        final LongOpenHashSet replaced = new LongOpenHashSet();
        long seen;
        int age;
        boolean reset;
        final int radius;
        final int loadPerTick;
        /** Steered by something else (a passage through time): no glasses, no keys, no present, no readout. */
        final boolean scripted;

        View(ResourceKey<Level> dim, long head, int speed, int radius, int loadPerTick, boolean scripted) {
            this.dim = dim;
            this.head = head;
            this.speed = speed;
            this.resume = speed;
            this.radius = radius;
            this.loadPerTick = loadPerTick;
            this.scripted = scripted;
        }
    }

    private static final Map<UUID, View> VIEWS = new HashMap<>();

    private PastView() {}

    public static boolean viewing(ServerPlayer player) {
        return VIEWS.containsKey(player.getUUID());
    }

    /** The playhead of a viewer, if they are looking. */
    public static Optional<Long> head(ServerPlayer player) {
        View v = VIEWS.get(player.getUUID());
        return v == null ? Optional.empty() : Optional.of(v.head);
    }

    public static boolean wearing(ServerPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof ChronoGlassesItem;
    }

    /** Why a player can't look into the past here, or empty. */
    static Optional<Component> refused(ServerPlayer player) {
        if (!GearTuning.get().glasses().enabled()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.glasses.off",
                    "The Chrono-Glasses don't work in this world"));
        }
        if (!wearing(player)) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.glasses.wear",
                    "Wear the Chrono-Glasses to look into the past"));
        }
        ServerLevel level = player.serverLevel();
        if (PastWorlds.isPast(level.dimension()) || PastWorlds.timeless(player.server, level)
                || TimeTravel.timeOf(player).isPresent()) {
            return Optional.of(Component.translatableWithFallback("tardis_rb.glasses.timeless",
                    "The lenses show nothing here: there is no recorded past to see"));
        }
        return Optional.empty();
    }

    /** Starts (or moves) a player's view to a moment. */
    public static void start(ServerPlayer player, long moment) {
        Optional<Component> no = refused(player);
        if (no.isPresent()) {
            player.displayClientMessage(no.get(), true);
            return;
        }
        long now = TimeTravel.now(player.server);
        long head = Math.max(0, Math.min(moment, now));
        if (head >= now - TardisContent.tuning().timeTravel().presentWithin()) {
            stop(player, Component.translatableWithFallback("tardis_rb.glasses.present",
                    "That moment is the present"));
            return;
        }
        GearTuning.Glasses g = GearTuning.get().glasses();
        View old = VIEWS.get(player.getUUID());
        if (old != null && old.scripted) {
            return; // on the way through time: the passage has the lenses
        }
        if (old != null && old.dim.equals(player.level().dimension())) {
            old.head = head;
            old.reset = true;
            return;
        }
        View v = new View(player.level().dimension(), head, g.playIndex(), g.radius(), g.loadPerTick(), false);
        v.seen = now;
        VIEWS.put(player.getUUID(), v);
        sendView(player, v);
    }

    /**
     * Shows a player the past of {@code dim}'s record round them from {@code head}, steered by {@link #steer} (a
     * passage through time plays it as a timelapse). Replaces any view they had; works in a past too ({@code dim} is
     * then its present: what is shown is told against the blocks of the level they stand in).
     */
    public static void script(ServerPlayer player, ResourceKey<Level> dim, long head, int radius, int loadPerTick) {
        if (VIEWS.containsKey(player.getUUID())) {
            end(player);
        }
        View v = new View(dim, head, 0, radius, loadPerTick, true);
        v.seen = TimeTravel.now(player.server);
        VIEWS.put(player.getUUID(), v);
    }

    /** Moves a scripted view's playhead (see {@link #script}). */
    public static void steer(ServerPlayer player, long head) {
        View v = VIEWS.get(player.getUUID());
        if (v != null && v.scripted) {
            move(BlockLog.get(player.server), player.serverLevel(), v, Math.max(0, head));
        }
    }

    /** Ends a player's view without a word (the past goes from their client). */
    public static void end(ServerPlayer player) {
        if (VIEWS.remove(player.getUUID()) != null) {
            PacketDistributor.sendToPlayer(player, TimeNet.View.OFF);
            PacketDistributor.sendToPlayer(player, new TimeNet.Overlay(true, List.of()));
            PacketDistributor.sendToPlayer(player, TimeNet.Ghosts.NONE);
        }
    }

    /** Whether a player's view is steered by something else (see {@link #script}). */
    public static boolean scripted(ServerPlayer player) {
        View v = VIEWS.get(player.getUUID());
        return v != null && v.scripted;
    }

    /** Moves a viewer's playhead to a moment, changing only the blocks between (a jump on the timeline). */
    public static void seek(ServerPlayer player, long moment) {
        View v = VIEWS.get(player.getUUID());
        if (v == null || v.scripted) {
            return;
        }
        long now = TimeTravel.now(player.server);
        move(BlockLog.get(player.server), player.serverLevel(), v, Math.max(0, Math.min(now, moment)));
        flush(player, v);
        sendView(player, v);
    }

    /** What a viewer sees of the past at a block: the past's state where it differs from the present. */
    public static Optional<BlockState> pastAt(ServerPlayer player, BlockPos pos) {
        View v = VIEWS.get(player.getUUID());
        Int2IntOpenHashMap sec = v == null ? null : v.over.get(SectionPos.asLong(pos));
        return sec == null || !sec.containsKey(index(pos)) ? Optional.empty()
                : Optional.of(Block.stateById(sec.get(index(pos))));
    }

    /** Ends a player's view (nothing happens if they aren't looking). */
    public static void stop(ServerPlayer player, Component why) {
        View v = VIEWS.get(player.getUUID());
        if (v != null && !v.scripted && VIEWS.remove(player.getUUID()) != null) {
            PacketDistributor.sendToPlayer(player, TimeNet.View.OFF);
            PacketDistributor.sendToPlayer(player, new TimeNet.Overlay(true, List.of()));
            PacketDistributor.sendToPlayer(player, TimeNet.Ghosts.NONE);
            player.displayClientMessage(why, true);
        }
    }

    /** The playhead's keys: slower (-1), faster (+1), pause or play (0). */
    public static void speed(ServerPlayer player, int step) {
        View v = VIEWS.get(player.getUUID());
        if (v == null || v.scripted) {
            return;
        }
        List<Integer> speeds = GearTuning.get().glasses().speeds();
        int paused = speeds.indexOf(0);
        if (step == 0) {
            if (v.speed == paused) {
                v.speed = v.resume == paused ? GearTuning.get().glasses().playIndex() : v.resume;
            } else {
                v.resume = v.speed;
                v.speed = paused >= 0 ? paused : v.speed;
            }
        } else {
            v.speed = Math.max(0, Math.min(speeds.size() - 1, v.speed + step));
        }
        sendView(player, v);
    }

    static void forget(UUID player) {
        VIEWS.remove(player);
    }

    // ---------------------------------------------------------------- ticking

    static void tick(MinecraftServer server) {
        if (VIEWS.isEmpty()) {
            return;
        }
        GearTuning.Glasses g = GearTuning.get().glasses();
        long now = TimeTravel.now(server);
        for (UUID id : List.copyOf(VIEWS.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            View v = VIEWS.get(id);
            if (p == null) {
                VIEWS.remove(id);
                continue;
            }
            if (!v.scripted && (!p.level().dimension().equals(v.dim) || refused(p).isPresent())) {
                stop(p, refused(p).orElse(Component.translatableWithFallback("tardis_rb.glasses.ended",
                        "The past fades from the lenses")));
                continue;
            }
            tick(p, v, g, now);
        }
    }

    private static void tick(ServerPlayer p, View v, GearTuning.Glasses g, long now) {
        ServerLevel level = p.serverLevel();
        BlockLog log = BlockLog.get(p.server);
        v.age++;
        if (v.reset) {
            v.reset = false;
            for (long section : v.over.keySet()) {
                v.replaced.add(section);
                v.delta.put(section, new Int2IntOpenHashMap());
            }
            v.over.clear();
            v.loaded.clear();
            v.queue.clear();
            v.centre = null;
            v.seen = now;
        }
        recentre(p, v);
        for (int i = 0; i < v.loadPerTick && !v.queue.isEmpty(); i++) {
            long c = v.queue.removeLong(0);
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c));
            if (chunk == null) {
                continue; // not loaded here: it comes back when the wearer walks on
            }
            load(log, level, v, chunk);
            v.loaded.add(c);
        }
        int speed = v.scripted ? 0 : g.speeds().get(Math.min(v.speed, g.speeds().size() - 1));
        if (speed != 0 && v.age % g.stepTicks() == 0) {
            long to = Math.max(0, Math.min(now, v.head + (long) speed * g.stepTicks()));
            if (to >= now - TardisContent.tuning().timeTravel().presentWithin()) {
                flush(p, v);
                stop(p, Component.translatableWithFallback("tardis_rb.glasses.caught_up",
                        "The past has caught up with the present"));
                return;
            }
            move(log, level, v, to);
        }
        if (!v.scripted && v.age % g.refreshTicks() == 0 && now > v.seen) {
            present(log, level, v, now);
        }
        flush(p, v);
        if (g.ghosts() && v.age % g.ghostEvery() == 0) {
            ghosts(p, v, g);
        }
        if (!v.scripted && v.age % 10 == 0) {
            sendView(p, v);
        }
    }

    /** Keeps the chunks round the wearer in view: new ones queued nearest first, far ones dropped. */
    private static void recentre(ServerPlayer p, View v) {
        ChunkPos at = p.chunkPosition();
        if (at.equals(v.centre)) {
            return;
        }
        v.centre = at;
        int r = v.radius;
        LongOpenHashSet want = new LongOpenHashSet();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                want.add(ChunkPos.asLong(at.x + dx, at.z + dz));
            }
        }
        for (long c : v.loaded.toLongArray()) {
            if (!want.contains(c)) {
                v.loaded.remove(c);
                dropChunk(v, c);
            }
        }
        v.queue.clear();
        List<Long> todo = new ArrayList<>();
        for (long c : want) {
            if (!v.loaded.contains(c)) {
                todo.add(c);
            }
        }
        todo.sort((a, b) -> Long.compare(dist(at, a), dist(at, b)));
        todo.forEach(v.queue::add);
    }

    private static long dist(ChunkPos at, long c) {
        long dx = ChunkPos.getX(c) - at.x;
        long dz = ChunkPos.getZ(c) - at.z;
        return dx * dx + dz * dz;
    }

    private static void dropChunk(View v, long chunk) {
        int cx = ChunkPos.getX(chunk);
        int cz = ChunkPos.getZ(chunk);
        for (long section : v.over.keySet().toLongArray()) {
            if (SectionPos.x(section) == cx && SectionPos.z(section) == cz) {
                v.over.remove(section);
                v.replaced.add(section);
                v.delta.put(section, new Int2IntOpenHashMap());
            }
        }
    }

    /** A chunk comes into view: each block as the first change after the playhead found it. */
    private static void load(BlockLog log, ServerLevel level, View v, LevelChunk chunk) {
        Map<BlockPos, BlockState> first = new HashMap<>();
        for (BlockChange c : log.changes(v.dim, chunk.getPos(), v.head + 1, Long.MAX_VALUE)) {
            first.putIfAbsent(c.pos(), c.before());
        }
        first.forEach((pos, s) -> set(v, pos, s, chunk.getBlockState(pos)));
    }

    /** Moves the playhead, changing only the blocks whose changes it passes. */
    private static void move(BlockLog log, ServerLevel level, View v, long to) {
        if (to == v.head) {
            return;
        }
        boolean forward = to > v.head;
        long from = forward ? v.head + 1 : to + 1;
        long until = forward ? to : v.head;
        for (long c : v.loaded) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c));
            if (chunk == null) {
                continue;
            }
            Map<BlockPos, BlockState> then = new HashMap<>();
            for (BlockChange ch : log.changes(v.dim, chunk.getPos(), from, until)) {
                if (forward) {
                    then.put(ch.pos(), ch.after()); // the last change up to the new playhead
                } else {
                    then.putIfAbsent(ch.pos(), ch.before()); // the first change after it
                }
            }
            then.forEach((pos, s) -> set(v, pos, s, chunk.getBlockState(pos)));
        }
        v.head = to;
    }

    /**
     * The present changed since {@code v.seen}: a block the past didn't differ at differs now (its past is the new
     * change's before); a block it differed at keeps its past, unless the present is now the same.
     */
    private static void present(BlockLog log, ServerLevel level, View v, long now) {
        for (long c : v.loaded) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(c), ChunkPos.getZ(c));
            if (chunk == null) {
                continue;
            }
            Map<BlockPos, BlockState> before = new HashMap<>();
            for (BlockChange ch : log.changes(v.dim, chunk.getPos(), v.seen + 1, now)) {
                before.putIfAbsent(ch.pos(), ch.before());
            }
            before.forEach((pos, s) -> {
                long section = SectionPos.asLong(pos);
                Int2IntOpenHashMap sec = v.over.get(section);
                int index = index(pos);
                BlockState present = chunk.getBlockState(pos);
                if (sec != null && sec.containsKey(index)) {
                    if (Block.stateById(sec.get(index)) == present) {
                        put(v, section, index, -1);
                    }
                } else {
                    set(v, pos, s, present);
                }
            });
        }
        v.seen = now;
    }

    /** The past's block at a position: kept (and sent) where it differs from the present, else dropped. */
    private static void set(View v, BlockPos pos, BlockState past, BlockState present) {
        long section = SectionPos.asLong(pos);
        int index = index(pos);
        Int2IntOpenHashMap sec = v.over.get(section);
        if (past == present) {
            if (sec != null && sec.containsKey(index)) {
                put(v, section, index, -1);
            }
            return;
        }
        int id = Block.getId(past);
        if (sec == null || !sec.containsKey(index) || sec.get(index) != id) {
            put(v, section, index, id);
        }
    }

    private static void put(View v, long section, int index, int id) {
        Int2IntOpenHashMap sec = v.over.computeIfAbsent(section, k -> new Int2IntOpenHashMap());
        if (id < 0) {
            sec.remove(index);
            if (sec.isEmpty()) {
                v.over.remove(section);
            }
        } else {
            sec.put(index, id);
        }
        v.delta.computeIfAbsent(section, k -> new Int2IntOpenHashMap()).put(index, id);
    }

    static int index(BlockPos pos) {
        return (pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | (pos.getX() & 15);
    }

    private static void flush(ServerPlayer p, View v) {
        if (v.delta.isEmpty()) {
            return;
        }
        List<TimeNet.Overlay.Section> out = new ArrayList<>();
        int blocks = 0;
        for (Long2ObjectMap.Entry<Int2IntOpenHashMap> e : v.delta.long2ObjectEntrySet()) {
            Int2IntMap m = e.getValue();
            int[] index = new int[m.size()];
            int[] state = new int[m.size()];
            int i = 0;
            for (Int2IntMap.Entry b : m.int2IntEntrySet()) {
                index[i] = b.getIntKey();
                state[i++] = b.getIntValue();
            }
            out.add(new TimeNet.Overlay.Section(e.getLongKey(), v.replaced.contains(e.getLongKey()), index, state));
            blocks += index.length;
            if (blocks > 32_768) { // keep each packet well under the size limit
                PacketDistributor.sendToPlayer(p, new TimeNet.Overlay(false, out));
                out = new ArrayList<>();
                blocks = 0;
            }
        }
        if (!out.isEmpty()) {
            PacketDistributor.sendToPlayer(p, new TimeNet.Overlay(false, out));
        }
        v.delta.clear();
        v.replaced.clear();
    }

    private static void ghosts(ServerPlayer p, View v, GearTuning.Glasses g) {
        List<TimeNet.Ghosts.Ghost> out = new ArrayList<>();
        for (EntityLog.Seen s : EntityLog.get(p.server).at(v.dim, p.getX(), p.getZ(), g.ghostRadius(), v.head)) {
            String name = s.player() ? p.server.getProfileCache() == null ? "" : p.server.getProfileCache()
                    .get(s.uuid()).map(com.mojang.authlib.GameProfile::getName).orElse("") : "";
            out.add(new TimeNet.Ghosts.Ghost(s.uuid(), s.type().toString(), name, s.x(), s.y(), s.z(), s.yaw()));
        }
        PacketDistributor.sendToPlayer(p, new TimeNet.Ghosts(out, g.ghostEvery()));
    }

    private static void sendView(ServerPlayer p, View v) {
        GearTuning.Glasses g = GearTuning.get().glasses();
        int speed = g.speeds().get(Math.min(v.speed, g.speeds().size() - 1));
        int all = (2 * g.radius() + 1) * (2 * g.radius() + 1);
        float loaded = Math.min(1, v.loaded.size() / (float) Math.max(1, all));
        PacketDistributor.sendToPlayer(p, new TimeNet.View(true, v.head, WorldClock.dayTimeAt(p.server, v.head),
                TimeTravel.now(p.server), speed, loaded, g.radius()));
    }
}
