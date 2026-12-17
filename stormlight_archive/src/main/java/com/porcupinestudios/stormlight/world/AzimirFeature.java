package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Azimir, the capital of Azir ({@code stormlight_archive:azimir}; docs/plans/roshar-regions/makabak.md). Canon (WoR
 * Interlude 9, Oathbringer; Fandom: Bronze Palace, Azir; Coppermind: Azimir, Grand Market; paraphrased): a city larger
 * than Kholinar and one of the safest; the Bronze Palace, the Prime's compound, where everything, the buildings and even
 * the garden's trees, is bronze by Soulcasting, a cluster of rounded, bulbous buildings, often with spires, ringed
 * completely by a wall; the Oathgate platform covered by a great bronze dome, the Grand Market, an indoor market round
 * the control building, which is kept as a religious monument of some kind; a people who love patterns. The oculus and
 * the control building's spire are ours (canon's control buildings are round, with a curved wall and a keyhole).
 *
 * <p>Ours: the Grand Market's dome over a floor of stalls under coloured canopies, the control building in the middle and
 * an oculus above it; the walled palace compound of bronze bulbs with spires among bronze trees; streets of flat-roofed
 * houses plastered sandstone-pale with patterned bands of glazed tile under their parapets. City-scale: every column follows from
 * {@link #kind}, so each chunk builds its own part. Copper stands in for bronze (waxed, so it stays bright). Layout,
 * sizes and blocks are our guesses.
 */
public class AzimirFeature extends Feature<AzimirFeature.Config> {
    public record Layout(int x, int z, int radius, int dome, int palace, int baseY) {
        public static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Layout::x),
                Codec.INT.fieldOf("z").forGetter(Layout::z),
                Codec.intRange(60, 300).fieldOf("radius").forGetter(Layout::radius),
                Codec.intRange(12, 48).fieldOf("dome").forGetter(Layout::dome),
                Codec.intRange(24, 80).fieldOf("palace").forGetter(Layout::palace),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Layout::baseY)).apply(i, Layout::new));
    }

    public record Palette(BlockState bronze, BlockState bronzeCut, BlockState foliage, BlockState spire, BlockState stone,
                          BlockState street, BlockState window, BlockState door, List<BlockState> tiles,
                          List<BlockState> canopies, BlockState post, BlockState inlay) {
        public static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("bronze").forGetter(Palette::bronze),
                BlockState.CODEC.fieldOf("bronze_cut").forGetter(Palette::bronzeCut),
                BlockState.CODEC.fieldOf("foliage").forGetter(Palette::foliage),
                BlockState.CODEC.fieldOf("spire").forGetter(Palette::spire),
                BlockState.CODEC.fieldOf("stone").forGetter(Palette::stone),
                BlockState.CODEC.fieldOf("street").forGetter(Palette::street),
                BlockState.CODEC.fieldOf("window").forGetter(Palette::window),
                BlockState.CODEC.fieldOf("door").forGetter(Palette::door),
                BlockState.CODEC.listOf().fieldOf("tiles").forGetter(Palette::tiles),
                BlockState.CODEC.listOf().fieldOf("canopies").forGetter(Palette::canopies),
                BlockState.CODEC.fieldOf("post").forGetter(Palette::post),
                BlockState.CODEC.fieldOf("inlay").forGetter(Palette::inlay)).apply(i, Palette::new));
    }

    public record Config(Layout layout, Palette palette) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Layout.CODEC.fieldOf("layout").forGetter(Config::layout),
                Palette.CODEC.fieldOf("palette").forGetter(Config::palette)).apply(i, Config::new));
    }

    public enum Kind { OUTSIDE, MARKET, PALACE, HOUSE, AVENUE, STREET }

    /** House lots: LOT square cells, the house HOUSE square inside; avenues AVENUE wide each side of the axes. */
    static final int LOT = 10, HOUSE = 7, AVENUE = 4, CLEAR = 16;
    /** The palace's bulbs: {x, z, radius, drum height} relative to the compound's centre, in palace-radius fractions. */
    static final double[][] BULBS = {{0, 0, 0.25, 0.25}, {0.45, 0.45, 0.15, 0.15}, {-0.45, 0.45, 0.15, 0.15},
            {0.45, -0.45, 0.15, 0.15}, {-0.45, -0.45, 0.15, 0.15}, {0, 0.55, 0.12, 0.12}, {0, -0.55, 0.12, 0.12}};
    /** The garden's bronze trees, in palace-radius fractions. */
    static final double[][] TREES = {{0.3, 0}, {-0.3, 0}, {0.62, 0.15}, {0.62, -0.15}, {-0.62, 0.15}, {-0.62, -0.15},
            {0.2, 0.7}, {-0.2, 0.7}, {0.2, -0.7}, {-0.2, -0.7}};

    public AzimirFeature() {
        super(Config.CODEC);
    }

    /** The palace compound's centre: west of the market across the main avenue. */
    static int[] palace(Layout l) {
        return new int[] {-(l.dome() + l.palace() + 14), 0};
    }

    static boolean lot(Layout l, int i, int j) {
        int x0 = i * LOT + 1, z0 = j * LOT + 1, x1 = x0 + HOUSE - 1, z1 = z0 + HOUSE - 1;
        if (Math.hypot(Math.max(Math.abs(x0), Math.abs(x1)), Math.max(Math.abs(z0), Math.abs(z1))) > l.radius() - 2) {
            return false;
        }
        if ((x0 - 1 <= AVENUE && x1 + 1 >= -AVENUE) || (z0 - 1 <= AVENUE && z1 + 1 >= -AVENUE)) {
            return false;
        }
        double cx = (x0 + x1) / 2.0, cz = (z0 + z1) / 2.0;
        int[] p = palace(l);
        if (Math.hypot(cx, cz) < l.dome() + 10 || Math.hypot(cx - p[0], cz - p[1]) < l.palace() + 9) {
            return false;
        }
        return hash(i, j, 3) > 0.1;
    }

    static Kind kind(Layout l, int x, int z) {
        if (Math.hypot(x, z) > l.radius() + 0.5) {
            return Kind.OUTSIDE;
        }
        if (Math.hypot(x, z) <= l.dome() + 0.5) {
            return Kind.MARKET;
        }
        int[] p = palace(l);
        if (Math.hypot(x - p[0], z - p[1]) <= l.palace() + 0.5) {
            return Kind.PALACE;
        }
        int lx = Math.floorMod(x, LOT), lz = Math.floorMod(z, LOT);
        if (lx >= 1 && lx <= HOUSE && lz >= 1 && lz <= HOUSE && lot(l, Math.floorDiv(x, LOT), Math.floorDiv(z, LOT))) {
            return Kind.HOUSE;
        }
        return Math.abs(x) <= AVENUE || Math.abs(z) <= AVENUE ? Kind.AVENUE : Kind.STREET;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Layout l = ctx.config().layout();
        Palette c = ctx.config().palette();
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        double near = Math.hypot(Math.max(0, Math.abs(x0 + 8 - l.x()) - 8), Math.max(0, Math.abs(z0 + 8 - l.z()) - 8));
        if (near > l.radius() + 1) {
            return false;
        }
        int base = l.baseY() != Integer.MIN_VALUE ? l.baseY() : Mth.floor(RosharMap.get().surfaceAt(l.x(), l.z()));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int rx = x - l.x(), rz = z - l.z();
                Kind k = kind(l, rx, rz);
                if (k == Kind.OUTSIDE) {
                    continue;
                }
                int ground = FeatureSurface.height(level, x, z);
                if (!level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty()) {
                    continue;
                }
                any = true;
                for (int y = Math.min(ground, base) - 1; y < base; y++) {
                    level.setBlock(m.set(x, y, z), c.stone(), 2);
                }
                for (int y = base; y < Math.max(ground, base) + CLEAR; y++) {
                    if (!level.getBlockState(m.set(x, y, z)).isAir()) {
                        level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                switch (k) {
                    case MARKET -> market(level, m, x, z, rx, rz, base, l, c);
                    case PALACE -> {
                        int[] p = palace(l);
                        palaceColumn(level, m, x, z, rx - p[0], rz - p[1], base, l, c);
                    }
                    case HOUSE -> {
                        int i = Math.floorDiv(rx, LOT), j = Math.floorDiv(rz, LOT);
                        house(level, m, x, z, Math.floorMod(rx, LOT) - 1, Math.floorMod(rz, LOT) - 1, base, i, j, c);
                    }
                    case AVENUE -> level.setBlock(m.set(x, base - 1, z), c.street(), 2);
                    default -> {
                    }
                }
            }
        }
        return any;
    }

    /** The Grand Market: a bronze dome with four arched entrances and an oculus, the Oathgate's inlaid ring as its floor,
     *  stalls under coloured canopies, the control building in the middle as a monument. */
    private static void market(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz, int base,
                               Layout l, Palette c) {
        int R = l.dome();
        double r = Math.hypot(dx, dz);
        boolean ring = Math.abs(r - R * 0.6) < 0.7 || r > R - 1.5;
        level.setBlock(m.set(x, base - 1, z), ring ? c.inlay() : c.street(), 2);
        int shell = base + (int) Math.round(Math.sqrt(Math.max(0, R * R - r * r)) * 0.85);
        boolean arch = (Math.abs(dz) <= 2 || Math.abs(dx) <= 2) && r > R - 4;
        int from = r > R - 2.5 ? base : shell - 1;
        if (r > 2.5) {                                                           // the oculus at the crown stays open
            for (int y = from; y <= shell; y++) {
                if (!(arch && y < base + 6)) {
                    level.setBlock(m.set(x, y, z), (y - base) % 7 == 3 && r > R - 2.5 ? c.bronzeCut() : c.bronze(), 2);
                }
            }
        }
        if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) {                            // the control building, a monument
            boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
            for (int y = base; y < base + 5; y++) {
                if (wall && !(dx == 3 && dz == 0 && y < base + 2)) {
                    level.setBlock(m.set(x, y, z), c.stone(), 2);
                }
            }
            level.setBlock(m.set(x, base + 5, z), c.bronzeCut(), 2);
            if (dx == 0 && dz == 0) {
                level.setBlock(m.set(x, base + 6, z), c.spire(), 2);
            }
            return;
        }
        // stalls on a grid between the ring paths: four posts and a canopy of one colour
        int sx = Math.floorMod(dx, 7), sz = Math.floorMod(dz, 7);
        boolean inStall = sx >= 1 && sx <= 4 && sz >= 1 && sz <= 4 && r > 6 && r < R - 5 && Math.abs(r - R * 0.6) > 2;
        if (!inStall || hash(Math.floorDiv(dx, 7), Math.floorDiv(dz, 7), 7) < 0.15) {
            return;
        }
        boolean post = (sx == 1 || sx == 4) && (sz == 1 || sz == 4);
        if (post) {
            for (int y = base; y < base + 3; y++) {
                level.setBlock(m.set(x, y, z), c.post(), 2);
            }
        }
        int colour = (int) (hash(Math.floorDiv(dx, 7), Math.floorDiv(dz, 7), 8) * c.canopies().size());
        if (!c.canopies().isEmpty()) {
            level.setBlock(m.set(x, base + 3, z), c.canopies().get(Math.min(colour, c.canopies().size() - 1)), 2);
        }
    }

    /** The Bronze Palace: a round wall, bulbous bronze buildings with spires, a garden of bronze trees. */
    private static void palaceColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz,
                                     int base, Layout l, Palette c) {
        int P = l.palace();
        double r = Math.hypot(dx, dz);
        level.setBlock(m.set(x, base - 1, z), c.street(), 2);
        if (r > P - 2) {                                                         // the wall, a gate east to the market
            if (!(dx > 0 && Math.abs(dz) <= 2)) {
                for (int y = base; y < base + 6; y++) {
                    level.setBlock(m.set(x, y, z), c.bronzeCut(), 2);
                }
                if (r > P - 1 && ((x + z) & 1) == 0) {
                    level.setBlock(m.set(x, base + 6, z), c.bronzeCut(), 2);
                }
            }
            return;
        }
        for (double[] b : BULBS) {
            double bx = b[0] * P, bz = b[1] * P, br = b[2] * P, drum = b[3] * P;
            double d = Math.hypot(dx - bx, dz - bz);
            if (d > br + 0.5) {
                continue;
            }
            int belly = base + (int) Math.round(drum + br * 0.6);                // the bulb's widest point
            double h = Math.sqrt(Math.max(0, br * br - d * d));
            int bottom = d <= br * 0.75 ? base : belly - (int) Math.round(h * 0.6);
            int top = belly + (int) Math.round(h * 1.3);                         // an onion: taller above than below
            for (int y = bottom; y <= top; y++) {
                level.setBlock(m.set(x, y, z), d <= br * 0.75 && y < belly - h * 0.6 && (y - base) % 4 == 2
                        && d > br * 0.75 - 1 ? c.window() : c.bronze(), 2);
            }
            if (d < 0.5) {
                for (int y = top + 1; y <= top + 1 + (int) (br / 3); y++) {
                    level.setBlock(m.set(x, y, z), c.bronzeCut(), 2);
                }
                level.setBlock(m.set(x, top + 2 + (int) (br / 3), z), c.spire(), 2);
            }
            return;
        }
        for (double[] t : TREES) {
            double d = Math.hypot(dx - t[0] * P, dz - t[1] * P);
            if (d < 0.5) {
                for (int y = base; y < base + 5; y++) {
                    level.setBlock(m.set(x, y, z), c.bronzeCut(), 2);
                }
            }
            if (d < 2.8) {
                int crown = base + 6, half = (int) Math.round(Math.sqrt(Math.max(0, 2.8 * 2.8 - d * d)) * 0.8);
                for (int y = crown - half; y <= crown + half; y++) {
                    if (!(d < 0.5 && y < base + 5)) {
                        level.setBlock(m.set(x, y, z), c.foliage(), 2);
                    }
                }
                return;
            }
        }
    }

    /** An Azish house: flat-roofed pale plaster, a patterned band of glazed tile under the parapet, windows on every
     *  side, a door toward the nearer avenue; some two storeys. */
    private static void house(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int hx, int hz, int base,
                              int i, int j, Palette c) {
        int last = HOUSE - 1, height = hash(i, j, 5) < 0.35 ? 8 : 5, mid = HOUSE / 2;
        boolean west = hx == 0, east = hx == last, north = hz == 0, south = hz == last;
        boolean wall = west || east || north || south, corner = (west || east) && (north || south);
        BlockState tile = c.tiles().isEmpty() ? c.stone() : c.tiles().get((int) (hash(i, j, 6) * c.tiles().size()) % c.tiles().size());
        boolean doorWest = i < 0;                                                // doors face the city's middle
        level.setBlock(m.set(x, base - 1, z), c.stone(), 2);
        if (wall) {
            for (int y = base; y < base + height; y++) {
                m.set(x, y, z);
                boolean door = (doorWest ? east : west) && hz == mid && y < base + 2;
                if (door) {
                    BlockState d = c.door();
                    if (d.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                        d = d.setValue(BlockStateProperties.HORIZONTAL_FACING, doorWest ? Direction.WEST : Direction.EAST);
                    }
                    if (d.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                        d = d.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, y == base ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                    }
                    level.setBlock(m, d, 2);
                } else if (y == base + height - 2) {
                    level.setBlock(m, tile, 2);                                  // the patterned band
                } else if (!corner && (y - base) % 3 == 1 && ((west || east) ? hz % 2 == 1 : hx % 2 == 1) && y < base + height - 2) {
                    BlockState w = c.window();
                    if (w.hasProperty(BlockStateProperties.NORTH)) {
                        w = (west || east) ? w.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true)
                                : w.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
                    }
                    level.setBlock(m, w, 2);
                } else {
                    level.setBlock(m, c.stone(), 2);
                }
            }
            if (((x + z) & 1) == 0) {
                level.setBlock(m.set(x, base + height, z), c.stone(), 2);        // the parapet
            }
        } else {
            level.setBlock(m.set(x, base + height - 1, z), c.stone(), 2);        // the flat roof
        }
    }

    private static double hash(int a, int b, int salt) {
        long h = a * 3129871L ^ b * 116129781L ^ salt * 0x9E3779B97F4A7C15L;
        h = h * h * 42317861L + h * 11L;
        return ((h >>> 16) & 0xffff) / 65536.0;
    }
}
