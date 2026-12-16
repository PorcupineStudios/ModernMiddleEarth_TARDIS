package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Kharbranth, the City of Bells ({@code stormlight_archive:kharbranth}; docs/plans/roshar-regions/kharbranth.md). Canon
 * (TWoK 3, 5, 7, 33; Oathbringer 58; paraphrased): a city-state on a natural harbour, built up the sides of a wide,
 * wedge-shaped crack in a steep slope that opens onto the sea; its houses blocky, of daub, mostly painted red and orange,
 * now and then blue or yellow; bells everywhere, great and small; a mountain behind it takes the highstorms, so the city
 * hardly feels them, and the city faces a little south; free docks open to every ship; the Conclave, the king's palace,
 * stands at the top of the city, set into the rock; beneath it the Palanaeum, the great library, cut into the rock as an
 * upside-down pyramid with balcony walkways sloping down round its four walls, and lifts; hospitals paid for by its
 * fees; palace gardens of shalebark (chapter unverified).
 *
 * <p>Ours (guesses past those): the mountain is a massif of rock built up from the flat land, its cliffs falling sheer into
 * the crack; the crack's floor rises inland in terraces curved back like seats round a stage, a stair street climbing
 * its middle; on the terraces, packed daub houses of one to three storeys, many with a bell hung under a beam over the
 * door, and a few open belfries; quays and piers at the mouth; the Conclave's columned front in the cliff at the crack's
 * narrow end, a great hall behind it cut into the mountain, its gardens on the terrace in front; under the hall, the
 * Palanaeum as a square pit narrowing downward, its walkway sloping down round the walls and stepping one band in each
 * turn, shelves along the back, a lift's chain down the middle; the great hall is the Veil, with two rows of balconies
 * cut into its side walls; a hospital on the
 * lowest terrace. The city faces whichever
 * way its harbour lies (from the map), snapped to the nearest compass direction. City-scale: each column follows from
 * its place in the plan, so each chunk builds its own part.
 */
