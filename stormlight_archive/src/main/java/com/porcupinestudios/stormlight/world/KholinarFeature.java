package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Kholinar, the Alethi capital ({@code stormlight_archive:kholinar}; docs/plans/roshar-regions/alethkar.md). Canon
 * (TWoK 46 and 60, WoR Interlude 12, Oathbringer 1, 61, 62 and 78; paraphrased): a great city that trusts in enormous
 * walls instead of hiding from the storms; built among windblades, huge curving spines of rock banded red, white,
 * yellow and orange that rise and fall like leaping fish and cut through the city; ground that looks scooped out by a
 * finger, its cuts showing those bright strata; stone buildings with wedge roofs pointing toward the Origin, ornamental
 * shalebark carved round their bases (OB 78: the monastery buildings on the Oathgate platform; we give the whole city
 * that look); the palace in the north of the city, raised above it, whose eastern wing once burned; east of it the
 * Oathgate platform, the monastery dais, reached by the Sunwalk, a covered way from the palace (OB 78 and 83). The
 * real wall uses the windblades for much of its length with masonry between; ours is a masonry ring (a guess).
 *
 * <p>City-scale: every column is worked out from {@link #plan} (a pure function of the config), so each chunk builds
 * its own part. The land stays flat: the city is levelled to one height, and the scooped districts are dug a few blocks
 * into it. Layout, sizes and blocks are our guesses.
 */
public class KholinarFeature extends Feature<KholinarFeature.Config> {
    public record Layout(int x, int z, int radius, int wallThickness, int wallHeight, int gate, int fins, int finHeight,
                         int finLength, int bowls, int bowlDepth, int baseY) {
        public static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Layout::x),
                Codec.INT.fieldOf("z").forGetter(Layout::z),
                Codec.intRange(80, 400).fieldOf("radius").forGetter(Layout::radius),
                Codec.intRange(2, 12).fieldOf("wall_thickness").forGetter(Layout::wallThickness),
                Codec.intRange(4, 40).fieldOf("wall_height").forGetter(Layout::wallHeight),
                Codec.intRange(3, 16).fieldOf("gate").forGetter(Layout::gate),
                Codec.intRange(0, 30).fieldOf("fins").forGetter(Layout::fins),
                Codec.intRange(4, 60).fieldOf("fin_height").forGetter(Layout::finHeight),
                Codec.intRange(20, 400).fieldOf("fin_length").forGetter(Layout::finLength),
                Codec.intRange(0, 12).fieldOf("bowls").forGetter(Layout::bowls),
                Codec.intRange(1, 12).fieldOf("bowl_depth").forGetter(Layout::bowlDepth),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Layout::baseY)).apply(i, Layout::new));
    }

    public record Palette(BlockState wall, BlockState house, BlockState corner, BlockState roof, BlockState roofFill,
                          BlockState window, BlockState door, BlockState street, BlockState plinth, BlockState palace,
                          BlockState oathgate, BlockState inlay, List<BlockState> strata, List<BlockState> shalebark) {
        public static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("wall").forGetter(Palette::wall),
                BlockState.CODEC.fieldOf("house").forGetter(Palette::house),
                BlockState.CODEC.fieldOf("corner").forGetter(Palette::corner),
                BlockState.CODEC.fieldOf("roof").forGetter(Palette::roof),
                BlockState.CODEC.fieldOf("roof_fill").forGetter(Palette::roofFill),
                BlockState.CODEC.fieldOf("window").forGetter(Palette::window),
                BlockState.CODEC.fieldOf("door").forGetter(Palette::door),
                BlockState.CODEC.fieldOf("street").forGetter(Palette::street),
                BlockState.CODEC.fieldOf("plinth").forGetter(Palette::plinth),
                BlockState.CODEC.fieldOf("palace").forGetter(Palette::palace),
                BlockState.CODEC.fieldOf("oathgate").forGetter(Palette::oathgate),
                BlockState.CODEC.fieldOf("inlay").forGetter(Palette::inlay),
                BlockState.CODEC.listOf().fieldOf("strata").forGetter(Palette::strata),
                BlockState.CODEC.listOf().fieldOf("shalebark").forGetter(Palette::shalebark)).apply(i, Palette::new));
    }

    public record Config(Layout layout, Palette palette) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Layout.CODEC.fieldOf("layout").forGetter(Config::layout),
                Palette.CODEC.fieldOf("palette").forGetter(Config::palette)).apply(i, Config::new));
    }

    /** House lots: a grid LX by LZ, the house 5 by 5 inside with lanes round it; avenues to the gates AVENUE wide. */
    static final int LX = 8, LZ = 7, HOUSE = 5, AVENUE = 4;
    /** A windblade's half thickness at its foot and at its crest, and how far its crest may curl over sideways. */
    static final double FOOT = 3.2, CREST = 0.6, CURL = 4;
    /** How far from its spine a windblade can reach: the foot plus the curl. */
    static final int FIN_HALF = (int) Math.ceil(FOOT + CURL);
    /** The palace plinth (x deep, z wide, high), its wedge-roofed hall (deep, low wall) and the flat eastern wing. */
    static final int PW = 32, PD = 44, PH = 8, HALL = 12, HALL_LOW = 8, WING_LOW = 8;
    /** The Oathgate platform's radius and height, and its ramp's length. */
    static final int OR = 16, OH = PH, RAMP = 8;
    /** The Sunwalk from the palace's east side to the Oathgate: its length and half width. */
    static final int WALK = 8, WALK_HALF = 1;
    /** Chapels and housing on the Oathgate platform (the monastery dais): each chapel's north-west corner. */
    static final int[][] CHAPELS = {{-2, -13}, {-2, 9}, {6, -8}, {6, 4}};
    /** How far above the city's level the levelling clears what stood there. */
    static final int CLEAR = 14;

    public enum Kind { OUTSIDE, WALL, GATE, FIN, PALACE, OATHGATE, HOUSE, AVENUE, YARD }

    /** One windblade sample: a point of its spine and its height there. */
    record Spine(double x, double z, int h, double dx, double dz, double lean) {
    }

    record Bowl(double x, double z, double ax, double az) {
    }

    /** The city's plan relative to its centre. */
    record Plan(List<Spine> spines, Map<Long, List<Spine>> buckets, List<Bowl> bowls, int px, int pz, int ox, int oz) {
    }

    private static final Map<Layout, Plan> PLANS = new java.util.concurrent.ConcurrentHashMap<>();

    public KholinarFeature() {
        super(Config.CODEC);
    }

    static Plan plan(Layout l) {
        return PLANS.computeIfAbsent(l, KholinarFeature::makePlan);
    }

    private static Plan makePlan(Layout l) {
        java.util.Random r = new java.util.Random(l.x() * 341873128712L ^ l.z() * 132897987541L ^ 0x4B484F4CL);
        int R = l.radius(), inner = R - l.wallThickness() - 8;
        // the palace in the north of the city on a raised plinth; the Oathgate platform east of it, joined by the
        // Sunwalk from the palace's east side
        int px = -PW / 2 - 10, pz = -R / 2 - PD / 2;
        int ox = px + PW + WALK + OR, oz = pz + PD / 2;
        List<Spine> spines = new ArrayList<>();
        for (int f = 0; f < l.fins(); f++) {
            double a = Math.PI * 2 * f / Math.max(1, l.fins()) + r.nextDouble() * 0.5;
            double r0 = R * (0.22 + r.nextDouble() * 0.5);
            double x = r0 * Math.cos(a), z = r0 * Math.sin(a);
            double dir = a + Math.PI / 2 * (r.nextBoolean() ? 1 : -1) + (r.nextDouble() - 0.5) * 0.6;
            double turn = (r.nextDouble() - 0.5) / 60;                          // a slow curve along it
            int length = (int) (l.finLength() * (0.6 + r.nextDouble() * 0.4));
            double humps = 2 + r.nextInt(2), phase = r.nextDouble(), tall = 0.6 + r.nextDouble() * 0.4;
            double lean = (r.nextBoolean() ? 1 : -1) * CURL * (0.5 + r.nextDouble() * 0.5);
            for (int t = 0; t < length; t++) {
                x += Math.cos(dir);
                z += Math.sin(dir);
                dir += turn;
                double u = (double) t / length;
                double ends = Mth.clamp(Math.min(u, 1 - u) / 0.12, 0, 1);
                double leap = Math.pow(Math.abs(Math.sin(Math.PI * (u * humps + phase))), 0.6);
                int h = (int) Math.round(l.finHeight() * tall * ends * (0.15 + 0.85 * leap));
                if (h < 2 || Math.hypot(x, z) > inner || nearCivic(x, z, px, pz, ox, oz, FIN_HALF + 4)) {
                    continue;
                }
                spines.add(new Spine(x, z, h, Math.cos(dir), Math.sin(dir), lean));
            }
        }
        Map<Long, List<Spine>> buckets = new HashMap<>();
        for (Spine s : spines) {
            int reach = FIN_HALF + 9;
            for (int bx = Mth.floor((s.x() - reach) / 16); bx <= Mth.floor((s.x() + reach) / 16); bx++) {
                for (int bz = Mth.floor((s.z() - reach) / 16); bz <= Mth.floor((s.z() + reach) / 16); bz++) {
                    buckets.computeIfAbsent(key(bx, bz), k -> new ArrayList<>()).add(s);
                }
            }
        }
        List<Bowl> bowls = new ArrayList<>();
        for (int tries = 0; bowls.size() < l.bowls() && tries < l.bowls() * 20; tries++) {
            double a = r.nextDouble() * Math.PI * 2, d = R * (0.3 + r.nextDouble() * 0.4);
            double ax = R * (0.1 + r.nextDouble() * 0.07), az = R * (0.08 + r.nextDouble() * 0.06);
            double bx = d * Math.cos(a), bz = d * Math.sin(a);
            if (Math.hypot(bx, bz) + Math.max(ax, az) > inner - 4 || nearCivic(bx, bz, px, pz, ox, oz, Math.max(ax, az) + 6)) {
                continue;
            }
            boolean clash = false;
            for (Bowl b : bowls) {
                clash |= Math.hypot(b.x() - bx, b.z() - bz) < Math.max(b.ax(), b.az()) + Math.max(ax, az) + 10;
            }
            if (!clash) {
                bowls.add(new Bowl(bx, bz, ax, az));
            }
        }
        return new Plan(spines, buckets, bowls, px, pz, ox, oz);
    }

    private static boolean nearCivic(double x, double z, int px, int pz, int ox, int oz, double margin) {
        boolean palace = x > px - PH - margin && x < px + PW + margin && z > pz - margin && z < pz + PD + margin;
        boolean walk = x >= px + PW - margin && x <= ox && Math.abs(z - oz) <= WALK_HALF + 1 + margin;
        return palace || walk || Math.hypot(x - ox, z - oz) < OR + RAMP + margin;
    }

    private static long key(int bx, int bz) {
        return ((long) bx << 32) ^ (bz & 0xffffffffL);
    }

    /** The nearest windblade spine to a point: {distance, height, signed offset to its side, curl}; distance is
     *  large if none is near. */
    static double[] fin(Plan p, double x, double z) {
        List<Spine> near = p.buckets().get(key(Mth.floor(x / 16), Mth.floor(z / 16)));
        double best = 1e9;
        Spine at = null;
        if (near != null) {
            for (Spine s : near) {
                double d = (s.x() - x) * (s.x() - x) + (s.z() - z) * (s.z() - z);
                if (d < best) {
                    best = d;
                    at = s;
                }
            }
        }
        if (at == null) {
            return new double[] {1e9, 0, 0, 0};
        }
        double side = (x - at.x()) * -at.dz() + (z - at.z()) * at.dx();
        return new double[] {Math.sqrt(best), at.h(), side, at.lean()};
    }

    /** Whether a windblade fills this height (0 at its foot, 1 at its crest) at this offset from its spine: thick at
     *  the foot, a blade at the crest, curling over to one side like a breaking wave. */
    static boolean blade(double side, double lean, double f) {
        double centre = lean * f * f, half = FOOT + (CREST - FOOT) * Math.sqrt(f);
        return Math.abs(side - centre) <= half;
    }

    /** How deep a scooped district lies under the city's level here: stepped at its rim. */
    static int bowl(Plan p, Layout l, double x, double z) {
        int depth = 0;
        for (Bowl b : p.bowls()) {
            double e = Math.hypot((x - b.x()) / b.ax(), (z - b.z()) / b.az());
            depth = Math.max(depth, (int) Math.round(l.bowlDepth() * Mth.clamp((1 - e) / 0.18, 0, 1)));
        }
        return depth;
    }

    /** Whether a point lies under a bowl's rim zone, where cuts show the strata. */
    private static boolean nearBowl(Plan p, double x, double z) {
        for (Bowl b : p.bowls()) {
            if (Math.hypot((x - b.x()) / b.ax(), (z - b.z()) / b.az()) < 1.15) {
                return true;
            }
        }
        return false;
    }

    /** Whether house lot (i, j) is built: inside the wall, off the avenues, clear of the civic quarter, the windblades
     *  and the bowl rims, and not one of the open squares. */
    static boolean lot(Plan p, Layout l, int i, int j) {
        int x0 = i * LX + 1, z0 = j * LZ + 1, x1 = x0 + HOUSE - 1, z1 = z0 + HOUSE - 1;
        double lim = l.radius() - l.wallThickness() - 3;
        if (Math.hypot(Math.max(Math.abs(x0), Math.abs(x1)), Math.max(Math.abs(z0), Math.abs(z1))) > lim) {
            return false;
        }
        if ((x0 - 1 <= AVENUE && x1 + 1 >= -AVENUE) || (z0 - 1 <= AVENUE && z1 + 1 >= -AVENUE)) {
            return false;
        }
        double cx = (x0 + x1) / 2.0, cz = (z0 + z1) / 2.0;
        if (nearCivic(cx, cz, p.px(), p.pz(), p.ox(), p.oz(), 6) || fin(p, cx, cz)[0] < FIN_HALF + 5) {
            return false;
        }
        int b = bowl(p, l, x0, z0);
        if (bowl(p, l, x1, z0) != b || bowl(p, l, x0, z1) != b || bowl(p, l, x1, z1) != b || bowl(p, l, cx, cz) != b) {
            return false;
        }
        return hash(i, j, 3) > 0.12;
    }

    /** What stands at a point relative to the centre (for tests and the column builder). */
    static Kind kind(Plan p, Layout l, int x, int z) {
        double d = Math.hypot(x, z);
        if (d > l.radius() + 0.5) {
            return Kind.OUTSIDE;
        }
        if (d >= l.radius() - l.wallThickness()) {
            return Math.abs(x) <= l.gate() / 2 || Math.abs(z) <= l.gate() / 2 ? Kind.GATE : Kind.WALL;
        }
        if (fin(p, x, z)[0] < FIN_HALF) {
            return Kind.FIN;
        }
        if (x >= p.px() - PH && x < p.px() + PW && z >= p.pz() && z < p.pz() + PD) {
            int lx = x - p.px();
            if (lx >= 0 || Math.abs(z - p.pz() - PD / 2) <= 4) {
                return Kind.PALACE;
            }
        }
        double od = Math.hypot(x - p.ox(), z - p.oz());
        boolean walk = x >= p.px() + PW && x < p.ox() - OR + 1 && Math.abs(z - p.oz()) <= WALK_HALF + 1;
        if (od <= OR + 0.5 || walk || (x > p.ox() + OR && x <= p.ox() + OR + RAMP && Math.abs(z - p.oz()) <= 2)) {
            return Kind.OATHGATE;
        }
        int i = Math.floorDiv(x, LX), j = Math.floorDiv(z, LZ);
        int lx = Math.floorMod(x, LX), lz = Math.floorMod(z, LZ);
        if (lx >= 1 && lx <= HOUSE && lz >= 1 && lz <= HOUSE && lot(p, l, i, j)) {
            return Kind.HOUSE;
        }
        return Math.abs(x) <= AVENUE || Math.abs(z) <= AVENUE ? Kind.AVENUE : Kind.YARD;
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
        Plan p = plan(l);
        int base = l.baseY() != Integer.MIN_VALUE ? l.baseY() : Mth.floor(RosharMap.get().surfaceAt(l.x(), l.z()));
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                int rx = x - l.x(), rz = z - l.z();
                Kind k = kind(p, l, rx, rz);
                if (k == Kind.OUTSIDE) {
                    continue;
                }
                int ground = FeatureSurface.height(level, x, z);
                if (!level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty()) {
                    continue;                                                    // a river or lake: leave it be
                }
                any = true;
                int floor = base - bowl(p, l, rx, rz);
                BlockState fill = level.getBlockState(m.set(x, Math.min(ground, floor) - 1, z));
                if (!fill.isSolid() || fill.is(net.minecraft.tags.BlockTags.LEAVES) || fill.is(net.minecraft.tags.BlockTags.LOGS)) {
                    fill = Blocks.STONE.defaultBlockState();
                }
                for (int y = Math.min(ground, floor) - 1; y < floor; y++) {
                    level.setBlock(m.set(x, y, z), fill, 2);
                }
                for (int y = floor; y < Math.max(ground, floor) + CLEAR; y++) {
                    if (!level.getBlockState(m.set(x, y, z)).isAir()) {
                        level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                if (nearBowl(p, rx, rz)) {                                       // the scooped cuts show bright strata
                    for (int y = base - l.bowlDepth() - 1; y < floor; y++) {
                        level.setBlock(m.set(x, y, z), WindbladeFeature.band(c.strata(), y), 2);
                    }
                }
                switch (k) {
                    case WALL -> {
                        int top = floor + l.wallHeight();
                        boolean outer = Math.hypot(rx, rz) >= l.radius() - 1;
                        if (outer && ((x + z) & 1) == 0) {
                            top++;                                               // crenels along the outer edge
                        }
                        for (int y = floor - 1; y < top; y++) {
                            level.setBlock(m.set(x, y, z), c.wall(), 2);
                        }
                    }
                    case GATE, AVENUE -> level.setBlock(m.set(x, floor - 1, z), c.street(), 2);
                    case FIN -> {
                        double[] f = fin(p, rx, rz);
                        int h = (int) f[1];
                        level.setBlock(m.set(x, floor - 1, z), WindbladeFeature.band(c.strata(), floor - 1), 2);
                        for (int y = 0; y < h; y++) {
                            if (blade(f[2], f[3], (double) y / h)) {
                                level.setBlock(m.set(x, floor + y, z), WindbladeFeature.band(c.strata(), floor + y), 2);
                            }
                        }
                    }
                    case PALACE -> palace(level, m, x, z, rx - p.px(), rz - p.pz(), floor, c);
                    case OATHGATE -> oathgate(level, m, x, z, rx - p.ox(), rz - p.oz(), floor, c);
                    case HOUSE -> house(level, m, x, z, Math.floorMod(rx, LX) - 1, Math.floorMod(rz, LZ) - 1,
                            floor, storeys(Math.floorDiv(rx, LX), Math.floorDiv(rz, LZ)), c);
                    case YARD -> yard(level, m, p, l, x, z, rx, rz, floor, c);
                    default -> {
                    }
                }
            }
        }
        return any;
    }

    /** A house's low (east) wall height: most are one storey, some two. */
    static int storeys(int i, int j) {
        return hash(i, j, 5) < 0.3 ? 5 : 2;
    }

    /** A wedge house column: glazed west front round a door, plain sides, a tarred roof sloping down to the east. */
    private static void house(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int hx, int hz, int floor,
                              int low, Palette c) {
        int last = HOUSE - 1, roofY = floor + low + (last - hx);
        boolean west = hx == 0, east = hx == last, side = hz == 0 || hz == last, cornerCol = (west || east) && side;
        level.setBlock(m.set(x, floor - 1, z), c.house(), 2);
        int mid = HOUSE / 2;
        if (west || east || side) {
            for (int y = floor; y < roofY; y++) {
                m.set(x, y, z);
                if (west && hz == mid && y < floor + 2) {
                    BlockState d = c.door();
                    if (d.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                        d = d.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
                    }
                    if (d.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                        d = d.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, y == floor ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
                    }
                    level.setBlock(m, d, 2);
                } else if (west && !cornerCol && y > floor && y < roofY - 1) {
                    boolean doorBelow = y < floor + 2;
                    level.setBlock(m, pane(c.window(), !(doorBelow && hz - 1 == mid), !(doorBelow && hz + 1 == mid)), 2);
                } else {
                    level.setBlock(m, cornerCol ? c.corner() : c.house(), 2);
                }
            }
        }
        level.setBlock(m.set(x, roofY, z), stair(c.roof(), Direction.WEST), 2);
        if (!east) {
            level.setBlock(m.set(x, roofY - 1, z), side || west ? c.house() : c.roofFill(), 2);
        }
    }

    /** A yard or lane: eaves and overhangs of the neighbouring houses, carved shalebark round their feet. */
    private static void yard(WorldGenLevel level, BlockPos.MutableBlockPos m, Plan p, Layout l, int x, int z, int rx,
                             int rz, int floor, Palette c) {
        int i = Math.floorDiv(rx, LX), j = Math.floorDiv(rz, LZ), lx = Math.floorMod(rx, LX), lz = Math.floorMod(rz, LZ);
        boolean inRow = lz >= 1 && lz <= HOUSE;
        if (inRow && lx == HOUSE + 1 && lot(p, l, i, j)) {                       // eaves past the low east back
            level.setBlock(m.set(x, floor + storeys(i, j) - 1, z), stair(c.roof(), Direction.WEST), 2);
        } else if (inRow && lx == 0 && lot(p, l, i, j)) {                        // the roof ridge over the front
            level.setBlock(m.set(x, floor + storeys(i, j) + HOUSE - 1, z), c.roofFill(), 2);
        }
        if (c.shalebark().isEmpty()) {
            return;
        }
        boolean byHouse = (inRow && (lx == 0 || lx == HOUSE + 1) && lot(p, l, i, j))
                || (lx >= 1 && lx <= HOUSE && (lz == 0 || lz == HOUSE + 1) && lot(p, l, i, j));
        boolean door = lx == 0 && lz == 1 + HOUSE / 2;
        double h = hash(x, z, 9);
        if (byHouse && !door && h < 0.35) {
            level.setBlock(m.set(x, floor, z), c.shalebark().get((int) (h * 1000) % c.shalebark().size()), 2);
        }
    }

    /** The palace: a plinth with steps up from the west, a tall wedge-roofed hall, and the flat eastern wing behind. */
    private static void palace(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int lx, int lz, int floor,
                               Palette c) {
        if (lx < 0) {                                                            // the steps
            int h = PH + lx + 1;
            for (int y = floor - 1; y < floor + h - 1; y++) {
                level.setBlock(m.set(x, y, z), c.plinth(), 2);
            }
            level.setBlock(m.set(x, floor + h - 1, z), stair(c.roof().is(Blocks.DARK_OAK_STAIRS)
                    ? Blocks.STONE_BRICK_STAIRS.defaultBlockState() : c.roof(), Direction.EAST), 2);
            return;
        }
        for (int y = floor - 1; y < floor + PH; y++) {
            level.setBlock(m.set(x, y, z), c.plinth(), 2);
        }
        int top = floor + PH, bx = lx - 4, bz = lz - 4, wide = PD - 8;
        if (bz < 0 || bz >= wide) {
            return;
        }
        if (bx >= 0 && bx < HALL) {                                              // the hall
            int roofY = top + HALL_LOW + (HALL - 1 - bx);
            boolean west = bx == 0, east = bx == HALL - 1, side = bz == 0 || bz == wide - 1;
            if (west || east || side) {
                for (int y = top; y < roofY; y++) {
                    m.set(x, y, z);
                    boolean entrance = west && Math.abs(bz - wide / 2 + 0.5) < 1.5 && y < top + 4;
                    boolean band = (y - top) % 5 == 0;
                    boolean window = !band && !(west && side) && (y - top) % 5 >= 2
                            && ((west && bz % 4 == 2) || (side && bx % 4 == 2 && (y - top) % 5 == 2));
                    if (entrance) {
                        level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
                    } else if (window) {
                        level.setBlock(m, west ? pane(c.window(), true, true) : paneEW(c.window()), 2);
                    } else {
                        level.setBlock(m, (west || east) && side || band ? c.corner() : c.palace(), 2);
                    }
                }
            }
            level.setBlock(m.set(x, roofY, z), stair(c.roof(), Direction.WEST), 2);
            level.setBlock(m.set(x, roofY - 1, z), c.roofFill(), 2);
        } else if (bx >= HALL && bx < PW - 4 && bz >= 6 && bz < wide - 6) {   // the eastern wing, flat roofed
            boolean east = bx == PW - 5, side = bz == 6 || bz == wide - 7;
            if (east || side) {
                for (int y = top; y < top + WING_LOW; y++) {
                    boolean window = (y - top) % 4 == 2 && (side ? bx % 3 == 0 : bz % 3 == 0);
                    level.setBlock(m.set(x, y, z), window ? (side ? paneEW(c.window()) : pane(c.window(), true, true)) : c.palace(), 2);
                }
            }
            level.setBlock(m.set(x, top + WING_LOW, z), c.roofFill(), 2);
        }
    }

    /** The Oathgate platform (the monastery dais): a raised round dais with a tenfold inlay, the control building,
     *  wedge-roofed chapels, a ramp down to the city, and the Sunwalk across to the palace. */
    private static void oathgate(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz, int floor,
                                 Palette c) {
        double d = Math.hypot(dx, dz);
        if (d > OR + 0.5 && dx > 0) {                                            // the ramp down to the city, east
            int h = OR + RAMP + 1 - dx;
            for (int y = floor - 1; y < floor + h - 1; y++) {
                level.setBlock(m.set(x, y, z), c.oathgate(), 2);
            }
            level.setBlock(m.set(x, floor + h - 1, z), stair(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), Direction.WEST), 2);
            return;
        }
        if (d > OR + 0.5) {                                                      // the Sunwalk: a covered way on piers
            int deck = floor + OH - 1;
            boolean edge = Math.abs(dz) == WALK_HALF + 1, pier = Math.floorMod(dx, 4) == 0;
            if (pier) {
                for (int y = floor - 1; y < deck; y++) {
                    level.setBlock(m.set(x, y, z), c.oathgate(), 2);
                }
            }
            level.setBlock(m.set(x, deck, z), c.inlay(), 2);
            if (edge) {
                for (int y = deck + 1; y < deck + 4; y++) {
                    level.setBlock(m.set(x, y, z), pier ? c.oathgate() : Blocks.AIR.defaultBlockState(), 2);
                }
                if (!pier) {
                    level.setBlock(m.set(x, deck + 1, z), c.wall().is(Blocks.POLISHED_ANDESITE)
                            ? Blocks.ANDESITE_WALL.defaultBlockState() : c.oathgate(), 2);
                }
            }
            level.setBlock(m.set(x, deck + 4, z), c.roofFill(), 2);
            return;
        }
        int top = floor + OH;
        double a = Math.atan2(dz, dx) + Math.PI;
        boolean spoke = Math.abs(((a / (Math.PI * 2) * 10) % 1) - 0.5) > 0.5 - 0.6 / Math.max(1, d);
        boolean inlay = d > OR - 1 || (d > 3.5 && d < 4.5) || (d > 4.5 && spoke);
        for (int y = floor - 1; y < top; y++) {
            level.setBlock(m.set(x, y, z), y == top - 1 && inlay ? c.inlay() : c.oathgate(), 2);
        }
        if (Math.abs(dx) <= 3 && Math.abs(dz) <= 3) {                            // the control building
            boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
            for (int y = top; y < top + 5; y++) {
                boolean door = dx == -3 && dz == 0 && y < top + 2;
                if (wall && !door) {
                    level.setBlock(m.set(x, y, z), c.oathgate(), 2);
                }
            }
            level.setBlock(m.set(x, top + 5, z), c.inlay(), 2);
        }
        for (int[] ch : CHAPELS) {                                               // the monastery's chapels, wedge roofed
            int hx = dx - ch[0], hz = dz - ch[1];
            if (hx >= 0 && hx < HOUSE && hz >= 0 && hz < HOUSE) {
                house(level, m, x, z, hx, hz, top, 3, c);
            }
        }
    }

    private static BlockState pane(BlockState s, boolean north, boolean south) {
        if (s.hasProperty(BlockStateProperties.NORTH)) {
            s = s.setValue(BlockStateProperties.NORTH, north).setValue(BlockStateProperties.SOUTH, south);
        }
        return s;
    }

    private static BlockState paneEW(BlockState s) {
        if (s.hasProperty(BlockStateProperties.EAST)) {
            s = s.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
        }
        return s;
    }

    private static BlockState stair(BlockState s, Direction facing) {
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
