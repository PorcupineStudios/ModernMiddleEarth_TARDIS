package com.porcupinestudios.lotrport.world.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.lotrport.world.map.Landmarks;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/**
 * Feature {@code lotr_port:landmark_falls}, once per chunk after the plants: the waterfalls of the designed places
 * ({@link Landmarks}: Rivendell's falls off both rims, the fall onto the terrace, its stream and the three strands off
 * its front). Each fall is placed whole while its chunk generates, not left to flow in front of the player:
 * <ol>
 * <li>the lip: where the ground drops 4 or more between two columns near the planned lip, walking outwards;</li>
 * <li>the face under the lip is cut sheer to the foot (an alcove, one block wider each side), so the water falls
 * free instead of running down the face's steps;</li>
 * <li>its stream runs back {@code back} blocks into the land from a spring, in a bed two deep;</li>
 * <li>the falling water from the lip to a plunge pool at the foot, which spills down the scree; where the wall steps
 * back in an inner cliff band, the pool is on its ledge and a channel takes the water across to the ledge's edge, where it
 * falls again (up to four drops).</li>
 * </ol>
 * The terrace's stream is a channel of standing water across the shelf and along its front to the strands. Only
 * natural ground is cut (never a building's blocks): the Last Homely House's bridge stays over its stream.
 */
