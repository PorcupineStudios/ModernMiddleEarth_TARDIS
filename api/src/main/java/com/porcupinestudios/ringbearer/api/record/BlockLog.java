package com.porcupinestudios.ringbearer.api.record;

import com.porcupinestudios.ringbearer.api.ApiConfig;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

/**
 * The block recorder: every change to a block in a recorded dimension, kept so any past moment of any chunk can be
 * rebuilt (past worlds for time travel, paradox's "who changes this later", rollbacks). Saved as
 * {@code data/ringbearer_blocks.dat} (the index) and {@code data/ringbearer_blocks/<dimension>/r.<x>.<z>.<n>.dat}
 * (sealed segments, compressed).
 *
 * <p>Memory stays small: the newest changes of each region live in plain arrays ({@link RegionLog}, about 20 bytes a
 * change), sealed to disk at {@code recorder.sealRecords} changes per region and at every world save; only the index
 * (a time span per segment) stays in memory, and a few decoded segments are cached. Same-tick changes to one block and
 * natural changes within {@code recorder.mergeTicks} are merged. Chunks being generated are not recorded.
 *
 * <p>The past of a block: the {@code before} of the first change after the moment, or the present block if nothing
 * changed it since ({@link #firstChangesAfter}). Thread-safe.
 */
public final class BlockLog extends SavedData {
    public static final String FILE = "ringbearer_blocks";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 1;
    /** The actor of changes nobody in particular made. */
    public static final String NATURAL = "";
    static final int NATURAL_ID = 0;
    private static final SavedData.Factory<BlockLog> FACTORY = new SavedData.Factory<>(BlockLog::new, BlockLog::load,
            null);

    /** One sealed segment of one region. */
    record Segment(ResourceKey<Level> dimension, long region, int id, long min, long max, int count) {}

    /** A segment read back. */
    private record Decoded(long[] ticks, int[] positions, BlockState[] before, BlockState[] after, String[] actors,
            Map<Integer, CompoundTag> data) {}

    private static volatile BlockLog active;

    // palettes shared by every region in memory (segments carry their own)
    private final Reference2IntOpenHashMap<BlockState> stateIds = new Reference2IntOpenHashMap<>();
    private final List<BlockState> states = new ArrayList<>();
    private final Object2IntOpenHashMap<String> actorIds = new Object2IntOpenHashMap<>();
    private final List<String> actorNames = new ArrayList<>();

