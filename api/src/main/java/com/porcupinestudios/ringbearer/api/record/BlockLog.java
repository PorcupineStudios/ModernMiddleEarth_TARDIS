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
 *
 * <p>Loops: a block that changes in a cycle (a redstone clock, a Create machine, a deployer farm) is kept as one
 * {@link BlockLoop} instead of every change. Each block's changes are settled at the end of every tick and watched
 * ({@link LoopFinder#tail}); once a cycle has repeated {@code recorder.loopConfirmCycles} times its changes are
 * folded into a loop, which then takes every change that keeps time and ends at the first that doesn't (a player
 * stepping in, the machine stopping or speeding up). In quiet ticks ({@link #sweep}) the recorder closes loops that
 * stopped and looks for loops it missed, first among the changes in memory, then in every sealed file not yet looked
 * at. Questions about a stretch of time get a loop's beats as ordinary changes ({@link #changes}).
 */
public final class BlockLog extends SavedData {
    public static final String FILE = "ringbearer_blocks";
    /** Bump when the saved layout changes, and migrate in {@link #load}. */
    public static final int DATA_VERSION = 2;
    /** The actor of changes nobody in particular made. */
    public static final String NATURAL = "";
    static final int NATURAL_ID = 0;
    private static final SavedData.Factory<BlockLog> FACTORY = new SavedData.Factory<>(BlockLog::new, BlockLog::load,
            null);

    /** One sealed segment of one region; {@code swept}: the quiet-time sweep has looked it over for loops. */
    record Segment(ResourceKey<Level> dimension, long region, int id, long min, long max, int count, boolean swept) {}

    /** A segment read back (its loops keep indices into {@code palette} and {@code actorNames}). */
    private record Decoded(long[] ticks, int[] positions, BlockState[] before, BlockState[] after, String[] actors,
            Map<Integer, CompoundTag> data, BlockState[] palette, String[] actorNames, List<BlockLoop> loops) {}

    /** A block's changes this tick, settled at the tick's end. */
    private static final class Touch {
        final ResourceKey<Level> dim;
        final long region;
        final int pos;
        final long tick;
        final int before;
        int after;
        int actor;
        @Nullable
        final CompoundTag data;
        /** When the block last changed before this tick (as far as memory knows), or {@link Long#MIN_VALUE}. */
        final long previous;

        Touch(ResourceKey<Level> dim, long region, int pos, long tick, int before, int after, int actor,
                @Nullable CompoundTag data, long previous) {
            this.previous = previous;
            this.dim = dim;
            this.region = region;
            this.pos = pos;
            this.tick = tick;
            this.before = before;
            this.after = after;
            this.actor = actor;
            this.data = data;
        }
    }

    private record TouchKey(ResourceKey<Level> dim, long region, int pos) {}

    /** What the loop finder has done since the server started ({@link #loopStats}). */
    public record LoopStats(int open, int waiting, int watched, long found, long folded, long beats) {}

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
    private final Map<TouchKey, Touch> touches = new LinkedHashMap<>();
    private int trackCount;
    private long loopsFound;
    private long loopsFolded;
    private long beatsTaken;
    private long lastHousekeeping;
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
        gameBus.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) -> {
            BlockLog log = active;
            if (log == null) {
                return;
            }
            log.settleAll();
            MinecraftServer server = e.getServer();
            if (server.getAverageTickTimeNanos() <= ApiConfig.RECORDER_LOOP_SWEEP_BUSY_MS.getAsDouble() * 1_000_000) {
                log.sweep(server.overworld().getGameTime(),
                        System.nanoTime() + ApiConfig.RECORDER_LOOP_SWEEP_MICROS.getAsInt() * 1000L);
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
        settle(gameTime);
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
        int local = local(pos);
        int b = stateId(before);
        int a = stateId(after);
        int who = actorId(actor);
        if (ApiConfig.RECORDER_LOOPS.get()) {
            touch(level.dimension(), regionKey(pos), local, now, b, a, who, beforeData, r.lastTick(local));
            if (r.open.containsKey(local)) {
                return; // a running loop takes it at the tick's end, or breaks and records it then
            }
        }
        r.add(now, local, b, a, who, beforeData, ApiConfig.RECORDER_MERGE_TICKS.getAsInt());
        maybeSeal(level.dimension(), regionKey(pos), r);
    }

    private void maybeSeal(ResourceKey<Level> dimension, long key, RegionLog r) {
        if (r.size() >= ApiConfig.RECORDER_SEAL_RECORDS.getAsInt()) {
            seal(dimension, key, r);
        }
    }

    // ---------------------------------------------------------------- loops

    private void touch(ResourceKey<Level> dim, long region, int pos, long now, int before, int after, int actor,
            @Nullable CompoundTag data, long previous) {
        TouchKey k = new TouchKey(dim, region, pos);
        Touch t = touches.get(k);
        if (t != null && t.tick == now) {
            t.after = after;
            if (actor != NATURAL_ID) {
                t.actor = actor;
            }
            return;
        }
        if (t != null) {
            settle(now); // an older tick's change no tick end settled (changes made between ticks)
        }
        touches.put(k, new Touch(dim, region, pos, now, before, after, actor, data, previous));
    }

    /** Settles every change made so far (the tick's end). */
    public synchronized void settleAll() {
        settle(Long.MAX_VALUE);
    }

    /**
     * Each block's changes of a finished tick, as one change: a running loop takes it if it keeps time, else the loop
     * ends and the change is recorded; then the block is watched for a new cycle.
     */
    private void settle(long before) {
        if (touches.isEmpty()) {
            return;
        }
        LoopFinder.Settings s = LoopFinder.Settings.current();
        int cap = ApiConfig.RECORDER_LOOP_TRACKERS.getAsInt();
        int merge = ApiConfig.RECORDER_MERGE_TICKS.getAsInt();
        var it = touches.values().iterator();
        while (it.hasNext()) {
            Touch t = it.next();
            if (t.tick >= before) {
                continue;
            }
            it.remove();
            RegionLog r = region(t.dim, t.region);
            if (r == null || t.before == t.after) {
                continue; // back where it began within the tick: nothing happened
            }
            BlockLoop open = r.open.get(t.pos);
            if (open != null) {
                long n = open.last + 1;
                if (open.matches(n, t.tick, t.before, t.after, t.actor, BlockLoop.hash(t.data), s)) {
                    open.absorb(n, t.tick);
                    beatsTaken++;
                    continue;
                }
                r.open.remove(t.pos);
                if (open.seen()) {
                    r.closed.add(open);
                }
                r.add(t.tick, t.pos, t.before, t.after, t.actor, t.data, merge); // the change that broke it
                maybeSeal(t.dim, t.region, r);
            }
            LoopFinder.Seq q = r.tracks.get(t.pos);
            if (q == null) {
                // watch only a block that changed recently before this (building, explosions and world edits
                // change most blocks once), and only while there is room; the sweep finds the rest later
                if (trackCount >= cap || open == null && (t.previous == Long.MIN_VALUE || t.tick - t.previous
                        > Math.min(s.maxPeriod(), ApiConfig.RECORDER_LOOP_IDLE_TICKS.getAsInt()))) {
                    continue;
                }
                q = new LoopFinder.Seq(s.window());
                r.tracks.put(t.pos, q);
                trackCount++;
            }
            q.push(t.tick, t.before, t.after, t.actor, t.data, -1);
            BlockLoop found = LoopFinder.tail(q, s, t.pos);
            if (found != null) {
                r.tracks.remove(t.pos);
                trackCount--;
                r.open.put(t.pos, found);
                r.dropFrom(t.pos, found.start, found.before(0));
                loopsFound++;
            }
        }
    }

    /**
     * Quiet-time work, until {@code deadline} ({@link System#nanoTime}): every 100 ticks, stop watching idle blocks
     * and close loops that missed a beat (the machine stopped, its chunk unloaded); then look for loops among the
     * changes in memory, region by region; then in one sealed file not yet looked over. Loop finding off: every
     * loop is closed and nothing is watched.
     */
    public synchronized void sweep(long now, long deadline) {
        boolean on = ApiConfig.RECORDER_LOOPS.get();
        LoopFinder.Settings s = LoopFinder.Settings.current();
        if (now - lastHousekeeping >= 100 || now < lastHousekeeping || !on) {
            lastHousekeeping = now;
            housekeeping(now, s, on);
        }
        if (!on) {
            return;
        }
        int least = 2 * s.confirm();
        for (Map.Entry<ResourceKey<Level>, Long2ObjectOpenHashMap<RegionLog>> e : hot.entrySet()) {
            for (RegionLog r : e.getValue().values()) {
                if (System.nanoTime() > deadline) {
                    return;
                }
                if (r.live >= least && r.size() >= r.sweptAt + 64) {
                    fold(r, s);
                    r.sweptAt = r.size();
                }
            }
        }
        for (Segment seg : List.copyOf(segments)) {
            if (System.nanoTime() > deadline) {
                return;
            }
            if (!seg.swept()) {
                compact(seg, s);
                return; // one file a tick
            }
        }
    }

    private void housekeeping(long now, LoopFinder.Settings s, boolean on) {
        long idle = ApiConfig.RECORDER_LOOP_IDLE_TICKS.getAsInt();
        for (Long2ObjectOpenHashMap<RegionLog> m : hot.values()) {
            for (RegionLog r : m.values()) {
                var tracks = r.tracks.int2ObjectEntrySet().iterator();
                while (tracks.hasNext()) {
                    if (!on || tracks.next().getValue().lastTick < now - idle) {
                        tracks.remove();
                        trackCount--;
                    }
                }
                var open = r.open.int2ObjectEntrySet().iterator();
                while (open.hasNext()) {
                    BlockLoop l = open.next().getValue();
                    if (!on || now > l.beatTick(l.last + 1) + l.tolerance(s)) {
                        open.remove();
                        if (l.seen()) {
                            r.closed.add(l);
                        }
                    }
                }
            }
        }
    }

    /** Folds loops out of a region's changes in memory (ones the watchers missed or had no room for). */
    private void fold(RegionLog r, LoopFinder.Settings s) {
        Int2ObjectOpenHashMap<it.unimi.dsi.fastutil.ints.IntArrayList> byPos = new Int2ObjectOpenHashMap<>();
        for (int i = 0; i < r.size(); i++) {
            int p = r.positions.getInt(i);
            if (r.actors.getInt(i) >= 0 && r.befores.getInt(i) != r.afters.getInt(i) && !r.open.containsKey(p)) {
                byPos.computeIfAbsent(p, k -> new it.unimi.dsi.fastutil.ints.IntArrayList()).add(i);
            }
        }
        for (Int2ObjectOpenHashMap.Entry<it.unimi.dsi.fastutil.ints.IntArrayList> e : byPos.int2ObjectEntrySet()) {
            it.unimi.dsi.fastutil.ints.IntArrayList idx = e.getValue();
            if (idx.size() < 2 * s.confirm()) {
                continue;
            }
            idx.sort((x, y) -> Long.compare(r.ticks.getLong(x), r.ticks.getLong(y)));
            LoopFinder.Seq q = new LoopFinder.Seq(0);
            for (int i : idx) {
                q.push(r.ticks.getLong(i), r.befores.getInt(i), r.afters.getInt(i), r.actors.getInt(i), r.data.get(i),
                        i);
            }
            for (LoopFinder.Run run : LoopFinder.runs(q, s, e.getIntKey())) {
                for (int k = run.from(); k < run.from() + run.count(); k++) {
                    r.kill(q.source[k]);
                }
                r.closed.add(run.loop());
                loopsFolded++;
            }
        }
    }

    /** Looks a sealed file over for loops; if it finds any, writes the file again with them folded. */
    private void compact(Segment seg, LoopFinder.Settings s) {
        Decoded d = read(seg);
        if (d == null) {
            markSwept(seg, seg);
            return;
        }
        Int2ObjectOpenHashMap<it.unimi.dsi.fastutil.ints.IntArrayList> byPos = new Int2ObjectOpenHashMap<>();
        for (int i = 0; i < d.ticks().length; i++) {
            if (d.before()[i] != d.after()[i]) {
                byPos.computeIfAbsent(d.positions()[i], k -> new it.unimi.dsi.fastutil.ints.IntArrayList()).add(i);
            }
        }
        boolean[] folded = new boolean[d.ticks().length];
        List<BlockLoop> found = new ArrayList<>();
        for (Int2ObjectOpenHashMap.Entry<it.unimi.dsi.fastutil.ints.IntArrayList> e : byPos.int2ObjectEntrySet()) {
            if (e.getValue().size() < 2 * s.confirm()) {
                continue;
            }
            LoopFinder.Seq q = new LoopFinder.Seq(0);
            for (int i : e.getValue()) { // a segment's changes are in time order
                q.push(d.ticks()[i], stateId(d.before()[i]), stateId(d.after()[i]), actorId(d.actors()[i]),
                        d.data().get(i), i);
            }
            for (LoopFinder.Run run : LoopFinder.runs(q, s, e.getIntKey())) {
                for (int k = run.from(); k < run.from() + run.count(); k++) {
                    folded[q.source[k]] = true;
                }
                found.add(run.loop());
            }
        }
        if (found.isEmpty()) {
            markSwept(seg, seg);
            return;
        }
        RegionLog r = new RegionLog();
        for (int i = 0; i < d.ticks().length; i++) {
            if (!folded[i]) {
                r.add(d.ticks()[i], d.positions()[i], stateId(d.before()[i]), stateId(d.after()[i]),
                        actorId(d.actors()[i]), d.data().get(i), -1);
            }
        }
        for (BlockLoop l : d.loops()) {
            r.closed.add(l.remap(i -> stateId(d.palette()[i]), i -> actorId(d.actorNames()[i])));
        }
        r.closed.addAll(found);
        try {
            Segment next = write(seg.dimension(), seg.region(), seg.id(), r, true);
            cache.remove(seg);
            markSwept(seg, next);
            loopsFolded += found.size();
        } catch (IOException ex) {
            RingBearerApi.LOG.error("Could not fold loops into {}", file(seg), ex);
            markSwept(seg, seg);
        }
    }

    private void markSwept(Segment old, Segment now) {
        int i = segments.indexOf(old);
        Segment done = new Segment(now.dimension(), now.region(), now.id(), now.min(), now.max(), now.count(), true);
        if (i >= 0) {
            segments.set(i, done);
        }
        setDirty();
    }

    /** Loops running now, waiting to be sealed, blocks watched, and what was found since the server started. */
    public synchronized LoopStats loopStats() {
        int open = 0;
        int waiting = 0;
        for (Long2ObjectOpenHashMap<RegionLog> m : hot.values()) {
            for (RegionLog r : m.values()) {
                open += r.open.size();
                waiting += r.closed.size();
            }
        }
        return new LoopStats(open, waiting, trackCount, loopsFound, loopsFolded, beatsTaken);
    }

    /** Whether a block is in a running loop (tests, tools). */
    public synchronized boolean looping(ResourceKey<Level> dimension, BlockPos pos) {
        RegionLog r = region(dimension, regionKey(pos));
        return r != null && r.open.containsKey(local(pos));
    }

    /**
     * Says who is changing a block this tick: an event that fires before the change (a player breaking it, an
     * explosion) claims it ahead, one that fires after (a player placing it) names the change already made.
     */
    public synchronized void claim(ServerLevel level, BlockPos pos, String actor) {
        long now = level.getServer().overworld().getGameTime();
        Touch t = touches.get(new TouchKey(level.dimension(), regionKey(pos), local(pos)));
        if (t != null && t.tick == now) {
            t.actor = actorId(actor);
        }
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
                for (BlockLoop l : d.loops()) {
                    beats(out, chunk, rx, rz, from, to, l, i -> d.palette()[i], i -> d.actorNames()[i]);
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
            for (BlockLoop l : r.closed) {
                beats(out, chunk, rx, rz, from, to, l, states::get, actorNames::get);
            }
            for (BlockLoop l : r.open.values()) {
                beats(out, chunk, rx, rz, from, to, l, states::get, actorNames::get);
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

    /**
     * A loop's beats from {@code from} to {@code to} as changes: all of them, or only the first and last when there
     * are more than {@code recorder.loopExpandMax} (enough for the block's state at any moment in the stretch).
     */
    private static void beats(List<BlockChange> out, ChunkPos chunk, int rx, int rz, long from, long to, BlockLoop l,
            java.util.function.IntFunction<BlockState> state, java.util.function.IntFunction<String> actor) {
        int x = (rx << 9) + RegionLog.x(l.pos);
        int z = (rz << 9) + RegionLog.z(l.pos);
        if (x >> 4 != chunk.x || z >> 4 != chunk.z || !l.seen()) {
            return;
        }
        long lo = l.firstAtOrAfter(from);
        long hi = l.lastAtOrBefore(to);
        if (lo > hi) {
            return;
        }
        BlockPos pos = new BlockPos(x, RegionLog.y(l.pos), z);
        long max = ApiConfig.RECORDER_LOOP_EXPAND.getAsInt();
        for (long n = lo; n <= hi; n = hi - lo + 1 > max && n == lo ? hi : n + 1) {
            CompoundTag d = l.dataBefore(n);
            out.add(new BlockChange(l.beatTick(n), pos, state.apply(l.before(n)), state.apply(l.after(n)),
                    actor.apply(l.actor), d == null ? null : d.copy()));
        }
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
                if (r.getValue().hasWork()) {
                    seal(e.getKey(), r.getLongKey(), r.getValue());
                }
            }
        }
        // regions with loops running or blocks watched stay in memory (their records are sealed)
        hot.values().forEach(m -> m.values().removeIf(RegionLog::idle));
    }

    private void seal(ResourceKey<Level> dimension, long key, RegionLog r) {
        if (dir == null || !r.hasWork()) {
            r.clear();
            pieceWritten(r);
            return;
        }
        int id = 0;
        for (Segment s : segments) {
            if (s.dimension().equals(dimension) && s.region() == key) {
                id = Math.max(id, s.id() + 1);
            }
        }
        try {
            segments.add(write(dimension, key, id, r, false));
            setDirty();
            r.clear();
            pieceWritten(r);
        } catch (IOException ex) {
            RingBearerApi.LOG.error("Could not seal block history of {} region {}", dimension.location(), key, ex);
        }
    }

    /** A running loop's beats so far are sealed: what it keeps in memory starts at its next beat. */
    private static void pieceWritten(RegionLog r) {
        for (BlockLoop l : r.open.values()) {
            l.first = l.last + 1;
        }
    }

    /** Writes a region's records, closed loops and running loops' beats so far as segment {@code id}. */
    private Segment write(ResourceKey<Level> dimension, long key, int id, RegionLog r, boolean swept)
            throws IOException {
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
        long min = Long.MAX_VALUE;
        long max = Long.MIN_VALUE;
        for (int k = 0; k < n; k++) {
            int i = order.get(k);
            t[k] = r.ticks.getLong(i);
            min = Math.min(min, t[k]);
            max = Math.max(max, t[k]);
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
        List<BlockLoop> loops = new ArrayList<>(r.closed);
        for (BlockLoop l : r.open.values()) {
            if (l.seen()) {
                loops.add(l.piece());
            }
        }
        ListTag loopTags = new ListTag();
        for (BlockLoop l : loops) {
            if (!l.seen()) {
                continue;
            }
            min = Math.min(min, l.firstTick());
            max = Math.max(max, l.lastTick());
            loopTags.add(l.save(x -> palette.computeIfAbsent(x, y -> palette.size()),
                    x -> actorPalette.computeIfAbsent(x, y -> actorPalette.size())));
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("dataVersion", DATA_VERSION);
        ListTag pal = new ListTag();
        palette.keySet().forEach(i -> pal.add(NbtUtils.writeBlockState(states.get(i))));
        ListTag act = new ListTag();
        actorPalette.keySet().forEach(i -> act.add(StringTag.valueOf(actorNames.get(i))));
        tag.put("palette", pal);
        tag.put("actors", act);
        tag.putLongArray("ticks", t);
        tag.putIntArray("pos", p);
        tag.putIntArray("before", b);
        tag.putIntArray("after", a);
        tag.putIntArray("actor", w);
        tag.put("data", data);
        tag.put("loops", loopTags);
        Segment s = new Segment(dimension, key, id, min == Long.MAX_VALUE ? 0 : min,
                max == Long.MIN_VALUE ? 0 : max, n + loopTags.size(), swept);
        write(file(s), tag);
        return s;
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
            List<BlockLoop> loops = new ArrayList<>();
            for (Tag e : tag.getList("loops", Tag.TAG_COMPOUND)) {
                loops.add(BlockLoop.load((CompoundTag) e));
            }
            d = new Decoded(tag.getLongArray("ticks"), tag.getIntArray("pos"), before, after, who, data, palette,
                    actors, loops);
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
        settleAll();
        sealAll();
        for (Long2ObjectOpenHashMap<RegionLog> m : hot.values()) { // the world changed: watch afresh
            m.values().forEach(r -> {
                r.open.clear();
                r.tracks.clear();
            });
            m.values().removeIf(RegionLog::idle);
        }
        trackCount = 0;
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
                for (BlockLoop l : d.loops()) {
                    BlockLoop kept = l.remap(i -> stateId(d.palette()[i]), i -> actorId(d.actorNames()[i]));
                    kept.last = kept.lastAtOrBefore(time);
                    if (kept.seen()) {
                        r.closed.add(kept);
                    }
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
            e.putBoolean("swept", s.swept());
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
                        e.getInt("id"), e.getLong("min"), e.getLong("max"), e.getInt("count"),
                        e.getBoolean("swept"))); // dataVersion 1 had no loops: every segment is still to sweep
            }
        }
        return log;
    }

    /** The block air is when a past position has no record and nothing now (for callers that need a default). */
    public static BlockState air() {
        return Blocks.AIR.defaultBlockState();
    }
}