public class KharbranthFeature extends Feature<KharbranthFeature.Config> {
    public record Layout(int x, int z, int baseY, int width, int length, int tierRun, int step, int peak) {
        public static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Layout::x),
                Codec.INT.fieldOf("z").forGetter(Layout::z),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Layout::baseY),
                Codec.intRange(20, 120).fieldOf("crack_width").forGetter(Layout::width),
                Codec.intRange(50, 240).fieldOf("crack_length").forGetter(Layout::length),
                Codec.intRange(6, 40).fieldOf("tier_run").forGetter(Layout::tierRun),
                Codec.intRange(2, 8).fieldOf("step").forGetter(Layout::step),
                Codec.intRange(16, 140).fieldOf("peak").forGetter(Layout::peak)).apply(i, Layout::new));
    }

    public record Palette(BlockState rock, BlockState band, BlockState snow, BlockState trim, BlockState floor,
                          BlockState street, BlockState window, BlockState door, BlockState shelf, BlockState lamp,
                          BlockState rail, BlockState deck, BlockState pier, BlockState hospital, List<BlockState> daub,
                          List<BlockState> garden) {
        public static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("rock").forGetter(Palette::rock),
                BlockState.CODEC.fieldOf("band").forGetter(Palette::band),
                BlockState.CODEC.fieldOf("snow").forGetter(Palette::snow),
                BlockState.CODEC.fieldOf("trim").forGetter(Palette::trim),
                BlockState.CODEC.fieldOf("floor").forGetter(Palette::floor),
                BlockState.CODEC.fieldOf("street").forGetter(Palette::street),
                BlockState.CODEC.fieldOf("window").forGetter(Palette::window),
                BlockState.CODEC.fieldOf("door").forGetter(Palette::door),
                BlockState.CODEC.fieldOf("shelf").forGetter(Palette::shelf),
                BlockState.CODEC.fieldOf("lamp").forGetter(Palette::lamp),
                BlockState.CODEC.fieldOf("rail").forGetter(Palette::rail),
                BlockState.CODEC.fieldOf("deck").forGetter(Palette::deck),
                BlockState.CODEC.fieldOf("pier").forGetter(Palette::pier),
                BlockState.CODEC.fieldOf("hospital").forGetter(Palette::hospital),
                BlockState.CODEC.listOf().fieldOf("daub").forGetter(Palette::daub),
                BlockState.CODEC.listOf().fieldOf("garden").forGetter(Palette::garden)).apply(i, Palette::new));
    }

    public record Config(Layout layout, Palette palette) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Layout.CODEC.fieldOf("layout").forGetter(Config::layout),
                Palette.CODEC.fieldOf("palette").forGetter(Config::palette)).apply(i, Config::new));
    }

    /** The city's frame: the mouth of the crack on the shore (world x, z) and the way inland, a compass direction. */
    record Frame(int mx, int mz, int ix, int iz) {
        int u(int x, int z) {
            return (x - mx) * ix + (z - mz) * iz;
        }

        int v(int x, int z) {
            return -(x - mx) * iz + (z - mz) * ix;
        }

        Direction inland() {
            return Direction.fromDelta(ix, 0, iz);
        }
    }

    public enum Kind { OUTSIDE, PIER, MOUNTAIN, CITY, CONCLAVE }

    /** House lots LU deep (inland) by LV wide, the house HOUSE square inside; the stair street's half width; the
     *  Conclave hall HALL_LEN deep, HALL_HALF half wide, HALL_H high, its front FRONT short of the crack's end; the
     *  Palanaeum's levels (LEVEL_H high, each ring LEDGE narrower than the one above, the top PIT in half size);
     *  piers every PIER_GAP, PIER_LEN out; the gardens GARDEN deep in front of the Conclave. */
    static final int LU = 8, LV = 7, HOUSE = 5, STAIR = 2, HALL_LEN = 40, HALL_HALF = 17, HALL_H = 18, ALCOVE = 3, FRONT = 18,
            LEVELS = 6, LEVEL_H = 5, PIT = 15, PIER_GAP = 18, PIER_LEN = 16, GARDEN = 16, CLEAR = 14, QUAY = 6,
            SHORE_REACH = 80;
    static final double LEDGE = 2.5;

    private static final Map<Layout, Frame> FRAMES = new ConcurrentHashMap<>();

    public KharbranthFeature() {
        super(Config.CODEC);
    }

    /** The mouth and the way in: in a test (base given) the mouth is the given point and the city runs north; otherwise
     *  the shore south of the given point (canon, Oathbringer 58: the city faces a little south, which spared it the
     *  Everstorm), or failing that the nearest shore along the other compass directions, the city running away from
     *  the sea. */
    static Frame frame(Layout l) {
        return FRAMES.computeIfAbsent(l, k -> {
            if (k.baseY() != Integer.MIN_VALUE) {
                return new Frame(k.x(), k.z(), 0, -1);
            }
            RosharMap map = RosharMap.get();
            int best = Integer.MAX_VALUE;
            Frame f = new Frame(k.x(), k.z(), 0, -1);
            for (int[] d : new int[][] {{0, 1}, {1, 0}, {-1, 0}, {0, -1}}) {      // south first: canon has it face south
                for (int r = 0; r < 700; r += 2) {
                    if (map.surfaceAt(k.x() + d[0] * r, k.z() + d[1] * r) < 63) {
                        if (d[1] == 1) {
                            return new Frame(k.x(), k.z() + r, 0, -1);
                        }
                        if (r < best) {
                            best = r;
                            f = new Frame(k.x() + d[0] * r, k.z() + d[1] * r, -d[0], -d[1]);
                        }
                        break;
                    }
                }
            }
            return f;
        });
    }

    /** The crack's half width at u blocks in: widest at the mouth, closing to nothing at its end. */
    static double halfWidth(Layout l, double u) {
        return u < 0 ? l.width() : l.width() * Math.max(0, 1 - u / l.length());
    }

    /** How far up the city a point is: inland, the tiers curving back toward the sea at their ends. */
    static double up(Layout l, double u, double v) {
        return u + v * v / (3.0 * l.width());
    }

    static int front(Layout l) {
        return l.length() - FRONT;
    }

    static int level(Layout l, int u, int v) {
        int last = Math.max(1, (front(l) - GARDEN) / l.tierRun());
        return Math.max(0, Math.min(last, (int) Math.floor(up(l, u, v) / l.tierRun())));
    }

    static boolean stair(int v) {
        return Math.abs(v) <= STAIR;
    }

    /** The walking surface above the base: tier levels, the stair street climbing to the next tier in steps. */
    static int top(Layout l, int u, int v) {
        int lvl = level(l, u, v), h = lvl * l.step();
        if (stair(v) && level(l, u + l.step(), v) > lvl) {
            for (int k = 1; k <= l.step(); k++) {
                if (level(l, u + k, v) > lvl) {
                    h += l.step() - k + 1;
                    break;
                }
            }
        }
        return h;
    }

    /** The mountain's height above the base at (u, v) outside the crack, or 0 off the massif: cliffs rising sheer from
     *  the crack's sides and higher inland, the whole massif an oval that tapers at its rim. */
    static int mountain(Layout l, int u, int v) {
        double w = l.width(), len = l.length();
        double cu = (u - len * 0.6) / (len * 0.75 + 20), cv = v / (w + 30);
        double e = 1 - Math.hypot(cu, cv);
        if (e <= 0) {
            return 0;
        }
        double dc;
        if (u < 0) {
            dc = Math.abs(v) - w;
        } else if (u <= len) {
            dc = (Math.abs(v) - halfWidth(l, u)) * 0.9;
        } else {
            dc = Math.hypot(u - len, v);
        }
        if (dc <= 0) {
            return 0;
        }
        double h = 6 + Math.min(dc, 30) * 1.6 + Math.max(0, u) * 0.22
                + 4 * Math.sin(u * 0.13 + v * 0.07) + 3 * Math.sin(v * 0.21 - u * 0.05)
                + 6 * Math.sin(u * 0.041 - v * 0.057) * Math.sin(v * 0.033 + u * 0.019) + 2.5 * (hash(u >> 2, v >> 2, 41) - 0.5);
        double rim = e * (3.2 + 1.6 * Math.sin(Math.atan2(cv, cu) * 7 + 1.3) + 0.8 * Math.sin(Math.atan2(cv, cu) * 17));
        h = Math.min(h, l.peak() - 6 + 6 * Math.sin(u * 0.07) * Math.sin(v * 0.09)) * Math.min(1, rim);
        return Math.max(0, (int) Math.round(h));
    }

    /** The hospital (canon: Kharbranth's hospitals, paid for by the Palanaeum's fees, TWoK 7): one long building on the
     *  lowest terrace, beside the stair street. Its size and place are ours. */
    static final int HOSP_U = 3, HOSP_V = 6, HOSP_DEEP = 11, HOSP_WIDE = 17, HOSP_H = 8;

    static boolean hospital(int u, int v) {
        return u >= HOSP_U && u < HOSP_U + HOSP_DEEP && v >= HOSP_V && v < HOSP_V + HOSP_WIDE;
    }

    static boolean conclave(Layout l, int u, int v) {
        int f = front(l);
        return u >= f && u <= f + HALL_LEN && (Math.abs(v) <= HALL_HALF || Math.abs(v) <= HALL_HALF + ALCOVE && u > f && u < f + HALL_LEN);
    }

    static Kind kind(Layout l, int u, int v) {
        if (conclave(l, u, v)) {
            return Kind.CONCLAVE;
        }
        if (u >= -SHORE_REACH && u < 0 && Math.abs(v) <= l.width()) {
            return Kind.PIER;                                                    // or the quay, on land
        }
        if (u >= 0 && Math.abs(v) <= halfWidth(l, u)) {
            return Kind.CITY;
        }
        return mountain(l, u, v) > 0 ? Kind.MOUNTAIN : Kind.OUTSIDE;
    }

    /** The floor of the Conclave and of the terrace in front of it. */
    static int hallFloor(Layout l) {
        return top(l, front(l) - 1, 0);
    }

    /** House lot (i, j): wholly inside the crack, on one tier, off the stair street and the gardens. */
    static boolean lot(Layout l, int i, int j) {
        int u0 = i * LU + 1, v0 = j * LV + 1, u1 = u0 + HOUSE - 1, v1 = v0 + HOUSE - 1;
        if (u0 < 2 || u1 >= front(l) - GARDEN) {
            return false;
        }
        for (int[] p : new int[][] {{u0, v0}, {u1, v0}, {u0, v1}, {u1, v1}}) {
            if (Math.abs(p[1]) > halfWidth(l, p[0]) - 2) {
                return false;
            }
        }
        int t = top(l, u0, v0);
        if (top(l, u1, v0) != t || top(l, u0, v1) != t || top(l, u1, v1) != t || top(l, u0 - 1, v0) != t || top(l, u1 + 1, v1) != t) {
            return false;
        }
        if (Math.min(Math.abs(v0), Math.abs(v1)) <= STAIR + 1 || v0 <= 0 && v1 >= 0) {
            return false;
        }
        if (u1 >= HOSP_U - 1 && u0 <= HOSP_U + HOSP_DEEP && v1 >= HOSP_V - 1 && v0 <= HOSP_V + HOSP_WIDE) {
            return false;
        }
        return hash(i, j, 4) > 0.1;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Layout l = ctx.config().layout();
        Palette c = ctx.config().palette();
        Frame f = frame(l);
        int x0 = (ctx.origin().getX() >> 4) << 4, z0 = (ctx.origin().getZ() >> 4) << 4;
        int reach = (int) (l.length() * 1.6 + l.width() + 60);
        if (Math.abs(x0 + 8 - f.mx()) > reach + 8 || Math.abs(z0 + 8 - f.mz()) > reach + 8) {
            return false;
        }
        boolean test = l.baseY() != Integer.MIN_VALUE;
        int sea = test ? l.baseY() - 1 : level.getSeaLevel();
        int base = sea + 2;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int u = f.u(x, z), v = f.v(x, z);
                Kind k = kind(l, u, v);
                if (k == Kind.OUTSIDE) {
                    continue;
                }
                int ground = FeatureSurface.height(level, x, z);
                boolean water = !level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty();
                int floor = ground;                                              // the sea bed under water
                while (floor > level.getMinBuildHeight() + 1 && !level.getBlockState(m.set(x, floor - 1, z)).getFluidState().isEmpty()) {
                    floor--;
                }
                switch (k) {
                    case PIER -> {
                        if (water) {
                            if (nearLand(level, m, f, x, z)) {
                                any |= pier(level, m, c, x, z, u, v, ground);
                            }
                        } else if (u < -QUAY && !stair(v)) {
                            continue;                                            // the shore left as it is, but for the road down
                        } else {
                            fill(level, m, x, z, floor, base, c.rock());
                            level.setBlock(m.set(x, base - 1, z), c.street(), 2);
                            clear(level, m, x, z, base, Math.max(ground, base) + CLEAR);
                            any = true;
                        }
                    }
                    case MOUNTAIN -> {
                        if (water && u < 0) {
                            continue;
                        }
                        int h = base + mountain(l, u, v);
                        for (int y = floor - 1; y < h; y++) {
                            level.setBlock(m.set(x, y, z), rockAt(c, x, y, z, base, h), 2);
                        }
                        any = true;
                    }
                    case CITY -> {
                        if (hospital(u, v)) {
                            hospitalColumn(level, m, c, f, x, z, u - HOSP_U, v - HOSP_V, floor, base + top(l, HOSP_U, HOSP_V));
                            any = true;
                            continue;
                        }
                        int t = base + top(l, u, v);
                        fill(level, m, x, z, floor, t, c.rock());
                        clear(level, m, x, z, t, Math.max(ground, t) + CLEAR + 40);
                        boolean edge = top(l, u + 1, v) < top(l, u, v) || top(l, u - 1, v) < top(l, u, v)
                                || top(l, u, v + 1) < top(l, u, v) || top(l, u, v - 1) < top(l, u, v);
                        level.setBlock(m.set(x, t - 1, z), edge ? c.trim() : c.street(), 2);
                        any = true;
                        if (stair(v)) {
                            if (top(l, u + 1, v) > top(l, u, v)) {
                                level.setBlock(m.set(x, t, z), stairs(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), f.inland()), 2);
                            }
                            continue;
                        }
                        if (u >= front(l) - GARDEN) {
                            garden(level, m, c, x, z, v, t);
                            continue;
                        }
                        int i = Math.floorDiv(u, LU), j = Math.floorDiv(v, LV);
                        int hu = Math.floorMod(u, LU) - 1, hv = Math.floorMod(v, LV) - 1;
                        if (hu >= 0 && hu < HOUSE && hv >= 0 && hv < HOUSE && lot(l, i, j)) {
                            house(level, m, c, f, x, z, hu, hv, t, i, j);
                        } else if (Math.floorMod(u + 1, LU) == 1 && hv == HOUSE / 2 && lot(l, Math.floorDiv(u + 1, LU), j)
                                && doorBell(Math.floorDiv(u + 1, LU), j)) {   // a beam out over the next house's door, a bell under it
                            level.setBlock(m.set(x, t + 3, z), c.trim(), 2);
                            level.setBlock(m.set(x, t + 2, z), Blocks.BELL.defaultBlockState()
                                    .setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING).setValue(BellBlock.FACING, f.inland().getClockWise()), 2);
                        }
                    }
                    case CONCLAVE -> {
                        conclaveColumn(level, m, c, f, l, x, z, u, v, floor, base);
                        any = true;
                    }
                    default -> {
                    }
                }
            }
        }
        return any;
    }

    private static BlockState rockAt(Palette c, int x, int y, int z, int base, int h) {
        if (y == h - 1 && h - base > 40) {
            return c.snow();
        }
        int band = Math.floorMod(y - base + (int) Math.round(2 * Math.sin(x * 0.05 + z * 0.03)), 9);
        return band == 0 ? c.band() : c.rock();
    }

    private static void fill(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int from, int to, BlockState s) {
        for (int y = Math.min(from, to - 1) - 1; y < to; y++) {
            level.setBlock(m.set(x, y, z), s, 2);
        }
    }

    private static void clear(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int from, int to) {
        for (int y = from; y < to; y++) {
            if (!level.getBlockState(m.set(x, y, z)).isAir()) {
                level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    /** The palace gardens: shalebark of many kinds on the terrace before the Conclave, a path down its middle. */
    private static void garden(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, int x, int z, int v, int t) {
        if (Math.abs(v) <= STAIR + 1 || c.garden().isEmpty()) {
            return;
        }
        double h = hash(x, z, 21);
        if (h < 0.55) {
            level.setBlock(m.set(x, t, z), c.garden().get((int) (hash(x, z, 22) * c.garden().size())), 2);
        }
    }

    /** A Kharbranthian house: blocky daub walls in one colour (red and orange most, blue or yellow now and then), one to
     *  three storeys under a flat roof with a low rim, a door facing down the crack, small windows; many hang a bell
     *  under a beam over the door, and a few are belfries, a storey of open arches with a bell in it. */
    private static void house(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Frame f, int x, int z, int hu,
                              int hv, int floor, int i, int j) {
        int last = HOUSE - 1, mid = HOUSE / 2;
        double hs = hash(i, j, 5);
        int storeys = hs < 0.25 ? 1 : hs < 0.8 ? 2 : 3;
        boolean belfry = belfry(i, j);
        BlockState daub = c.daub().get((int) (hash(i, j, 6) * c.daub().size()));
        int wallTop = floor + storeys * 3;
        boolean front = hu == 0, back = hu == last, side = hv == 0 || hv == last;
        boolean wall = front || back || side, corner = (front || back) && side;
        level.setBlock(m.set(x, floor - 1, z), c.floor(), 2);
        if (wall) {
            for (int y = floor; y < wallTop; y++) {
                m.set(x, y, z);
                if (front && hv == mid && y < floor + 2) {
                    BlockState d = c.door();
                    if (d.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                        d = d.setValue(BlockStateProperties.HORIZONTAL_FACING, f.inland());
                    }
                    if (d.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                        d = d.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, y == floor ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                    }
                    level.setBlock(m, d, 2);
                } else if (!corner && (y - floor) % 3 == 1 && (side ? hu == mid : hv != mid) && !(front && y < floor + 3)) {
                    BlockState w = c.window();
                    if (w.hasProperty(BlockStateProperties.NORTH)) {
                        boolean alongX = side == (f.ix() != 0);
                        w = alongX ? w.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true)
                                : w.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
                    }
                    level.setBlock(m, w, 2);
                } else {
                    level.setBlock(m, daub, 2);
                }
            }
        }
        level.setBlock(m.set(x, wallTop, z), daub, 2);                          // the flat roof
        if (wall && !belfry) {
            level.setBlock(m.set(x, wallTop + 1, z), daub, 2);                   // its low rim
        }
        if (belfry) {
            int b = wallTop + 1;
            boolean post = corner;
            for (int y = b; y < b + 4; y++) {
                if (post) {
                    level.setBlock(m.set(x, y, z), c.trim(), 2);
                }
            }
            if (wall && !corner) {
                level.setBlock(m.set(x, b + 3, z), c.trim(), 2);                  // the arch heads
            }
            level.setBlock(m.set(x, b + 4, z), daub, 2);
            if (hu == mid && hv == mid) {
                level.setBlock(m.set(x, b + 2, z), Blocks.BELL.defaultBlockState()
                        .setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING).setValue(BellBlock.FACING, f.inland()), 2);
                level.setBlock(m.set(x, b + 3, z), c.trim(), 2);
            }
        }
    }

    /** The hospital: two storeys of pale walls with tall windows, a wide door onto the stair street, a flat roof. */
    private static void hospitalColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Frame f, int x, int z,
                                       int hu, int hv, int seabed, int floor) {
        fill(level, m, x, z, seabed, floor, c.rock());
        clear(level, m, x, z, floor, floor + HOSP_H + CLEAR);
        level.setBlock(m.set(x, floor - 1, z), c.floor(), 2);
        boolean front = hu == 0, back = hu == HOSP_DEEP - 1, side = hv == 0 || hv == HOSP_WIDE - 1;
        boolean door = hv == 0 && Math.abs(hu - HOSP_DEEP / 2) <= 1;           // the door faces the stair street
        if (front || back || side) {
            for (int y = floor; y < floor + HOSP_H; y++) {
                boolean corner = (front || back) && side;
                boolean window = !corner && (y - floor) % 4 >= 1 && (y - floor) % 4 <= 2 && ((front || back) ? hv % 3 == 1 : hu % 3 == 1);
                BlockState st = door && y < floor + 3 ? Blocks.AIR.defaultBlockState() : window ? c.window() : corner ? c.trim() : c.hospital();
                if (window && st.hasProperty(BlockStateProperties.NORTH)) {
                    boolean alongV = front || back;
                    boolean alongX = alongV == (f.ix() == 0);
                    st = alongX ? st.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true)
                            : st.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
                }
                level.setBlock(m.set(x, y, z), st, 2);
            }
        } else {
            level.setBlock(m.set(x, floor + 3, z), c.floor(), 2);               // the upper floor
            if (hu % 4 == 2 && hv % 4 == 2) {
                level.setBlock(m.set(x, floor + 2, z), c.lamp(), 2);
                level.setBlock(m.set(x, floor + HOSP_H - 2, z), c.lamp(), 2);
            }
        }
        level.setBlock(m.set(x, floor + HOSP_H, z), c.trim(), 2);
    }

    /** The Veil (canon, TWoK 7: a tall hall before the Palanaeum, dozens of balconies rented by scholars in its walls):
     *  two rows of balconies along both side walls, four wide with a pillar between. */
    static final int[] BALCONIES = {5, 11};

    static boolean balcony(int du) {
        int k = Math.floorMod(du - 1, 6);
        return du > 1 && du < HALL_LEN - 1 && k >= 1 && k <= 4;
    }

    static boolean belfry(int i, int j) {
        return hash(i, j, 7) < 0.08;
    }

    /** Whether the house of lot (i, j) hangs a bell over its door (built from the street column in front of it). */
    static boolean doorBell(int i, int j) {
        return !belfry(i, j) && hash(i, j, 8) < 0.4;
    }

    /** The Conclave: a columned front in the cliff and a great hall cut into the mountain behind it, lamps hanging from
     *  its ceiling; under the hall the Palanaeum, ledges stepping down and in like an upside-down pyramid, shelves
     *  along the back of each ledge and a rail at its lip. */
    private static void conclaveColumn(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Frame f, Layout l, int x,
                                       int z, int u, int v, int seabed, int base) {
        int du = u - front(l), tc = base + hallFloor(l);
        boolean frontWall = du == 0, backWall = du == HALL_LEN, sideWall = Math.abs(v) == HALL_HALF;
        int mtn = mountain(l, u, v);
        int rockTop = mtn > 0 ? base + mtn : tc + HALL_H + 1;
        int roof = Math.max(rockTop, tc + HALL_H + 1);
        for (int y = Math.min(seabed, tc - 1) - 1; y < roof; y++) {              // solid first, then carve
            level.setBlock(m.set(x, y, z), mtn > 0 ? rockAt(c, x, y, z, base, roof) : c.trim(), 2);
        }
        if (Math.abs(v) > HALL_HALF) {                                           // the Veil's balconies, cut into the walls
            for (int row : BALCONIES) {
                if (balcony(du)) {
                    for (int y = tc + row; y < tc + row + 3; y++) {
                        level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    level.setBlock(m.set(x, tc + row - 1, z), c.floor(), 2);
                    if (Math.abs(v) == HALL_HALF + ALCOVE && Math.floorMod(du - 1, 6) == 2) {
                        level.setBlock(m.set(x, tc + row + 1, z), c.lamp(), 2);
                    }
                }
            }
            return;
        }
        if (mtn <= 0 && !(frontWall || backWall || sideWall)) {
            clear(level, m, x, z, tc + HALL_H + 1, roof + CLEAR);
        }
        if (frontWall || backWall || sideWall) {
            for (int y = tc; y <= tc + HALL_H; y++) {
                BlockState s = c.trim();
                if (frontWall) {
                    boolean door = Math.abs(v) <= 2 && y < tc + 5;
                    boolean column = Math.floorMod(v, 3) == 0;
                    if (door) {
                        s = Blocks.AIR.defaultBlockState();
                    } else if (!column && y >= tc + 6 && y <= tc + 9) {
                        s = c.window();
                        if (s.hasProperty(BlockStateProperties.NORTH)) {
                            s = f.ix() != 0 ? s.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true)
                                    : s.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
                        }
                    } else if (!column && y < tc + 6) {
                        s = c.floor();
                    }
                } else if (sideWall && balcony(du)) {
                    for (int row : BALCONIES) {
                        if (y == tc + row) {
                            s = c.rail();                                        // the balcony's parapet
                        } else if (y > tc + row && y < tc + row + 3) {
                            s = Blocks.AIR.defaultBlockState();
                        } else if (y == tc + row - 1) {
                            s = c.floor();
                        }
                    }
                }
                level.setBlock(m.set(x, y, z), s, 2);
            }
            if (frontWall) {                                                     // the pediment over the front
                level.setBlock(m.set(x, tc + HALL_H + 1, z), c.trim(), 2);
                if (Math.abs(v) <= HALL_HALF - 2) {
                    level.setBlock(m.set(x, tc + HALL_H + 2 + (HALL_HALF - Math.abs(v)) / 4, z), c.trim(), 2);
                }
            }
            if (!frontWall) {
                level.setBlock(m.set(x, tc - 1, z), c.trim(), 2);
            }
        } else {
            level.setBlock(m.set(x, tc - 1, z), ((du + v) & 3) == 0 ? c.trim() : c.floor(), 2);
            for (int y = tc; y < tc + HALL_H; y++) {
                level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
            level.setBlock(m.set(x, tc + HALL_H, z), c.trim(), 2);
            if (Math.floorMod(du, 6) == 3 && Math.floorMod(v, 6) == 3) {
                level.setBlock(m.set(x, tc + HALL_H - 1, z), c.lamp(), 2);
            }
        }
        // the Palanaeum
        int pu = du - HALL_LEN / 2;
        int s = Math.max(Math.abs(pu), Math.abs(v));
        int n = 0;
        while (n < LEVELS && PIT - n * LEDGE >= s) {
            n++;
        }
        if (n == 0 || frontWall || backWall || sideWall) {
            if (s == (int) PIT + 1 && !(frontWall || backWall || sideWall)) {
                level.setBlock(m.set(x, tc, z), c.rail(), 2);                    // the rail round the pit's mouth
            }
            return;
        }
        // a balcony walkway sloping down round the four walls, one band in per turn (the seam where p wraps joins a band
        // to the next one in), shelves along its back, a rail at its lip, a lift's chain down the middle
        double p = (Math.atan2(v, pu) + Math.PI) / (2 * Math.PI);
        int ledge = tc - 2 - (int) Math.round((n - 1 + p) * LEVEL_H);
        for (int y = ledge + 1; y < tc; y++) {
            level.setBlock(m.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
        }
        level.setBlock(m.set(x, ledge, z), c.floor(), 2);
        double outer = PIT - (n - 1) * LEDGE, inner = PIT - n * LEDGE;
        boolean seam = p < 0.04 || p > 0.96;
        if (s > outer - 1) {
            for (int y = ledge + 1; y <= Math.min(ledge + 3, tc - 2); y++) {
                level.setBlock(m.set(x, y, z), y == ledge + 3 && hash(x, z, 31) < 0.15 ? c.lamp() : c.shelf(), 2);
            }
        } else if (n < LEVELS && s <= inner + 1 && !seam) {
            level.setBlock(m.set(x, ledge + 1, z), c.rail(), 2);
        }
        if (pu == 0 && v == 0) {
            for (int y = ledge + 1; y < tc + HALL_H; y++) {
                level.setBlock(m.set(x, y, z), Blocks.CHAIN.defaultBlockState(), 2);
            }
        }
    }

    /** Whether open water at (x, z) has dry land within a pier's length inland of it (read from the world, never more
     *  than a chunk away), so piers run out from the real shore and stop. */
    static boolean nearLand(WorldGenLevel level, BlockPos.MutableBlockPos m, Frame f, int x, int z) {
        for (int k = 2; k <= PIER_LEN; k += 2) {
            int xx = x + k * f.ix(), zz = z + k * f.iz();
            int g = FeatureSurface.height(level, xx, zz);
            if (level.getBlockState(m.set(xx, g - 1, zz)).getFluidState().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Piers out from the quay at the mouth: decks on posts. */
    private static boolean pier(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, int x, int z, int u, int v,
                                int surface) {
        int pv = Math.floorMod(v, PIER_GAP);
        if (pv > 2) {
            return false;
        }
        boolean post = (pv == 0 || pv == 2) && Math.floorMod(u, 4) == 0;
        if (post) {
            for (int y = surface; y > surface - 16 && (y == surface || !level.getBlockState(m.set(x, y, z)).getFluidState().isEmpty()); y--) {
                level.setBlock(m.set(x, y, z), c.pier(), 2);
            }
        } else {
            level.setBlock(m.set(x, surface, z), c.deck(), 2);
        }
        return true;
    }

    private static BlockState stairs(BlockState s, Direction facing) {
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (s.hasProperty(BlockStateProperties.HALF)) {
            s = s.setValue(BlockStateProperties.HALF, Half.BOTTOM);
        }
        return s;
    }

    private static double hash(int a, int b, int salt) {
        long h = a * 3129871L ^ b * 116129781L ^ salt * 0x9E3779B97F4A7C15L;
        h = h * h * 42317861L + h * 11L;
        return ((h >>> 16) & 0xffff) / 65536.0;
    }
}