    private final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<RegionLog>> hot = new HashMap<>();
    private final List<Segment> segments = new ArrayList<>();
    private final Map<Segment, Decoded> cache = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Segment, Decoded> eldest) {
            return size() > Math.max(1, ApiConfig.RECORDER_CACHED_SEGMENTS.getAsInt());
        }
    };
    /** Who is about to change a block this tick (events that fire before the change), by dimension and position. */
    private final Map<ResourceKey<Level>, Map<BlockPos, String>> claims = new HashMap<>();
    @Nullable
    private Path dir;
    private long tick;

    public BlockLog() {
        stateIds.defaultReturnValue(-1);
        actorIds.defaultReturnValue(-1);
        actorId(NATURAL);
    }

    public static void register(net.neoforged.bus.api.IEventBus gameBus) {
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStartedEvent e) -> active = get(e.getServer()));
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> {
            get(e.getServer()).sealAll();
            active = null;
        });
        gameBus.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> {
            if (e.getLevel() instanceof ServerLevel l && l.dimension() == Level.OVERWORLD) {
                get(l.getServer()).sealAll();
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Pre e) -> {
            BlockLog log = active;
            if (log != null) {
                log.tick(e.getServer().overworld().getGameTime());
            }
        });
        gameBus.addListener((HistoryRewindEvent e) -> get(e.server()).truncateAfter(e.toTime()));
        BlockActors.register(gameBus);
    }

    public static BlockLog get(MinecraftServer server) {
        BlockLog log = server.overworld().getDataStorage().computeIfAbsent(FACTORY, FILE);
        if (log.dir == null) {
            log.dir = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(FILE);
        }
        return log;
    }

    /** The running server's log, or null (the mixin's way in, on any thread). */
    @Nullable
    public static BlockLog active() {
        return active;
    }

    /** Whether changes in a level are recorded: on, not excluded by config or by a mod. */
    public static boolean recorded(ServerLevel level) {
        return ApiConfig.RECORD_BLOCK_CHANGES.get() && Providers.recorded(level.dimension())
                && !ApiConfig.RECORDER_SKIP_DIMENSIONS.get().contains(level.dimension().location().toString());
    }

    /** Points the log at a folder of its own (tests). */
    public synchronized void attach(Path folder) {
        this.dir = folder;
    }

    synchronized void tick(long gameTime) {
        tick = gameTime;
        claims.clear();
    }

    // ---------------------------------------------------------------- writing

    /** A block changed (the chunk mixin; anything else that changes blocks without the chunk may call it too). */
    public synchronized void record(ServerLevel level, BlockPos pos, BlockState before, BlockState after,
            @Nullable CompoundTag beforeData) {
        long now = level.getServer().overworld().getGameTime();
        tick = now;
        Map<BlockPos, String> c = claims.get(level.dimension());
        String actor = c == null ? NATURAL : c.getOrDefault(pos, NATURAL);
        RegionLog r = region(level.dimension(), pos, true);
        r.add(now, local(pos), stateId(before), stateId(after), actorId(actor), beforeData,
                ApiConfig.RECORDER_MERGE_TICKS.getAsInt());
        if (r.size() >= ApiConfig.RECORDER_SEAL_RECORDS.getAsInt()) {
            seal(level.dimension(), regionKey(pos), r);
        }
    }

    /**
     * Says who is changing a block this tick: an event that fires before the change (a player breaking it, an
     * explosion) claims it ahead, one that fires after (a player placing it) names the change already made.
     */
    public synchronized void claim(ServerLevel level, BlockPos pos, String actor) {
        long now = level.getServer().overworld().getGameTime();
        RegionLog r = region(level.dimension(), pos, false);
        if (r == null || !r.claim(now, local(pos), actorId(actor))) {
            claims.computeIfAbsent(level.dimension(), k -> new HashMap<>()).put(pos.immutable(), actor);
        }
    }

    /** A container's contents changed with no change of block (a player took or left items): its data before. */
    public synchronized void contentsChanged(ServerLevel level, BlockPos pos, BlockState state, CompoundTag before,
            String actor) {
        long now = level.getServer().overworld().getGameTime();
        region(level.dimension(), pos, true).add(now, local(pos), stateId(state), stateId(state), actorId(actor),
                before, 0);
    }

    public static String player(UUID id) {
        return "p:" + id;
    }

    // ---------------------------------------------------------------- reading

    /** Every change in a chunk from {@code from} to {@code to} (both included), oldest first. */
    public synchronized List<BlockChange> changes(ResourceKey<Level> dimension, ChunkPos chunk, long from, long to) {
        List<BlockChange> out = new ArrayList<>();
        long key = regionKey(chunk.x >> 5, chunk.z >> 5);
        int rx = chunk.x >> 5;
        int rz = chunk.z >> 5;
        for (Segment s : segments) {
            if (s.dimension().equals(dimension) && s.region() == key && s.max() >= from && s.min() <= to) {
                Decoded d = read(s);
                if (d == null) {
                    continue;
                }
                for (int i = 0; i < d.ticks().length; i++) {
                    collect(out, chunk, rx, rz, from, to, d.ticks()[i], d.positions()[i], d.before()[i],
                            d.after()[i], d.actors()[i], d.data().get(i));
                }
            }
        }
        RegionLog r = region(dimension, key);
        if (r != null) {
            for (int i = 0; i < r.size(); i++) {
                if (r.actors.getInt(i) >= 0) {
                    collect(out, chunk, rx, rz, from, to, r.ticks.getLong(i), r.positions.getInt(i),
                            states.get(r.befores.getInt(i)), states.get(r.afters.getInt(i)),
                            actorNames.get(r.actors.getInt(i)), r.data.get(i));
                }
            }
        }
        out.sort((a, b) -> Long.compare(a.tick(), b.tick())); // stable: same-tick changes keep their order
        return out;
    }

    /**
     * The first change after {@code moment} to each block of a chunk that changed since: its {@code before} is that
     * block at the moment. Blocks missing from the map are as they are now.
     */
    public Map<BlockPos, BlockChange> firstChangesAfter(ResourceKey<Level> dimension, ChunkPos chunk, long moment) {
        Map<BlockPos, BlockChange> out = new LinkedHashMap<>();
        for (BlockChange c : changes(dimension, chunk, moment + 1, Long.MAX_VALUE)) {
            out.putIfAbsent(c.pos(), c);
        }
        return out;
    }

    /** The first change to one block after {@code moment}, or null if nothing has changed it since. */
    @Nullable
    public BlockChange firstChangeAfter(ResourceKey<Level> dimension, BlockPos pos, long moment) {
        for (BlockChange c : changes(dimension, new ChunkPos(pos), moment + 1, Long.MAX_VALUE)) {
            if (c.pos().equals(pos)) {
                return c;
            }
        }
        return null;
    }

    /** Changes kept: in memory now, and sealed. */
    public synchronized int[] counts() {
        int mem = 0;
        for (Long2ObjectOpenHashMap<RegionLog> m : hot.values()) {
            for (RegionLog r : m.values()) {
                mem += r.live;
            }
        }
        int sealed = 0;
        for (Segment s : segments) {
            sealed += s.count();
        }
        return new int[] {mem, sealed, segments.size()};
    }

    private static void collect(List<BlockChange> out, ChunkPos chunk, int rx, int rz, long from, long to, long t,
            int p, BlockState before, BlockState after, String actor, @Nullable CompoundTag data) {
        if (t < from || t > to) {
            return;
        }
        int x = (rx << 9) + RegionLog.x(p);
        int z = (rz << 9) + RegionLog.z(p);
        if (x >> 4 == chunk.x && z >> 4 == chunk.z) {
            out.add(new BlockChange(t, new BlockPos(x, RegionLog.y(p), z), before, after, actor,
                    data == null ? null : data.copy()));
        }
    }

    // ---------------------------------------------------------------- sealing and segments

    /** Seals every region's newest changes (each world save, and on stop). */
    public synchronized void sealAll() {
        for (Map.Entry<ResourceKey<Level>, Long2ObjectOpenHashMap<RegionLog>> e : hot.entrySet()) {
            for (Long2ObjectOpenHashMap.Entry<RegionLog> r : e.getValue().long2ObjectEntrySet()) {
                if (r.getValue().live > 0) {
                    seal(e.getKey(), r.getLongKey(), r.getValue());
                }
            }
        }
        hot.values().forEach(Long2ObjectOpenHashMap::clear);
    }

    private void seal(ResourceKey<Level> dimension, long key, RegionLog r) {
        if (dir == null || r.live == 0) {
            r.clear();
            return;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < r.size(); i++) {
            if (r.actors.getInt(i) >= 0) {
                order.add(i);
            }
        }
        order.sort((a, b) -> Long.compare(r.ticks.getLong(a), r.ticks.getLong(b)));
        Map<Integer, Integer> palette = new LinkedHashMap<>();
        Map<Integer, Integer> actorPalette = new LinkedHashMap<>();
        int n = order.size();
        long[] t = new long[n];
        int[] p = new int[n];
        int[] b = new int[n];
        int[] a = new int[n];
        int[] w = new int[n];
        ListTag data = new ListTag();
        for (int k = 0; k < n; k++) {
            int i = order.get(k);
            t[k] = r.ticks.getLong(i);
            p[k] = r.positions.getInt(i);
            b[k] = palette.computeIfAbsent(r.befores.getInt(i), x -> palette.size());
            a[k] = palette.computeIfAbsent(r.afters.getInt(i), x -> palette.size());
            w[k] = actorPalette.computeIfAbsent(r.actors.getInt(i), x -> actorPalette.size());
            CompoundTag d = r.data.get(i);
            if (d != null) {
                CompoundTag e = new CompoundTag();
                e.putInt("i", k);
                e.put("data", d);
                data.add(e);
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("dataVersion", DATA_VERSION);
        ListTag pal = new ListTag();
        palette.keySet().forEach(id -> pal.add(NbtUtils.writeBlockState(states.get(id))));
        ListTag act = new ListTag();
        actorPalette.keySet().forEach(id -> act.add(StringTag.valueOf(actorNames.get(id))));
        tag.put("palette", pal);
        tag.put("actors", act);
        tag.putLongArray("ticks", t);
        tag.putIntArray("pos", p);
        tag.putIntArray("before", b);
        tag.putIntArray("after", a);
        tag.putIntArray("actor", w);
        tag.put("data", data);
        int id = 0;
        for (Segment s : segments) {
            if (s.dimension().equals(dimension) && s.region() == key) {
                id = Math.max(id, s.id() + 1);
            }
        }
        Segment s = new Segment(dimension, key, id, t[0], t[n - 1], n);
        try {
            write(file(s), tag);
            segments.add(s);
            setDirty();
            r.clear();
        } catch (IOException ex) {
            RingBearerApi.LOG.error("Could not seal block history of {} region {}", dimension.location(), key, ex);
        }
    }

    private static void write(Path file, CompoundTag tag) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        NbtIo.writeCompressed(tag, tmp);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    @Nullable
    private Decoded read(Segment s) {
        Decoded d = cache.get(s);
        if (d != null || dir == null) {
            return d;
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(file(s), NbtAccounter.unlimitedHeap());
            HolderGetter<Block> blocks = BuiltInRegistries.BLOCK.asLookup();
            ListTag pal = tag.getList("palette", Tag.TAG_COMPOUND);
            BlockState[] palette = new BlockState[pal.size()];
            for (int i = 0; i < palette.length; i++) {
                palette[i] = NbtUtils.readBlockState(blocks, pal.getCompound(i));
            }
            ListTag act = tag.getList("actors", Tag.TAG_STRING);
            String[] actors = new String[act.size()];
            for (int i = 0; i < actors.length; i++) {
                actors[i] = act.getString(i);
            }
            int[] b = tag.getIntArray("before");
            int[] a = tag.getIntArray("after");
            int[] w = tag.getIntArray("actor");
            BlockState[] before = new BlockState[b.length];
            BlockState[] after = new BlockState[a.length];
            String[] who = new String[w.length];
            for (int i = 0; i < b.length; i++) {
                before[i] = palette[b[i]];
                after[i] = palette[a[i]];
                who[i] = actors[w[i]];
            }
            Map<Integer, CompoundTag> data = new Int2ObjectOpenHashMap<>();
            for (Tag e : tag.getList("data", Tag.TAG_COMPOUND)) {
                data.put(((CompoundTag) e).getInt("i"), ((CompoundTag) e).getCompound("data"));
            }
            d = new Decoded(tag.getLongArray("ticks"), tag.getIntArray("pos"), before, after, who, data);
            cache.put(s, d);
            return d;
        } catch (IOException ex) {
            RingBearerApi.LOG.error("Could not read block history segment {}", file(s), ex);
            return null;
        }
    }

    private Path file(Segment s) {
        ResourceLocation dim = s.dimension().location();
        return dir.resolve(dim.getNamespace()).resolve(dim.getPath().replace('/', '_'))
                .resolve("r." + (int) (s.region() >> 32) + "." + (int) s.region() + "." + s.id() + ".dat");
    }

    /** Forgets every change after {@code time} (the world was rewound). */
    public synchronized void truncateAfter(long time) {
        sealAll();
        List<Segment> keep = new ArrayList<>();
        for (Segment s : List.copyOf(segments)) {
            if (s.max() <= time) {
                keep.add(s);
                continue;
            }
            Decoded d = read(s);
            cache.remove(s);
            try {
                Files.deleteIfExists(file(s));
            } catch (IOException ex) {
                RingBearerApi.LOG.error("Could not delete block history segment {}", file(s), ex);
            }
            if (s.min() <= time && d != null) { // straddles: keep its part up to the moment
                RegionLog r = new RegionLog();
                for (int i = 0; i < d.ticks().length && d.ticks()[i] <= time; i++) {
                    r.add(d.ticks()[i], d.positions()[i], stateId(d.before()[i]), stateId(d.after()[i]),
                            actorId(d.actors()[i]), d.data().get(i), -1);
                }
                segments.remove(s);
                int before = segments.size();
                seal(s.dimension(), s.region(), r);
                if (segments.size() > before) {
                    keep.add(segments.get(segments.size() - 1));
                }
            }
        }
        segments.clear();
        segments.addAll(keep);
        setDirty();
    }

    // ---------------------------------------------------------------- palettes and keys

    private int stateId(BlockState s) {
        int id = stateIds.getInt(s);
        if (id < 0) {
            id = states.size();
            states.add(s);
            stateIds.put(s, id);
        }
        return id;
    }

    private int actorId(String a) {
        int id = actorIds.getInt(a);
        if (id < 0) {
            id = actorNames.size();
            actorNames.add(a);
            actorIds.put(a, id);
        }
        return id;
    }

    private static long regionKey(int rx, int rz) {
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }

    private static long regionKey(BlockPos pos) {
        return regionKey(pos.getX() >> 9, pos.getZ() >> 9);
    }

    private static int local(BlockPos pos) {
        return RegionLog.pack(pos.getX() & 511, pos.getY(), pos.getZ() & 511);
    }

    @Nullable
    private RegionLog region(ResourceKey<Level> dimension, long key) {
        Long2ObjectOpenHashMap<RegionLog> m = hot.get(dimension);
        return m == null ? null : m.get(key);
    }

    private RegionLog region(ResourceKey<Level> dimension, BlockPos pos, boolean create) {
        Long2ObjectOpenHashMap<RegionLog> m = hot.computeIfAbsent(dimension, k -> new Long2ObjectOpenHashMap<>());
        long key = regionKey(pos);
        RegionLog r = m.get(key);
        if (r == null && create) {
            r = new RegionLog();
            m.put(key, r);
        }
        return r;
    }

    // ---------------------------------------------------------------- the index file

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        ListTag list = new ListTag();
        for (Segment s : segments) {
            CompoundTag e = new CompoundTag();
            e.putString("dim", s.dimension().location().toString());
            e.putLong("region", s.region());
            e.putInt("id", s.id());
            e.putLong("min", s.min());
            e.putLong("max", s.max());
            e.putInt("count", s.count());
            list.add(e);
        }
        tag.put("segments", list);
        return tag;
    }

    public static BlockLog load(CompoundTag tag, HolderLookup.Provider registries) {
        BlockLog log = new BlockLog();
        for (Tag t : tag.getList("segments", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            ResourceLocation dim = ResourceLocation.tryParse(e.getString("dim"));
            if (dim != null) {
                log.segments.add(new Segment(ResourceKey.create(Registries.DIMENSION, dim), e.getLong("region"),
                        e.getInt("id"), e.getLong("min"), e.getLong("max"), e.getInt("count")));
            }
        }
        return log;
    }

    /** The block air is when a past position has no record and nothing now (for callers that need a default). */
    public static BlockState air() {
        return Blocks.AIR.defaultBlockState();
    }
}
