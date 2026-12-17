package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Yeddaw, the trench city of Tashikk ({@code stormlight_archive:yeddaw}; docs/plans/roshar-regions/makabak.md). Canon
 * (Edgedancer 2, 4, 8, 11): cut into the ground by hired Shardblades; trenches of many widths that interconnect like a
 * maze in a rough spiral toward the middle, where the mound of the Grand Indicium rises over the ground; the city slopes
 * down from it so storm water drains out; homes cut into the trench walls, doors and windows bored into the rock, the
 * walls painted bright colours in columns, one building from the next, the doors raised up steps against the runoff;
 * farms on the ground between the trenches; vines on the lee side of walls. Ours: a spiral trench and spokes worked out
 * from each column's place (so every chunk in the city builds its own part, with no size limit), painted facades in
 * colour columns, raised doors with a step, windows, lee vines on the west-facing walls, rockbud rows on the flats.
 * Gardens (canon, Edgedancer 8): on the wall tops, bowl-like hollows in the stone, with a few bridges between them over
 * the trenches, too few to go round the city by. Ours: a bowl where the wall top is wide enough, planted from
 * {@code garden}, and now and then a plank bridge from one bowl straight to the next across the trenches between.
 */
public class YeddawFeature extends Feature<YeddawFeature.Config> {
    public record Config(int x, int z, int radius, int depth, int spacing, int spokes, BlockState floor,
                         BlockState indicium, BlockState step, BlockState vine, BlockState crop, BlockState brittle,
                         List<BlockState> paints, BlockState bridge, List<BlockState> garden)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Config::x),
                Codec.INT.fieldOf("z").forGetter(Config::z),
                Codec.intRange(40, 600).fieldOf("radius").forGetter(Config::radius),
                Codec.intRange(3, 30).fieldOf("depth").forGetter(Config::depth),
                Codec.intRange(10, 60).fieldOf("spacing").forGetter(Config::spacing),
                Codec.intRange(0, 16).fieldOf("spokes").forGetter(Config::spokes),
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                BlockState.CODEC.fieldOf("indicium").forGetter(Config::indicium),
                BlockState.CODEC.fieldOf("step").forGetter(Config::step),
                BlockState.CODEC.fieldOf("vine").forGetter(Config::vine),
                BlockState.CODEC.fieldOf("crop").forGetter(Config::crop),
                BlockState.CODEC.fieldOf("brittle").forGetter(Config::brittle),
                BlockState.CODEC.listOf().fieldOf("paints").forGetter(Config::paints),
                BlockState.CODEC.fieldOf("bridge").forGetter(Config::bridge),
                BlockState.CODEC.listOf().fieldOf("garden").forGetter(Config::garden)).apply(i, Config::new));
    }

    private static final int INDICIUM = 14, PLAZA = 22, GARDEN_CELL = 22, BOWL = 4;
    private static final double BRIDGE_CHANCE = 0.35;

    public YeddawFeature() {
        super(Config.CODEC);
    }

    /** Whether this column is in a trench (pure: any chunk asks it of any column). */
    public static boolean trench(Config c, int x, int z) {
        double dx = x - c.x(), dz = z - c.z(), r = Math.sqrt(dx * dx + dz * dz);
        if (r > c.radius() || r < INDICIUM) {
            return false;
        }
        if (r < PLAZA) {
            return true;                                      // the ring round the Indicium
        }
        double theta = Math.atan2(dz, dx);
        double s = (r - PLAZA) / c.spacing() - theta / Mth.TWO_PI;    // a spiral arm at each whole s
        long arm = Math.round(s);
        double half = 2.0 + 2.0 * hash(arm, 17);                     // widths four to eight
        if (Math.abs(s - arm) * c.spacing() < half) {
            return true;
        }
        if (c.spokes() > 0) {
            double sector = Mth.TWO_PI / c.spokes();
            long k = Math.round(theta / sector);
            // spokes don't all run the whole way: each starts and stops at its own rings (the maze)
            double from = PLAZA + hash(k, 5) * c.radius() * 0.3, to = c.radius() * (0.6 + 0.4 * hash(k, 9));
            return r > from && r < to && Math.abs(theta - k * sector) * r < 1.5 + hash(k, 3) * 1.5;
        }
        return false;
    }

    /** The middle of the garden bowl in a garden cell, or null if the wall top there is too narrow for one (pure). */
    public static int[] garden(Config c, int cellX, int cellZ) {
        long key = cellX * 341873128712L + cellZ * 132897987541L;
        int gx = c.x() + cellX * GARDEN_CELL + (int) (hash(key, 21) * (GARDEN_CELL - 8)) - (GARDEN_CELL - 8) / 2;
        int gz = c.z() + cellZ * GARDEN_CELL + (int) (hash(key, 22) * (GARDEN_CELL - 8)) - (GARDEN_CELL - 8) / 2;
        double r = Math.sqrt(Mth.square(gx - c.x()) + Mth.square(gz - c.z()));
        if (r < PLAZA + BOWL + 2 || r > c.radius() - BOWL - 2 || trench(c, gx, gz)) {
            return null;
        }
        for (int k = 0; k < 12; k++) {         // room all round: no trench within a stride of the bowl's rim
            double a = k * Mth.TWO_PI / 12;
            if (trench(c, gx + (int) Math.round(Math.cos(a) * (BOWL + 2)), gz + (int) Math.round(Math.sin(a) * (BOWL + 2)))) {
                return null;
            }
        }
        return new int[] {gx, gz};
    }

    /** The gardens and bridges near a chunk, worked out once for all its columns. */
    record Plan(List<int[]> gardens, List<int[][]> bridges) {
        static Plan near(Config c, int x0, int z0) {
            List<int[]> gardens = new java.util.ArrayList<>();
            List<int[][]> bridges = new java.util.ArrayList<>();
            int ca = Math.floorDiv(x0 - c.x() + GARDEN_CELL / 2, GARDEN_CELL), cb = Math.floorDiv(z0 - c.z() + GARDEN_CELL / 2, GARDEN_CELL);
            for (int i = ca - 2; i <= ca + 2; i++) {
                for (int j = cb - 2; j <= cb + 2; j++) {
                    int[] a = garden(c, i, j);
                    if (a == null) {
                        continue;
                    }
                    gardens.add(a);
                    for (int[] n : new int[][] {{i + 1, j}, {i, j + 1}}) {
                        int[] b = bridgeTo(c, i, j, n);
                        if (b != null) {
                            bridges.add(new int[][] {a, b});
                        }
                    }
                }
            }
            return new Plan(gardens, bridges);
        }

        int bowl(int x, int z) {
            for (int[] g : gardens) {
                double d = Math.sqrt(Mth.square(x - g[0]) + Mth.square(z - g[1]));
                if (d <= BOWL) {
                    return d <= BOWL - 1.5 ? 2 : 1;
                }
            }
            return 0;
        }

        boolean bridge(int x, int z) {
            for (int[][] b : bridges) {
                if (nearSegment(x, z, b[0], b[1])) {
                    return true;
                }
            }
            return false;
        }
    }

    /** The far end of the bridge from garden cell i, j to neighbour cell n, or null if there is none (pure). */
    private static int[] bridgeTo(Config c, int i, int j, int[] n) {
        if (hash(i * 92821L + j * 68917L + n[0] * 7L + n[1] * 13L, 23) >= BRIDGE_CHANCE) {
            return null;
        }
        return garden(c, n[0], n[1]);
    }

    /** How far below the wall top the garden bowl's floor is at this column: 0 outside every bowl (pure). */
    public static int bowl(Config c, int x, int z) {
        int cx = Math.floorDiv(x - c.x() + GARDEN_CELL / 2, GARDEN_CELL), cz = Math.floorDiv(z - c.z() + GARDEN_CELL / 2, GARDEN_CELL);
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                int[] g = garden(c, i, j);
                if (g != null) {
                    double d = Math.sqrt(Mth.square(x - g[0]) + Mth.square(z - g[1]));
                    if (d <= BOWL) {
                        return d <= BOWL - 1.5 ? 2 : 1;
                    }
                }
            }
        }
        return 0;
    }

    /** Whether a bridge between two gardens crosses this column (pure). Bridges run to the east and south neighbours. */
    public static boolean bridge(Config c, int x, int z) {
        int cx = Math.floorDiv(x - c.x() + GARDEN_CELL / 2, GARDEN_CELL), cz = Math.floorDiv(z - c.z() + GARDEN_CELL / 2, GARDEN_CELL);
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                int[] a = garden(c, i, j);
                if (a == null) {
                    continue;
                }
                for (int[] n : new int[][] {{i + 1, j}, {i, j + 1}}) {
                    int[] b = bridgeTo(c, i, j, n);
                    if (b != null && nearSegment(x, z, a, b)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean nearSegment(int x, int z, int[] a, int[] b) {
        double dx = b[0] - a[0], dz = b[1] - a[1], len2 = dx * dx + dz * dz;
        double t = Mth.clamp(((x - a[0]) * dx + (z - a[1]) * dz) / len2, 0, 1);
        return Mth.square(x - (a[0] + t * dx)) + Mth.square(z - (a[1] + t * dz)) <= 1.0;
    }

    /** How deep a trench floor is here: deeper outward, so the city drains away from the Indicium. */
    private static int depth(Config c, int x, int z) {
        double r = Math.sqrt(Mth.square(x - c.x()) + Mth.square(z - c.z()));
        return c.depth() + (int) (3 * r / c.radius());
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Config c = ctx.config();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        boolean any = false;
        Plan plan = Plan.near(c, x0 + 8, z0 + 8);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                double r = Math.sqrt(Mth.square(x - c.x()) + Mth.square(z - c.z()));
                if (r > c.radius()) {
                    continue;
                }
                any = true;
                int ground = ground(level, x, z);
                if (r < INDICIUM) {        // the Grand Indicium: a mound of dressed stone over the city
                    int h = (int) (Math.sqrt(INDICIUM * INDICIUM - r * r) * 0.9);
                    for (int y = ground; y <= ground + h; y++) {
                        level.setBlock(m.set(x, y, z), c.indicium(), 2);
                    }
                    continue;
                }
                if (trench(c, x, z)) {
                    int floor = ground - depth(c, x, z);
                    level.setBlock(m.set(x, floor, z), c.floor(), 2);
                    for (int y = floor + 1; y <= ground + 2; y++) {
                        level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    if (plan.bridge(x, z)) {       // a bridge across, level with the wall tops
                        level.setBlock(m.set(x, ground - 1, z), c.bridge(), 2);
                    }
                    continue;
                }
                wall(level, c, plan, x, z, ground, m);
            }
        }
        return any;
    }

    /** A solid column: facades on any side that faces a trench, rockbuds on top of the flats. */
    private static void wall(WorldGenLevel level, Config c, Plan plan, int x, int z, int ground, BlockPos.MutableBlockPos m) {
        boolean facade = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int nx = x + d.getStepX(), nz = z + d.getStepZ();
            if (!trench(c, nx, nz)) {
                continue;
            }
            facade = true;
            int floor = ground - depth(c, nx, nz);
            // paint in columns: a colour per stretch of six blocks along the wall
            int along = d.getAxis() == Direction.Axis.X ? z : x;
            BlockState paint = c.paints().get((int) (hash(Math.floorDiv(along, 6) * 31L + (d.getAxis() == Direction.Axis.X ? x : z), 1)
                    * c.paints().size()) % c.paints().size());
            int top = Math.min(ground - 1, floor + 6);
            for (int y = floor + 1; y <= top; y++) {
                level.setBlock(m.set(x, y, z), paint, 2);
            }
            long h = hash(x * 73856093L ^ z * 19349663L, 2) < 0.12 ? 1 : 0;
            if (h == 1 && top >= floor + 5) {
                // a door raised up steps cut in the stone (canon: three or four steps up, against the runoff): the
                // doorway two up, two steps out into the trench, a third at the sill
                level.setBlock(m.set(x, floor + 3, z), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(m.set(x, floor + 4, z), Blocks.AIR.defaultBlockState(), 2);
                BlockState step = c.step().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                        ? c.step().setValue(BlockStateProperties.HORIZONTAL_FACING, d.getOpposite()) : c.step();
                level.setBlock(m.set(x, floor + 2, z), step, 2);
                level.setBlock(m.set(x, floor + 1, z), c.floor(), 2);
                level.setBlock(m.set(nx, floor + 1, nz), step, 2);
            } else if (hash(x * 83492791L ^ z * 2971215073L, 3) < 0.18 && top >= floor + 5) {
                level.setBlock(m.set(x, floor + 4, z), Blocks.AIR.defaultBlockState(), 2);   // a window
            }
            if (d == Direction.EAST && hash(x * 31L + z * 17L, 6) < 0.5) {
                // the wall's top on its storm (east) side: brittles, where the lee side has vines (canon, Edgedancer 11)
                BlockPos lip = new BlockPos(x, ground, z);
                if (level.getBlockState(lip).isAir()) {
                    level.setBlock(lip, c.brittle(), 2);
                }
            }
            if (d == Direction.WEST) {        // the wall's face looks west, the lee: vines down it
                BlockState vine = c.vine().getBlock() instanceof MultifaceBlock
                        ? c.vine().setValue(MultifaceBlock.getFaceProperty(Direction.EAST), true) : c.vine();
                for (int y = floor + 5; y <= ground - 1; y++) {
                    if (level.getBlockState(m.set(nx, y, nz)).isAir() && hash(y * 7L + nx * 13L + nz, 4) < 0.7) {
                        level.setBlock(m, vine, 2);
                    }
                }
            }
        }
        int bowl = facade ? 0 : plan.bowl(x, z);
        if (bowl > 0) {                       // a garden: a hollow in the wall top, planted
            for (int y = ground - bowl; y < ground; y++) {
                level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
            double h = hash(x * 49157L + z * 98317L, 24);
            if (!c.garden().isEmpty() && h < 0.6) {
                BlockState plant = c.garden().get((int) (h / 0.6 * c.garden().size()) % c.garden().size());
                BlockPos at = new BlockPos(x, ground - bowl, z);
                if (plant.canSurvive(level, at)) {
                    level.setBlock(at, plant, 2);
                }
            }
            return;
        }
        if (!facade && Math.floorMod(x + z, 3) == 0 && Math.floorMod(x - z, 2) == 0 && !nearTrench(c, x, z)) {
            BlockPos above = new BlockPos(x, ground, z);
            if (level.getBlockState(above).isAir() || level.getBlockState(above).canBeReplaced()) {
                level.setBlock(above, c.crop(), 2);
            }
        }
    }

    private static boolean nearTrench(Config c, int x, int z) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (trench(c, x + dx, z + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The first open block over the rock (plants count as open). */
    private static int ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced()) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.getY();
    }

    /** A steady 0-1 value for a number and a salt. */
    private static double hash(long n, int salt) {
        long h = n * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
