package com.porcupinestudios.stormlight.weather.shelter;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.world.Realms;
import com.porcupinestudios.stormlight.world.RosharMap;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The storm shadow map in play (docs/plans/highstorm-shelter.md): one {@link LeeField} per server world that needs it
 * (Roshar always; another world once something asks, such as a GameTest). A chunk's column tops are read when it loads,
 * a block change that moves a column's top marks it dirty ({@code mixin/LevelChunkShelterMixin}), and dirty chunks are
 * recomputed at the end of the world's tick, {@code chunks_per_tick} at most. Nothing is saved: a chunk's map is
 * rebuilt from its blocks when it loads, which is cheaper than reading it back.
 *
 * <p>What stops the wind ({@link #blocking}): a block whose collision shape covers at least half its east face, or one
 * in {@code #stormlight_archive:storm_blocking}; never leaves, or {@code #stormlight_archive:storm_passes}. Fluids,
 * fences, panes, flowers: the storm passes.
 */
public final class StormShelter {
    public static final TagKey<Block> BLOCKING = TagKey.create(Registries.BLOCK, StormlightArchive.id("storm_blocking"));
    public static final TagKey<Block> PASSES = TagKey.create(Registries.BLOCK, StormlightArchive.id("storm_passes"));

    private static volatile ShelterSettings settings = ShelterSettings.of(new JsonObject());
    private static final Map<ServerLevel, LeeField> FIELDS = new WeakHashMap<>();
    private static final Reference2ByteOpenHashMap<BlockState> BLOCKS = new Reference2ByteOpenHashMap<>();

    /** Time spent reading chunks and recomputing, in nanoseconds since start (for {@code /stormlight lee}). */
    private static long buildNanos;
    private static long processNanos;
    private static long chunksRead;

    private StormShelter() {}

    /** What the map has cost so far: chunks read, their time, recompute time, recomputes (one line). */
    public static String stats(ServerLevel level) {
        LeeField f = existing(level);
        return String.format("%d chunks held, %d read in %.1f ms (%.1f us each), %d recomputes in %.1f ms, %d pending",
                f == null ? 0 : f.size(), chunksRead, buildNanos / 1e6, chunksRead == 0 ? 0 : buildNanos / 1e3 / chunksRead,
                f == null ? 0 : f.recomputes(), processNanos / 1e6, f == null ? 0 : f.pending());
    }

    public static ShelterSettings settings() {
        return settings;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Loader()));
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> {
            synchronized (BLOCKS) {
                BLOCKS.clear();
            }
            for (var entry : Map.copyOf(FIELDS).entrySet()) {
                rescanAll(entry.getKey(), entry.getValue());
            }
        });
        NeoForge.EVENT_BUS.addListener(StormShelter::chunkLoad);
        NeoForge.EVENT_BUS.addListener(StormShelter::chunkUnload);
        NeoForge.EVENT_BUS.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                FIELDS.remove(level);
            }
        });
        NeoForge.EVENT_BUS.addListener(StormShelter::levelTick);
    }

    // ---- what stops the wind ----

    /** Whether a block stops the wind (cached per block state; cleared when tags reload). */
    public static boolean blocking(BlockState state) {
        if (state.isAir()) {
            return false;
        }
        synchronized (BLOCKS) {
            byte b = BLOCKS.getByte(state);
            if (b != 0) {
                return b == 2;
            }
            boolean blocks = computeBlocking(state);
            BLOCKS.put(state, (byte) (blocks ? 2 : 1));
            return blocks;
        }
    }

    private static boolean computeBlocking(BlockState state) {
        if (state.is(BlockTags.LEAVES) || state.is(PASSES)) {
            return false;
        }
        if (state.is(BLOCKING)) {
            return true;
        }
        VoxelShape face = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).getFaceShape(Direction.EAST);
        double area = 0;
        for (AABB box : face.toAabbs()) {
            area += (box.maxY - box.minY) * (box.maxZ - box.minZ);
        }
        return area >= 0.5;
    }

    // ---- the field of each world ----

    /** The world's field, made if this world has none yet (its loaded chunks are then read as they are asked for). */
    public static LeeField field(ServerLevel level) {
        synchronized (FIELDS) {
            return FIELDS.computeIfAbsent(level, l -> new LeeField(settings.params(), fallback(l)));
        }
    }

    private static LeeField existing(Level level) {
        if (!(level instanceof ServerLevel server)) {
            return null;
        }
        synchronized (FIELDS) {
            return FIELDS.get(server);
        }
    }

    /** Roshar's height function where no chunk is loaded; elsewhere the nearest loaded edge. */
    private static LeeField.Fallback fallback(ServerLevel level) {
        if (Realms.isRoshar(level)) {
            RosharMap map = RosharMap.get();
            return (x, z) -> map.surfaceAt(x + 0.5, z + 0.5);
        }
        return (x, z) -> Double.NaN;
    }

    private static void chunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        LeeField f = Realms.isRoshar(level) ? field(level) : existing(level);
        if (f != null) {
            build(f, chunk);
        }
    }

    private static void chunkUnload(ChunkEvent.Unload event) {
        LeeField f = existing(event.getLevel() instanceof Level l ? l : null);
        if (f != null) {
            f.remove(event.getChunk().getPos().x, event.getChunk().getPos().z);
        }
    }

    private static void build(LeeField f, LevelChunk chunk) {
        long t0 = System.nanoTime();
        short[] top = new short[256];
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                top[lz << 4 | lx] = (short) scanTop(chunk, lx, lz);
            }
        }
        f.build(chunk.getPos().x, chunk.getPos().z, top);
        buildNanos += System.nanoTime() - t0;
        chunksRead++;
    }

    /** The top of a column: one above the highest block that stops the wind (searched down from the heightmap). */
    static int scanTop(LevelChunk chunk, int lx, int lz) {
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz);
        int floor = Math.max(chunk.getMinBuildHeight(), y - settings.scanLimit());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(chunk.getPos().getBlockX(lx), y,
                chunk.getPos().getBlockZ(lz));
        for (; y >= floor; y--) {
            pos.setY(y);
            if (blocking(chunk.getBlockState(pos))) {
                return y + 1;
            }
        }
        return floor;
    }

    private static void rescanAll(ServerLevel level, LeeField f) {
        f.params(settings.params());
        for (long key : f.keys()) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(LeeField.keyX(key), LeeField.keyZ(key));
            if (chunk != null) {
                build(f, chunk);
            }
        }
    }

    /** A block in a loaded chunk changed ({@code mixin/LevelChunkShelterMixin}): did the column's top move? */
    public static void blockChanged(LevelChunk chunk, BlockPos pos, BlockState before, BlockState after) {
        LeeField f = existing(chunk.getLevel());
        if (f == null) {
            return;
        }
        boolean was = blocking(before);
        boolean is = blocking(after);
        if (was == is) {
            return;
        }
        double top = f.top(pos.getX(), pos.getZ());
        if (Double.isNaN(top) || f.get(chunk.getPos().x, chunk.getPos().z) == null) {
            return; // not read yet: it will be when asked for
        }
        int newTop;
        if (is && pos.getY() + 1 > top) {
            newTop = pos.getY() + 1;
        } else if (!is && pos.getY() + 1 == (int) top) {
            newTop = scanTop(chunk, pos.getX() & 15, pos.getZ() & 15);
        } else {
            return;
        }
        f.topChanged(pos.getX(), pos.getZ(), newTop);
    }

    private static void levelTick(LevelTickEvent.Post event) {
        LeeField f = existing(event.getLevel());
        if (f == null) {
            return;
        }
        ServerLevel level = (ServerLevel) event.getLevel();
        long t0 = System.nanoTime();
        f.process(settings.chunksPerTick());
        processNanos += System.nanoTime() - t0;
        if (Boolean.getBoolean("stormlight_archive.leestats") && level.getGameTime() % 200 == 0) {
            com.mojang.logging.LogUtils.getLogger().info("Storm shadow map, {}: {}", level.dimension().location(), stats(level));
        }
        int audit = settings.auditPerSecond();
        if (audit > 0 && level.getGameTime() % 20 == 0) {
            audit(level, f, audit);
        }
    }

    /** Re-reads a few random columns of every held chunk, for edits that skipped setBlockState. */
    private static void audit(ServerLevel level, LeeField f, int perChunk) {
        var rnd = level.random;
        for (long key : f.keys()) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(LeeField.keyX(key), LeeField.keyZ(key));
            LeeField.Chunk c = f.get(LeeField.keyX(key), LeeField.keyZ(key));
            if (chunk == null || c == null) {
                continue;
            }
            for (int n = 0; n < perChunk; n++) {
                int lx = rnd.nextInt(16);
                int lz = rnd.nextInt(16);
                int top = scanTop(chunk, lx, lz);
                if (top != c.top[lz << 4 | lx]) {
                    f.topChanged(chunk.getPos().getBlockX(lx), chunk.getPos().getBlockZ(lz), top);
                }
            }
        }
    }

    /** Makes sure the chunks round a place are read and settled (a world's first ask, or a GameTest). */
    public static LeeField ensure(ServerLevel level, int x, int z) {
        LeeField f = field(level);
        int cx = x >> 4;
        int cz = z >> 4;
        if (f.get(cx, cz) == null) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(cx + dx, cz + dz);
                    if (chunk != null && f.get(cx + dx, cz + dz) == null) {
                        build(f, chunk);
                    }
                }
            }
            f.process(256);
        } else if (f.pending() > 0) {
            f.process(settings.chunksPerTick()); // a change earlier this tick reads as made
        }
        return f;
    }

    /** Recomputes everything pending now (tests and commands; play leaves it to the tick). */
    public static void flush(ServerLevel level) {
        LeeField f = existing(level);
        if (f != null) {
            f.process(Integer.MAX_VALUE);
        }
    }

    /** Reads the chunks round a place again from their blocks (the rebuild command). */
    public static int rebuild(ServerLevel level, int x, int z, int radiusChunks) {
        LeeField f = field(level);
        int n = 0;
        for (int dx = -radiusChunks; dx <= radiusChunks; dx++) {
            for (int dz = -radiusChunks; dz <= radiusChunks; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow((x >> 4) + dx, (z >> 4) + dz);
                if (chunk != null) {
                    build(f, chunk);
                    n++;
                }
            }
        }
        f.process(Integer.MAX_VALUE);
        return n;
    }

    // ---- reading it ----

    /** The lee line over a column in blocks: a point below it is in the storm's shadow. */
    public static double lee(Level level, int x, int z) {
        if (!(level instanceof ServerLevel server)) {
            return Double.NEGATIVE_INFINITY;
        }
        return ensure(server, x, z).lee(x, z);
    }

    /** The top of what stops the wind in a column (block y + 1). */
    public static double top(Level level, int x, int z) {
        if (!(level instanceof ServerLevel server)) {
            return Double.NaN;
        }
        return ensure(server, x, z).top(x, z);
    }

    /** How exposed a point is from the map alone: 1 at or above the lee line, 0 {@code full_depth} under it. */
    public static double exposureAt(Level level, int x, int z, double y) {
        double lee = lee(level, x, z);
        return Mth.clamp(1 - (lee - y) / settings.fullDepth(), 0, 1);
    }

    /**
     * How much of the storm reaches an entity, 0 (deep lee) to 1 (open ground). The map, at the middle of its body (so
     * crouching hides more of it). Under cover (something that stops the wind over its head), short rays east at feet,
     * body and head too: a ray that reaches the open within {@code doorway_blocks} lets in as much storm as is out
     * there, so an east doorway is a draught and a back room is calm.
     */
    public static double exposure(Level level, Entity e) {
        return exposureAt(level, e.getX(), e.getY(), e.getZ(), e.getBbHeight(), e.getEyeY() - e.getY());
    }

    /** {@link #exposure} for a body standing at a place ({@code height} tall, eyes {@code eye} up), there or not. */
    public static double exposureAt(Level level, double px, double py, double pz, double height, double eye) {
        int x = Mth.floor(px);
        int z = Mth.floor(pz);
        double body = py + height * 0.5;
        double eyeY = py + eye;
        double exposure = exposureAt(level, x, z, body);
        if (exposure >= 1) {
            return 1;
        }
        if (top(level, x, z) > eyeY) {
            double door = (ray(level, x, py + 0.2, z) + ray(level, x, body, z) + ray(level, x, eyeY, z)) / 3;
            exposure = Math.max(exposure, door);
        }
        return exposure;
    }

    private static double ray(Level level, int x, double y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, Mth.floor(y), z);
        for (int i = 1; i <= settings.doorwayBlocks(); i++) {
            pos.setX(x + i);
            if (blocking(level.getBlockState(pos))) {
                return 0;
            }
            if (top(level, x + i, z) <= y) {
                return exposureAt(level, x + i, z, y);
            }
        }
        return 0;
    }

    /** Above the lee line the wind grows with height: 1 at or under it, up to {@code height_max}. */
    public static double heightBoost(Level level, Entity e) {
        double above = e.getEyeY() - lee(level, Mth.floor(e.getX()), Mth.floor(e.getZ()));
        return Math.min(settings.heightMax(), 1 + Math.max(0, above) / settings.heightBlocks());
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new com.google.gson.Gson(), "stormlight");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            JsonElement e = files.get(StormlightArchive.id("shelter"));
            settings = ShelterSettings.of(e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject());
            synchronized (FIELDS) {
                for (LeeField f : FIELDS.values()) {
                    f.params(settings.params());
                }
            }
        }
    }
}