public final class LandmarkFallsFeature extends Feature<LandmarkFallsFeature.Config> {
    public record Config(Block bed, Block bank, Block pool, Block spring) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("bed").forGetter(Config::bed),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("bank").forGetter(Config::bank),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("pool").forGetter(Config::pool),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("spring").forGetter(Config::spring))
                .apply(i, Config::new));
    }

    /** Most blocks the drop is looked for over, inwards and outwards of the planned lip. */
    private static final int SEARCH = 12;
    /** A drop of at least this between two columns is the lip. */
    private static final int LIP_DROP = 4;

    public LandmarkFallsFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        if (!(context.chunkGenerator().getBiomeSource()
                instanceof com.porcupinestudios.lotrport.world.map.MapBiomeSource)) {
            return false;
        }
        MiddleEarthMap map = MiddleEarthMap.get();
        if (!map.landmarks().any()) {
            return false;
        }
        WorldGenLevel level = context.level();
        int x0 = context.origin().getX() & ~15;
        int z0 = context.origin().getZ() & ~15;
        boolean placed = false;
        for (Landmarks.Landmark l : map.landmarks().all()) {
            if (!l.inDomain(x0, z0) && !l.inDomain(x0 + 15, z0 + 15) && !l.inDomain(x0, z0 + 15)
                    && !l.inDomain(x0 + 15, z0)) {
                continue;
            }
            for (Landmarks.Fall f : l.falls((x, z) -> (int) Math.floor(map.mapHeightAt(x, z)))) {
                double[] lip = f.lip();
                int lx = (int) Math.floor(lip[0]);
                int lz = (int) Math.floor(lip[1]);
                if (lx >= x0 && lx < x0 + 16 && lz >= z0 && lz < z0 + 16) {
                    placed |= fall(level, context.config(), f, x0, z0);
                }
            }
            placed |= terraceStream(level, context.config(), map, l, x0, z0);
        }
        return placed;
    }

    /** Whether a block is the land's own (rock, soil, the cliff dressing), which falls and streams may cut. */
    static boolean natural(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.CALCITE) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.COBBLESTONE)
                || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.CLAY) || s.is(BlockTags.TERRACOTTA)
                || s.is(Blocks.SANDSTONE) || s.is(Blocks.SMOOTH_SANDSTONE) || s.is(Blocks.SNOW_BLOCK)
                || s.is(Blocks.PACKED_ICE) || s.is(BlockTags.STONE_ORE_REPLACEABLES) || isLotrRock(s);
    }

    private static boolean isLotrRock(BlockState s) {
        var id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return id.getNamespace().equals("lotr_port")
                && (id.getPath().equals("lichen_stone") || id.getPath().equals("weathered_stone")
                        || id.getPath().endsWith("_rock") || id.getPath().equals("scree"));
    }

    /** Whether a block is in the way but no part of the ground (plants, leaves, logs, snow layers, vines). */
    static boolean clutter(BlockState s) {
        return s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)
                || s.is(Blocks.VINE) || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS);
    }

    /** The top of the natural ground at a column (looking through plants, trees and water). */
    static int ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x,
                z), z);
        int min = level.getMinBuildHeight();
        while (p.getY() > min) {
            p.move(Direction.DOWN);
            BlockState s = level.getBlockState(p);
            if (natural(s)) {
                return p.getY();
            }
            if (!clutter(s) && !s.getFluidState().is(Fluids.WATER)) {
                return p.getY(); // a building: its top counts
            }
        }
        return min;
    }

    /** Whether a position is in the chunks a feature of chunk (x0, z0) may write (it and its neighbours). */
    private static boolean writable(int x, int z, int x0, int z0) {
        return x >= x0 - 16 && x < x0 + 32 && z >= z0 - 16 && z < z0 + 32;
    }

    private static Direction cardinal(double dx, double dz) {
        return Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
    }

    private static void setIfWritable(WorldGenLevel level, BlockPos.MutableBlockPos p, BlockState s, int x0, int z0) {
        if (writable(p.getX(), p.getZ(), x0, z0)) {
            level.setBlock(p, s, 2);
        }
    }

    /** One waterfall; false if no drop was found near its planned lip. */
    private static boolean fall(WorldGenLevel level, Config config, Landmarks.Fall f, int x0, int z0) {
        double[] pt = f.landmark().point(f.s());
        Direction out = cardinal(-f.side() * pt[2], -f.side() * pt[3]); // towards the valley
        Direction across = out.getClockWise();
        double[] lip = f.lip();
        int sx = (int) Math.floor(lip[0]) - out.getStepX() * SEARCH;
        int sz = (int) Math.floor(lip[1]) - out.getStepZ() * SEARCH;
        // 1. the lip: the last high column before the drop
        int[] first = nextLip(level, sx, sz, out, SEARCH * 2, x0, z0);
        if (first == null) {
            return false;
        }
        int lipX = first[0];
        int lipZ = first[1];
        int lipTop = first[2];
        int[] foot = foot(level, lipX, lipZ, out, x0, z0);
        if (lipTop - foot[1] < 6) {
            return false;
        }
        int lo = -(f.width() - 1) / 2;
        int hi = lo + f.width() - 1;
        // the stream's surface at the lip (the terrace's strands: its channel's one level)
        int water = f.kind() == Landmarks.FallKind.STRAND ? f.landmark().terraceWaterY() : lipTop - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState source = Blocks.WATER.defaultBlockState();
        List<BlockPos> ticks = new ArrayList<>();
        // 2. the stream back into the land: bed two deep, a spring at its head
        for (int b = 0; b <= f.back(); b++) {
            for (int l = lo; l <= hi; l++) {
                int x = lipX - out.getStepX() * b + across.getStepX() * l;
                int z = lipZ - out.getStepZ() * b + across.getStepZ() * l;
                if (!writable(x, z, x0, z0)) {
                    continue;
                }
                channel(level, config, x, z, water, p);
                if (b == f.back() && f.back() > 0) {
                    BlockPos head = new BlockPos(x - out.getStepX(), water, z - out.getStepZ());
                    if (writable(head.getX(), head.getZ(), x0, z0)) {
                        level.setBlock(head, config.spring().defaultBlockState(), 2);
                    }
                }
            }
            // banks where the land dips under the stream
            for (int l : new int[] { lo - 1, hi + 1 }) {
                int x = lipX - out.getStepX() * b + across.getStepX() * l;
                int z = lipZ - out.getStepZ() * b + across.getStepZ() * l;
                if (writable(x, z, x0, z0) && b > 0 && clutter(level.getBlockState(p.set(x, water, z)))) {
                    level.setBlock(p, config.bank().defaultBlockState(), 2);
                }
            }
        }
        // 3. down the wall: a drop to each ledge of the inner cliff bands, a pool there, a channel across the ledge to
        // its edge, and on down, until the water reaches the scree
        double scree = pt[7] + f.landmark().talusWidth() * 0.5;
        for (int stage = 0; stage < 4; stage++) {
            if (stage > 0) {
                foot = foot(level, lipX, lipZ, out, x0, z0);
                if (water - foot[1] < 3) {
                    break;
                }
            }
            drop(level, config, lipX, lipZ, water, foot[0], foot[1], out, across, lo, hi, x0, z0, ticks, p);
            if (foot[1] <= scree || f.kind() == Landmarks.FallKind.TERRACE_UPPER) {
                break; // on the scree (or the terrace's shelf, whose stream takes it on)
            }
            int fx = lipX + out.getStepX() * foot[0];
            int fz = lipZ + out.getStepZ() * foot[0];
            int[] next = nextLip(level, fx, fz, out, 32, x0, z0);
            if (next == null) {
                break;
            }
            int ledge = foot[1]; // the pool's surface
            int run = Math.abs(next[0] - fx) + Math.abs(next[1] - fz);
            for (int i = 1; i <= run; i++) {
                for (int l = lo; l <= hi; l++) {
                    int x = fx + out.getStepX() * i + across.getStepX() * l;
                    int z = fz + out.getStepZ() * i + across.getStepZ() * l;
                    if (writable(x, z, x0, z0)) {
                        channel(level, config, x, z, ledge, p);
                    }
                }
            }
            lipX = next[0];
            lipZ = next[1];
            water = ledge;
        }
        for (BlockPos t : ticks) {
            level.scheduleTick(t, level.getFluidState(t).getType(), 0);
        }
        return true;
    }

    /** Walking outwards up to {@code reach} blocks: the last column before a drop of {@link #LIP_DROP} (x, z, top). */
    private static int[] nextLip(WorldGenLevel level, int sx, int sz, Direction out, int reach, int x0, int z0) {
        int prev = ground(level, sx, sz);
        for (int i = 1; i <= reach; i++) {
            int x = sx + out.getStepX() * i;
            int z = sz + out.getStepZ() * i;
            if (!writable(x, z, x0, z0)) {
                return null;
            }
            int g = ground(level, x, z);
            if (prev - g >= LIP_DROP) {
                return new int[] { x - out.getStepX(), z - out.getStepZ(), prev };
            }
            prev = g;
        }
        return null;
    }

    /** The foot of the drop below a lip: blocks out from it and the ground there (outwards while still steep). */
    private static int[] foot(WorldGenLevel level, int lipX, int lipZ, Direction out, int x0, int z0) {
        int footO = 1;
        int footY = ground(level, lipX + out.getStepX(), lipZ + out.getStepZ());
        for (int o = 1; o <= 24; o++) {
            int x = lipX + out.getStepX() * o;
            int z = lipZ + out.getStepZ() * o;
            int nx = x + out.getStepX();
            int nz = z + out.getStepZ();
            if (!writable(nx, nz, x0, z0)) {
                break;
            }
            int g = ground(level, x, z);
            footO = o;
            footY = g;
            if (g <= ground(level, nx, nz) + 1) {
                break;
            }
        }
        return new int[] { footO, footY };
    }

    /** A stream bed at a column: standing water at {@code water}, its bed under it, clear above. */
    private static void channel(WorldGenLevel level, Config config, int x, int z, int water,
            BlockPos.MutableBlockPos p) {
        int g = ground(level, x, z);
        for (int y = water + 1; y <= Math.max(g, water + 1) + 1; y++) {
            p.set(x, y, z);
            BlockState s = level.getBlockState(p);
            if (natural(s) || clutter(s)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            }
        }
        level.setBlock(p.set(x, water, z), Blocks.WATER.defaultBlockState(), 2);
        level.setBlock(p.set(x, water - 1, z), config.bed().defaultBlockState(), 2);
    }

    /** One drop: the face under the lip cut sheer (an alcove), the water falling free, and its pool at the foot. */
    private static void drop(WorldGenLevel level, Config config, int lipX, int lipZ, int water, int footO, int footY,
            Direction out, Direction across, int lo, int hi, int x0, int z0, List<BlockPos> ticks,
            BlockPos.MutableBlockPos p) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState source = Blocks.WATER.defaultBlockState();
        for (int l = lo - 1; l <= hi + 1; l++) {
            boolean edge = l < lo || l > hi;
            for (int o = 1; o < footO; o++) {
                int x = lipX + out.getStepX() * o + across.getStepX() * l;
                int z = lipZ + out.getStepZ() * o + across.getStepZ() * l;
                int top = edge ? water - 2 : water + 1;
                for (int y = footY + 1; y <= top; y++) {
                    p.set(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (natural(s) || clutter(s)) {
                        setIfWritable(level, p, air, x0, z0);
                    }
                }
            }
        }
        BlockState lipFlow = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1);
        BlockState falling = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8);
        for (int l = lo; l <= hi; l++) {
            int x = lipX + out.getStepX() + across.getStepX() * l;
            int z = lipZ + out.getStepZ() + across.getStepZ() * l;
            if (!writable(x, z, x0, z0)) {
                continue;
            }
            level.setBlock(p.set(x, water, z), lipFlow, 2);
            for (int y = water - 1; y > footY; y--) {
                p.set(x, y, z);
                BlockState s = level.getBlockState(p);
                if (s.isAir() || clutter(s) || s.getFluidState().is(Fluids.WATER)) {
                    level.setBlock(p, falling, 2);
                }
            }
            ticks.add(new BlockPos(x, water, z));
        }
        for (int l = lo - 1; l <= hi + 1; l++) {
            for (int o = 1; o <= footO + 1; o++) {
                int x = lipX + out.getStepX() * o + across.getStepX() * l;
                int z = lipZ + out.getStepZ() * o + across.getStepZ() * l;
                if (!writable(x, z, x0, z0)) {
                    continue;
                }
                int g = ground(level, x, z);
                if (g < footY - 1) {
                    continue; // lower down the scree: the pool spills onto it
                }
                for (int y = footY + 1; y <= g + 1; y++) {
                    p.set(x, y, z);
                    if (natural(level.getBlockState(p)) || clutter(level.getBlockState(p))) {
                        level.setBlock(p, air, 2);
                    }
                }
                level.setBlock(p.set(x, footY - 2, z), config.pool().defaultBlockState(), 2);
                level.setBlock(p.set(x, footY - 1, z), source, 2);
                level.setBlock(p.set(x, footY, z), source, 2);
                if (o >= footO || l < lo || l > hi) {
                    ticks.add(new BlockPos(x, footY, z));
                }
            }
        }
    }

    /**
     * The terrace's stream: standing water a block under the shelf in a bed two deep, across the shelf from the pool at
     * its back and along its front to the strands; columns of this chunk only (it is longer than a feature may reach).
     */
    private static boolean terraceStream(WorldGenLevel level, Config config, MiddleEarthMap map,
            Landmarks.Landmark l, int x0, int z0) {
        if (l.terrace() == null) {
            return false;
        }
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                Landmarks.Geo g = map.landmarks().at(x, z);
                if (g == null || g.landmark() != l || !l.terraceChannel(g)) {
                    continue;
                }
                int water = l.terraceWaterY();
                for (int y = water; y <= water + 4; y++) {
                    p.set(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (natural(s) || clutter(s)) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                level.setBlock(p.set(x, water, z), Blocks.WATER.defaultBlockState(), 2);
                level.setBlock(p.set(x, water - 1, z), config.bed().defaultBlockState(), 2);
                level.scheduleTick(p.set(x, water, z).immutable(), Fluids.WATER, 0);
                any = true;
            }
        }
        return any;
    }
}
