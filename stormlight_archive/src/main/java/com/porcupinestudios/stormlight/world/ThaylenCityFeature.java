package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * Thaylen City ({@code stormlight_archive:thaylen_city}; docs/plans/roshar-regions/thaylenah.md). Canon (Oathbringer 58,
 * 59 and 120, TWoK 33; paraphrased): a port with its back to a mountain for shelter; a wide, squat wall on the west
 * runs from the cliffs to the foothills, the Low Ward's modest stone houses crowded at its base and the wooden docks
 * out beyond it; the raised Ancient Ward in the middle, its shape carved millennia ago; step-like Loft Wards climbing
 * behind it, many of their buildings wooden; the Royal Ward at the top with palaces, mansions and the ten temples of the
 * Heralds, high domes where glyphward smoke pools and leaks out through a hole; the Oathgate platform on the Royal Ward's
 * northern edge near the sea cliffs, made a sculpture garden; the city's plan follows a four-pointed star cymatic
 * pattern (TWoK 33, Kabsal's plate); famed for fine marble; after the Everstorm hundreds of
 * buildings fallen in and the docks swept away.
 *
 * <p>Ours: terraces of marble cut into the ground and built up from it, curving back at their ends like seats round a
 * stage, with stair lanes between them; the Ancient Ward as a raised four-pointed star; the wall, the docks (ruined
 * piers), timber houses on the lower tiers and marble mansions on the Royal Ward, ten domed temples with braziers, and
 * the Oathgate platform. City-scale: each column follows from {@link #top} and {@link #kind}, so each chunk builds its
 * own part. Layout, sizes and blocks are our guesses.
 */
public class ThaylenCityFeature extends Feature<ThaylenCityFeature.Config> {
    public record Layout(int x, int z, int radius, int wallX, int tierRun, int step, int levels, int baseY) {
        public static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Layout::x),
                Codec.INT.fieldOf("z").forGetter(Layout::z),
                Codec.intRange(80, 300).fieldOf("radius").forGetter(Layout::radius),
                Codec.intRange(40, 280).fieldOf("wall_x").forGetter(Layout::wallX),
                Codec.intRange(8, 60).fieldOf("tier_run").forGetter(Layout::tierRun),
                Codec.intRange(2, 8).fieldOf("step").forGetter(Layout::step),
                Codec.intRange(2, 10).fieldOf("levels").forGetter(Layout::levels),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Layout::baseY)).apply(i, Layout::new));
    }

    public record Palette(BlockState marble, BlockState trim, BlockState timber, BlockState post, BlockState roof,
                          BlockState window, BlockState door, BlockState street, BlockState deck, BlockState pier,
                          BlockState rubble, BlockState brazier, BlockState inlay) {
        public static final Codec<Palette> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("marble").forGetter(Palette::marble),
                BlockState.CODEC.fieldOf("trim").forGetter(Palette::trim),
                BlockState.CODEC.fieldOf("timber").forGetter(Palette::timber),
                BlockState.CODEC.fieldOf("post").forGetter(Palette::post),
                BlockState.CODEC.fieldOf("roof").forGetter(Palette::roof),
                BlockState.CODEC.fieldOf("window").forGetter(Palette::window),
                BlockState.CODEC.fieldOf("door").forGetter(Palette::door),
                BlockState.CODEC.fieldOf("street").forGetter(Palette::street),
                BlockState.CODEC.fieldOf("deck").forGetter(Palette::deck),
                BlockState.CODEC.fieldOf("pier").forGetter(Palette::pier),
                BlockState.CODEC.fieldOf("rubble").forGetter(Palette::rubble),
                BlockState.CODEC.fieldOf("brazier").forGetter(Palette::brazier),
                BlockState.CODEC.fieldOf("inlay").forGetter(Palette::inlay)).apply(i, Palette::new));
    }

    public record Config(Layout layout, Palette palette, float ruined) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Layout.CODEC.fieldOf("layout").forGetter(Config::layout),
                Palette.CODEC.fieldOf("palette").forGetter(Config::palette),
                Codec.floatRange(0, 1).fieldOf("ruined").forGetter(Config::ruined)).apply(i, Config::new));
    }

    public enum Kind { OUTSIDE, DOCKS, WALL, GATE, TEMPLE, OATHGATE, HOUSE, LANE, STREET }

    /** House lots: LX by LZ cells, the house HOUSE square inside; the wall THICK deep and WALL_H high; temples TEMPLE in
     *  half size; the Oathgate platform's radius; stair lanes every LANE_EVERY blocks. */
    static final int LX = 8, LZ = 7, HOUSE = 5, THICK = 8, WALL_H = 7, TEMPLE = 6, OR = 12, LANE_EVERY = 40, CLEAR = 16;

    public ThaylenCityFeature() {
        super(Config.CODEC);
    }

    /** How far up the city a point is: east, the tiers curving back toward the west at their ends. */
    static double up(Layout l, double x, double z) {
        return x + z * z / (2.5 * l.radius());
    }

    /** The tier level: 0 in the Low Ward, rising every {@code tier_run} up to the Royal Ward; the Ancient Ward a raised
     *  four-pointed star. */
    static int level(Layout l, double x, double z) {
        double u = up(l, x, z);
        int lvl = u < -l.wallX() * 0.35 ? 0 : Math.min(l.levels(), 1 + (int) Math.floor((u + l.wallX() * 0.35) / l.tierRun()));
        double ax = x + l.wallX() * 0.4, r = Math.hypot(ax, z), a = Math.atan2(z, ax);
        double star = l.wallX() * 0.26 * (0.32 + 0.68 * Math.pow(Math.abs(Math.cos(2 * a)), 4));
        if (r < star) {
            lvl = Math.max(lvl, 3);
        }
        return lvl;
    }

    /** Whether a point lies in the Ancient Ward's star. */
    static boolean ancient(Layout l, double x, double z) {
        double ax = x + l.wallX() * 0.4, r = Math.hypot(ax, z), a = Math.atan2(z, ax);
        return r < l.wallX() * 0.26 * (0.32 + 0.68 * Math.pow(Math.abs(Math.cos(2 * a)), 4));
    }

    static boolean lane(Layout l, int x, int z) {
        return Math.abs(z - Math.round(z / (double) LANE_EVERY) * LANE_EVERY) <= 1 && !ancient(l, x, z) && level(l, x, z) < l.levels();
    }

    /** The walking surface's height above the base: tier levels, with stair lanes climbing to the next tier. */
    static int top(Layout l, int x, int z) {
        int lvl = level(l, x, z);
        int h = lvl * l.step();
        if (lane(l, x, z) && level(l, x + l.step(), z) > lvl) {
            for (int k = 1; k <= l.step(); k++) {                                // how far ahead the next tier begins
                if (level(l, x + k, z) > lvl) {
                    h += l.step() - k + 1;
                    break;
                }
            }
        }
        return h;
    }

    /** The ten temples on the Royal Ward, as centres. */
    static int[][] temples(Layout l) {
        int[][] out = new int[10][];
        int ux = (int) (l.radius() * 0.48), sp = TEMPLE * 2 + 6;
        for (int k = 0; k < 10; k++) {
            out[k] = new int[] {ux + (k / 5) * sp, (k % 5 - 2) * sp};
        }
        return out;
    }

    private static final java.util.Map<Layout, int[]> OATHGATES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The Oathgate platform's centre: on the Royal Ward's north edge, as far north as the land reaches there (read
     *  from the map, so the platform stands on the cliff top and not in the sea); a fixed spot when the base is given. */
    static int[] oathgate(Layout l) {
        return OATHGATES.computeIfAbsent(l, k -> {
            int ox = (int) (k.radius() * 0.55), north = -(int) (k.radius() * 0.66);
            if (k.baseY() != Integer.MIN_VALUE) {
                return new int[] {ox, north};
            }
            RosharMap map = RosharMap.get();
            for (int oz = north; oz < 0; oz += 2) {
                boolean land = true;
                for (int[] d : new int[][] {{0, 0}, {OR, 0}, {-OR, 0}, {0, OR}, {0, -OR}}) {
                    land &= map.surfaceAt(k.x() + ox + d[0], k.z() + oz + d[1]) >= 65;
                }
                if (land) {
                    return new int[] {ox, oz};
                }
            }
            return new int[] {ox, north};
        });
    }

    static boolean lot(Layout l, int i, int j) {
        int x0 = i * LX + 1, z0 = j * LZ + 1, x1 = x0 + HOUSE - 1, z1 = z0 + HOUSE - 1;
        if (x0 < -l.wallX() + 3 || Math.hypot(Math.max(Math.abs(x0), Math.abs(x1)), Math.max(Math.abs(z0), Math.abs(z1))) > l.radius() - 3) {
            return false;
        }
        int t = top(l, x0, z0);
        if (top(l, x1, z0) != t || top(l, x0, z1) != t || top(l, x1, z1) != t || top(l, x1 + 1, z0) != t
                || top(l, x0 - 1, z0) != t || top(l, x0, z0 - 1) != t || top(l, x0, z1 + 1) != t) {
            return false;                                                        // never across a tier edge
        }
        for (int z = z0 - 1; z <= z1 + 1; z++) {
            if (lane(l, x0, z)) {
                return false;
            }
        }
        if (Math.abs(z0 + 2) <= 4 && x0 < -l.wallX() * 0.4 + 8) {
            return false;                                                        // the street in from the gate
        }
        for (int[] t2 : temples(l)) {
            if (Math.abs(x0 + 2 - t2[0]) < TEMPLE + 6 && Math.abs(z0 + 2 - t2[1]) < TEMPLE + 6) {
                return false;
            }
        }
        int[] o = oathgate(l);
        if (Math.hypot(x0 + 2 - o[0], z0 + 2 - o[1]) < OR + 6) {
            return false;
        }
        return hash(i, j, 4) > 0.14;
    }

    /** Whether house lot (i, j) fell in the Everstorm: the Low Ward's modest stone houses in the wall's shadow came
     *  through (OB 58), the Royal Ward's mansions fell less often than the wooden Loft Wards. */
    static boolean ruined(Layout l, int i, int j, float chance) {
        int lvl = level(l, i * LX + 3, j * LZ + 3);
        if (lvl == 0) {
            return false;
        }
        return hash(i, j, 6) < chance * (lvl >= l.levels() ? 0.5 : 1);
    }

    /** The Oathgate platform's statues (it was made a sculpture garden; most now lie toppled): offsets from its
     *  centre, and for a toppled one the block it fell onto. */
    static final int[][] STATUES = {{8, 0, 9, 0}, {6, 6, 7, 7}, {0, 8, 0, 9}, {-6, 6, -7, 7}, {-6, -6, -7, -7},
            {0, -8, 0, -9}, {6, -6, 7, -7}, {4, 3, 5, 3}};

    static Kind kind(Layout l, int x, int z) {
        if (Math.hypot(x, z) > l.radius() + 0.5) {
            return Kind.OUTSIDE;
        }
        if (x < -l.wallX() - THICK) {
            return Kind.DOCKS;
        }
        if (x < -l.wallX()) {
            return Math.abs(z) <= 2 ? Kind.GATE : Kind.WALL;
        }
        for (int[] t : temples(l)) {
            if (Math.abs(x - t[0]) <= TEMPLE && Math.abs(z - t[1]) <= TEMPLE) {
                return Kind.TEMPLE;
            }
        }
        int[] o = oathgate(l);
        if (Math.hypot(x - o[0], z - o[1]) <= OR + 0.5) {
            return Kind.OATHGATE;
        }
        if (lane(l, x, z)) {
            return Kind.LANE;
        }
        int lx = Math.floorMod(x, LX), lz = Math.floorMod(z, LZ);
        if (lx >= 1 && lx <= HOUSE && lz >= 1 && lz <= HOUSE && lot(l, Math.floorDiv(x, LX), Math.floorDiv(z, LZ))) {
            return Kind.HOUSE;
        }
        return Kind.STREET;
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
        int base = l.baseY() != Integer.MIN_VALUE ? l.baseY() : level.getSeaLevel() + 4;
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
                boolean water = !level.getBlockState(m.set(x, ground - 1, z)).getFluidState().isEmpty();
                if (k == Kind.DOCKS) {
                    if (water) {
                        any |= docks(level, m, x, z, rx, rz, ground, c);
                    }
                    continue;
                }
                boolean beach = ground <= level.getSeaLevel() + 1 && ground >= level.getSeaLevel() - 2;   // lone shore columns
                if (water || beach) {
                    continue;                                                    // the city stops at the shore
                }
                any = true;
                int lvl = level(l, rx, rz), t = base + (k == Kind.WALL || k == Kind.GATE ? 0 : top(l, rx, rz));
                BlockState fill = c.marble();
                for (int y = Math.min(ground, t - l.step()) - 1; y < t; y++) {   // the terrace, its face in marble
                    level.setBlock(m.set(x, y, z), fill, 2);
                }
                for (int y = t; y < Math.max(ground, t) + CLEAR; y++) {
                    if (!level.getBlockState(m.set(x, y, z)).isAir()) {
                        level.setBlock(m, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                boolean edge = top(l, rx + 1, rz) < top(l, rx, rz) || top(l, rx - 1, rz) < top(l, rx, rz)
                        || top(l, rx, rz + 1) < top(l, rx, rz) || top(l, rx, rz - 1) < top(l, rx, rz);
                level.setBlock(m.set(x, t - 1, z), edge || (ancient(l, rx, rz) && !ancient(l, rx - 1, rz)) ? c.trim() : c.street(), 2);
                switch (k) {
                    case WALL -> {
                        for (int y = t; y < t + WALL_H; y++) {
                            level.setBlock(m.set(x, y, z), c.marble(), 2);
                        }
                        if (rx == -l.wallX() - THICK && ((x + z) & 1) == 0) {
                            level.setBlock(m.set(x, t + WALL_H, z), c.trim(), 2);
                        }
                    }
                    case LANE -> {
                        if (top(l, rx + 1, rz) > top(l, rx, rz)) {                // a step up the stair lane
                            level.setBlock(m.set(x, t, z), stair(Blocks.DIORITE_STAIRS.defaultBlockState(), Direction.EAST), 2);
                        }
                    }
                    case TEMPLE -> {
                        for (int[] tc : temples(l)) {
                            if (Math.abs(rx - tc[0]) <= TEMPLE && Math.abs(rz - tc[1]) <= TEMPLE) {
                                temple(level, m, x, z, rx - tc[0], rz - tc[1], t, c);
                            }
                        }
                    }
                    case OATHGATE -> {
                        int[] o = oathgate(l);
                        oathgatePlatform(level, m, x, z, rx - o[0], rz - o[1], t, c);
                    }
                    case HOUSE -> {
                        int i = Math.floorDiv(rx, LX), j = Math.floorDiv(rz, LZ);
                        boolean royal = lvl >= l.levels();
                        boolean ruin = ruined(l, i, j, ctx.config().ruined());
                        house(level, m, x, z, Math.floorMod(rx, LX) - 1, Math.floorMod(rz, LZ) - 1, t, royal, ruin, hash(x, z, 8), c);
                    }
                    case STREET -> {
                        int i = Math.floorDiv(rx, LX), j = Math.floorDiv(rz, LZ);
                        boolean byRuin = lot(l, i, j) && ruined(l, i, j, ctx.config().ruined());
                        if (byRuin && hash(x, z, 9) < 0.25) {
                            level.setBlock(m.set(x, t, z), c.rubble(), 2);       // rubble slid out into the street
                        }
                    }
                    default -> {
                    }
                }
            }
        }
        return any;
    }

    /** A Thaylen house: timber walls on posts (marble for the Royal Ward's mansions), windows on every side, a door
     *  west, a hipped roof of dark shingles. A ruin keeps a stump of wall and a heap of rubble. */
    private static void house(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int hx, int hz, int floor,
                              boolean royal, boolean ruin, double h, Palette c) {
        int last = HOUSE - 1, wallH = royal ? 5 : 3, mid = HOUSE / 2;
        boolean west = hx == 0, east = hx == last, north = hz == 0, south = hz == last;
        boolean corner = (west || east) && (north || south), wall = west || east || north || south;
        level.setBlock(m.set(x, floor - 1, z), royal ? c.marble() : c.timber(), 2);
        if (ruin) {
            int stump = wall ? 1 + (int) (h * 2.2) : (h < 0.35 ? 1 : 0);
            for (int y = floor; y < floor + stump; y++) {
                level.setBlock(m.set(x, y, z), wall ? (corner ? (royal ? c.trim() : c.post()) : royal ? c.marble() : c.timber()) : c.rubble(), 2);
            }
            return;
        }
        if (wall) {
            for (int y = floor; y < floor + wallH; y++) {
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
                } else if (!corner && (y - floor) % 4 == 1 && ((west || east) ? hz % 2 == 1 : hx % 2 == 1)) {
                    BlockState w = c.window();
                    boolean alongZ = west || east;
                    if (w.hasProperty(BlockStateProperties.NORTH)) {
                        w = alongZ ? w.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true)
                                : w.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true);
                    }
                    level.setBlock(m, w, 2);
                } else {
                    level.setBlock(m, corner ? (royal ? c.trim() : c.post()) : royal ? c.marble() : c.timber(), 2);
                }
            }
        }
        // the hipped roof: rings stepping in from the eaves
        int ring = Math.min(Math.min(hx, last - hx), Math.min(hz, last - hz));
        int ry = floor + wallH + ring;
        if (ring >= mid) {
            level.setBlock(m.set(x, ry, z), c.roof().getBlock() == Blocks.DARK_OAK_STAIRS ? Blocks.DARK_OAK_SLAB.defaultBlockState() : c.roof(), 2);
            return;
        }
        Direction facing;
        if (ring == hx) {
            facing = Direction.EAST;
        } else if (ring == last - hx) {
            facing = Direction.WEST;
        } else if (ring == hz) {
            facing = Direction.SOUTH;
        } else {
            facing = Direction.NORTH;
        }
        level.setBlock(m.set(x, ry, z), stair(c.roof(), facing), 2);
        if (ring > 0) {
            level.setBlock(m.set(x, ry - 1, z), royal ? c.marble() : c.timber(), 2);
        }
    }

    /** A temple of a Herald: a marble hall under a high dome with a smoke hole, a brazier burning in the middle. */
    private static void temple(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz, int floor,
                               Palette c) {
        int ring = Math.max(Math.abs(dx), Math.abs(dz)), hall = 5;
        level.setBlock(m.set(x, floor - 1, z), c.trim(), 2);
        if (ring == TEMPLE) {
            for (int y = floor; y < floor + hall; y++) {
                boolean door = dx == -TEMPLE && Math.abs(dz) <= 1 && y < floor + 3;
                boolean pillar = (Math.abs(dx) + Math.abs(dz)) % 3 == 0;
                level.setBlock(m.set(x, y, z), door ? Blocks.AIR.defaultBlockState() : pillar ? c.trim() : c.marble(), 2);
            }
        }
        double r = Math.hypot(dx, dz);
        if (ring == TEMPLE || r > TEMPLE - 0.5) {
            level.setBlock(m.set(x, floor + hall, z), c.marble(), 2);           // the roof round the dome's foot
        }
        if (r <= TEMPLE - 0.5) {
            int shell = floor + hall + (int) Math.round(Math.sqrt(Math.max(0, (TEMPLE - 0.5) * (TEMPLE - 0.5) - r * r)));
            int from = r > TEMPLE - 2 ? floor + hall : Math.max(floor + hall, shell - 2);
            if (r >= 1) {                                                        // the smoke hole at the crown
                for (int y = from; y <= shell; y++) {
                    level.setBlock(m.set(x, y, z), c.marble(), 2);
                }
            }
            if (dx == 0 && dz == 0) {
                level.setBlock(m.set(x, floor, z), c.brazier(), 2);
            }
        }
    }

    /** The Oathgate platform: a raised round dais with an inlaid ring and the small control building. */
    private static void oathgatePlatform(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int dx, int dz,
                                         int floor, Palette c) {
        double d = Math.hypot(dx, dz);
        int top = floor + 2;
        for (int y = floor - 1; y < top; y++) {
            level.setBlock(m.set(x, y, z), y == top - 1 && (d > OR - 1.5 || Math.abs(d - 6) < 0.6) ? c.inlay() : c.marble(), 2);
        }
        if (d > OR - 0.5 && Math.abs(dz) <= 1 && dx < 0) {
            level.setBlock(m.set(x, top - 1, z), stair(Blocks.DIORITE_STAIRS.defaultBlockState(), Direction.EAST), 2);
        }
        for (int k = 0; k < STATUES.length; k++) {                              // the sculpture garden, mostly toppled
            int[] st = STATUES[k];
            boolean standing = k % 4 == 0;
            if (dx == st[0] && dz == st[1]) {
                int h = standing ? 3 : 1;
                for (int y = top; y < top + h; y++) {
                    level.setBlock(m.set(x, y, z), c.trim(), 2);
                }
                if (standing) {
                    level.setBlock(m.set(x, top + h, z), c.marble(), 2);
                }
            } else if (!standing && dx == st[2] && dz == st[3]) {
                level.setBlock(m.set(x, top, z), c.trim(), 2);                  // the fallen figure
            }
        }
        if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2) {
            boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
            for (int y = top; y < top + 4; y++) {
                if (wall && !(dx == -2 && dz == 0 && y < top + 2)) {
                    level.setBlock(m.set(x, y, z), c.trim(), 2);
                }
            }
            level.setBlock(m.set(x, top + 4, z), c.marble(), 2);
        }
    }

    /** The docks beyond the wall, swept away by the Everstorm: piers on posts, their decks mostly gone. */
    private static boolean docks(WorldGenLevel level, BlockPos.MutableBlockPos m, int x, int z, int rx, int rz, int surface,
                                 Palette c) {
        int pz = Math.floorMod(rz, 14);
        if (pz > 2) {
            return false;
        }
        boolean post = (pz == 0 || pz == 2) && Math.floorMod(rx, 4) == 0;
        boolean deck = hash(x, z, 11) > 0.55 || hash(Math.floorDiv(rx, 6), rz, 12) > 0.7;
        if (post) {
            level.setBlock(m.set(x, surface, z), c.pier(), 2);
            for (int y = surface - 1; y > surface - 16 && !level.getBlockState(m.set(x, y, z)).getFluidState().isEmpty(); y--) {
                level.setBlock(m, c.pier(), 2);
            }
        }
        if (deck && !post) {
            level.setBlock(m.set(x, surface, z), c.deck(), 2);
        }
        return post || deck;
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
