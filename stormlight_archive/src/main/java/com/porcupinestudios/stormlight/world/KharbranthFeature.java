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
    /** Where and how big: the crack's size, the terraces (each about {@code tier_run} deep and rising about
     *  {@code step}), split across into shelves {@code shelf_min} to {@code shelf_max} wide, up to {@code shelf_rise} apart
     *  in height; the mountain's peak; how far the crack's walls bulge and notch ({@code rough}); stair alleys every
     *  {@code alley_min} to {@code alley_max} across; a lamp every {@code road_lamp} along the Ralinsa. */
    public record Layout(int x, int z, int baseY, int width, int length, int tierRun, int step, int peak, int shelfMin,
                         int shelfMax, int shelfRise, int rough, int alleyMin, int alleyMax, int roadLamp) {
        public static final Codec<Layout> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Layout::x),
                Codec.INT.fieldOf("z").forGetter(Layout::z),
                Codec.INT.optionalFieldOf("base_y", Integer.MIN_VALUE).forGetter(Layout::baseY),
                Codec.intRange(20, 120).fieldOf("crack_width").forGetter(Layout::width),
                Codec.intRange(50, 240).fieldOf("crack_length").forGetter(Layout::length),
                Codec.intRange(6, 40).fieldOf("tier_run").forGetter(Layout::tierRun),
                Codec.intRange(2, 8).fieldOf("step").forGetter(Layout::step),
                Codec.intRange(16, 200).fieldOf("peak").forGetter(Layout::peak),
                Codec.intRange(4, 60).fieldOf("shelf_min").forGetter(Layout::shelfMin),
                Codec.intRange(4, 80).fieldOf("shelf_max").forGetter(Layout::shelfMax),
                Codec.intRange(0, 4).fieldOf("shelf_rise").forGetter(Layout::shelfRise),
                Codec.intRange(0, 4).fieldOf("rough").forGetter(Layout::rough),
                Codec.intRange(8, 80).fieldOf("alley_min").forGetter(Layout::alleyMin),
                Codec.intRange(8, 80).fieldOf("alley_max").forGetter(Layout::alleyMax),
                Codec.intRange(4, 60).fieldOf("road_lamp").forGetter(Layout::roadLamp)).apply(i, Layout::new));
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

    /** The small things: window lintels, shutters, balcony and pier decks, odds and ends on roofs and quays. */
    public record Detail(BlockState beam, BlockState shutter, BlockState deck, List<BlockState> clutter,
                         List<BlockState> cargo) {
        public static final Codec<Detail> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("beam").forGetter(Detail::beam),
                BlockState.CODEC.fieldOf("shutter").forGetter(Detail::shutter),
                BlockState.CODEC.fieldOf("deck").forGetter(Detail::deck),
                BlockState.CODEC.listOf().fieldOf("clutter").forGetter(Detail::clutter),
                BlockState.CODEC.listOf().fieldOf("cargo").forGetter(Detail::cargo)).apply(i, Detail::new));
    }

    /** The terrace walls: faced in {@code face} with {@code accent} mixed in ({@code accent_share} of the blocks), a
     *  light {@code cap} along the top, and a buttress ({@code buttress_top} on top) every {@code buttress_min} to
     *  {@code buttress_max} blocks along the foot of any wall at least three high. */
    public record Terrace(BlockState face, BlockState accent, float accentShare, BlockState cap, BlockState buttressTop,
                          int buttressMin, int buttressMax) {
        public static final Codec<Terrace> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("face").forGetter(Terrace::face),
                BlockState.CODEC.fieldOf("accent").forGetter(Terrace::accent),
                Codec.floatRange(0, 1).fieldOf("accent_share").forGetter(Terrace::accentShare),
                BlockState.CODEC.fieldOf("cap").forGetter(Terrace::cap),
                BlockState.CODEC.fieldOf("buttress_top").forGetter(Terrace::buttressTop),
                Codec.intRange(2, 40).fieldOf("buttress_min").forGetter(Terrace::buttressMin),
                Codec.intRange(2, 40).fieldOf("buttress_max").forGetter(Terrace::buttressMax)).apply(i, Terrace::new));
    }

    public record Config(Layout layout, Palette palette, Detail detail, Terrace terrace) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Layout.CODEC.fieldOf("layout").forGetter(Config::layout),
                Palette.CODEC.fieldOf("palette").forGetter(Config::palette),
                Detail.CODEC.fieldOf("detail").forGetter(Config::detail),
                Terrace.CODEC.fieldOf("terrace").forGetter(Config::terrace)).apply(i, Config::new));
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

    /** House cells CU deep (inland) by CV wide, a house of four to six a side somewhere in each; the quay road's half
     *  width; the Ralinsa's half width; the
     *  Conclave hall HALL_LEN deep, HALL_HALF half wide, HALL_H high, its front FRONT short of the crack's end; the
     *  Palanaeum's levels (LEVEL_H high, each ring LEDGE narrower than the one above, the top PIT in half size);
     *  piers every PIER_GAP, PIER_LEN out; the gardens GARDEN deep in front of the Conclave. */
    static final int CU = 7, CV = 7, STAIR = 2, ROAD = 2, HALL_LEN = 40, HALL_HALF = 17, HALL_H = 18, ALCOVE = 3, FRONT = 18,
            LEVELS = 6, LEVEL_H = 5, PIT = 15, PIER_LEN = 16, GARDEN = 16, CLEAR = 14, QUAY = 6,
            SHORE_REACH = 80, HAIRPIN = 3;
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

    /** 0 at the mouth and from the gardens on, 1 in the crack's middle: the city's wandering fades out at both ends,
     *  so the quay and the Conclave stay square. */
    static double taper(Layout l, double u) {
        double t = u / Math.max(1, front(l) - GARDEN);
        return t <= 0 || t >= 1 ? 0 : Math.sin(Math.PI * t);
    }

    /** The crack's middle line, as an offset across it: it wanders, so the city is never split down the middle. */
    static int centre(Layout l, int u) {
        double w = Math.sin(u * 0.031 + 0.7) * 0.75 + Math.sin(u * 0.083 + 2.0) * 0.25;
        return (int) Math.round(0.22 * l.width() * taper(l, u) * w);
    }

    /** The crack's half width on v's side at u blocks in: widest at the mouth, closing to nothing at its end, each side
     *  bulging and pinching on its own. */
    static double halfWidth(Layout l, double u, double v) {
        if (u < 0) {
            return l.width();
        }
        if (u >= l.length()) {
            return 0;
        }
        double side = v < 0 ? -1 : 1;
        double wobble = 1 + 0.16 * Math.sin(u * 0.047 + side * 2.1) + 0.07 * Math.sin(u * 0.15 + side * 0.7);
        double rough = l.rough() * (0.6 * Math.sin(u * 0.9 + side * 1.3) + 0.4 * Math.sin(u * 0.7 + side * 4.1));   // ribs 7-9 apart
        return Math.max(0, l.width() * Math.max(0, 1 - u / l.length()) * wobble + rough * Math.min(1, (l.length() - u) / 20.0));
    }

    /** How far up the city a point is: inland, the tiers curving back toward the sea at their ends, their edges wavy. */
    static double up(Layout l, double u, double v) {
        double k = taper(l, u) * 0.6 + 0.4;
        return u + v * v / (3.0 * l.width()) + k * (5 * Math.sin(u * 0.06 + v * 0.11) + 3 * Math.sin(v * 0.23 - u * 0.04));
    }

    static int front(Layout l) {
        return l.length() - FRONT;
    }

    private static final Map<Layout, int[][]> TIERS = new ConcurrentHashMap<>();

    /** The terraces: where each begins (in {@link #up}) and its height above the base. Each is its own depth (0.6 to
     *  1.3 {@code tier_run}) and rises its own height (one to 1.75 {@code step}, and always enough to stay above the
     *  shelves of the one below) over the one below; the last runs on to the Conclave. */
    static int[][] tiers(Layout l) {
        return TIERS.computeIfAbsent(l, k -> {
            java.util.List<int[]> out = new java.util.ArrayList<>();
            int start = 0, h = 0;
            for (int i = 0; start < front(k) - GARDEN || out.size() < 2; i++) {
                out.add(new int[] {start, h});
                start += (int) Math.round(k.tierRun() * (0.6 + 0.7 * hash(i, 1, 71)));
                h += Math.max(k.shelfRise() + 2, (int) Math.round(k.step() * (1 + 0.75 * hash(i, 2, 72))));
            }
            return out.toArray(new int[0][]);
        });
    }

    static int level(Layout l, int u, int v) {
        int[][] t = tiers(l);
        double up = up(l, u, v);
        int lvl = 0;
        while (lvl + 1 < t.length && t[lvl + 1][0] <= up) {
            lvl++;
        }
        return lvl;
    }

    /** The direct stair (canon: there is a direct way from the docks to the Conclave, TWoK 3): a narrow flight that
     *  meanders up the crack rather than running straight. */
    static boolean stair(Layout l, int u, int v) {
        return stairAt(l, u, v) != Integer.MIN_VALUE;
    }

    /** The middle line of the stair or stair alley at (u, v), or MIN_VALUE off them. */
    static int stairAt(Layout l, int u, int v) {
        int sl = stairLine(l, u);
        if (Math.abs(v - sl) <= 1) {
            return sl;
        }
        if (u < 2 || u >= front(l) - GARDEN) {
            return Integer.MIN_VALUE;
        }
        for (int[] a : alleys(l)) {
            if (Math.abs(a[0] - v) > 6) {
                continue;
            }
            int line = a[0] + a[3 + Math.min(a.length - 4, Math.floorDiv(u, a[2]))];
            int d = v - line;
            if (a[1] == 3 ? Math.abs(d) <= 1 : d == 0 || d == 1) {
                return line;
            }
        }
        return Integer.MIN_VALUE;
    }

    private static final Map<Layout, int[][]> ALLEYS = new ConcurrentHashMap<>();

    /** The stair alleys up the city beside the direct stair, every alley_min to alley_max across: each {its v, width
     *  (two or three), the length of its runs (four to seven), then each run's sideways offset}: an alley jogs a block
     *  aside between runs, never straight for long. */
    static int[][] alleys(Layout l) {
        return ALLEYS.computeIfAbsent(l, k -> {
            java.util.List<int[]> out = new java.util.ArrayList<>();
            for (int side = -1; side <= 1; side += 2) {
                int v = 0;
                for (int j = 0; ; j++) {
                    v += side * (k.alleyMin() + (int) Math.round(hash(j, side, 81) * (k.alleyMax() - k.alleyMin())));
                    if (Math.abs(v) > k.width() + 10) {
                        break;
                    }
                    int run = 4 + (int) (hash(j, side, 83) * 4), n = k.length() / run + 2;
                    int[] a = new int[4 + n];
                    a[0] = v;
                    a[1] = hash(j, side, 82) < 0.5 ? 2 : 3;
                    a[2] = run;
                    int off = 0;
                    for (int q = 0; q <= n; q++) {
                        a[3 + q] = off;
                        off = Math.max(-3, Math.min(3, off + (int) Math.floor(hash(j * 97 + q, side, 84) * 3) - 1));
                    }
                    out.add(a);
                }
            }
            return out.toArray(new int[0][]);
        });
    }

    private static final Map<Layout, double[][]> RALINSA = new ConcurrentHashMap<>();

    /** The Ralinsa's turning points (u, v): from the quay across and back up the crack in switchbacks, each leg ending
     *  near a wall of the crack, to the gardens before the Conclave. */
    static double[][] ralinsa(Layout l) {
        return RALINSA.computeIfAbsent(l, k -> {
            int legs = Math.max(2, (front(k) - GARDEN) / 26);
            double[][] pts = new double[legs + 1][];
            for (int i = 0; i <= legs; i++) {
                double u = (front(k) - GARDEN) * i / (double) legs;
                double side = i % 2 == 1 ? -1 : 1;
                double reach = Math.max(0, halfWidth(k, u, side) - 8) * (0.75 + 0.25 * hash(i, legs, 51));
                pts[i] = new double[] {u, i == 0 || i == legs ? 0 : side * reach};
            }
            return pts;
        });
    }

    /** The Ralinsa's height above the base at (u, v), or -1 off it. */
    static int road(Layout l, int u, int v) {
        double[] r = roadAt(l, u, v);
        return r == null ? -1 : (int) r[0];
    }

    /** The Ralinsa at (u, v): {height above the base, distance from its middle, distance along it}, or null off it. It
     *  rises evenly along its length from the quay to the Conclave's floor, cut into the terraces or on its own walls,
     *  and turns on level hairpin landings (2 HAIRPIN + 1 square). */
    static double[] roadAt(Layout l, int u, int v) {
        double[][] p = ralinsa(l);
        double[] cum = new double[p.length];
        double total = 0;
        for (int i = 0; i + 1 < p.length; i++) {
            cum[i] = total;
            total += Math.hypot(p[i + 1][0] - p[i][0], p[i + 1][1] - p[i][1]);
        }
        cum[p.length - 1] = total;
        int hf = hallFloor(l);
        for (int i = 1; i + 1 < p.length; i++) {
            int du = (int) Math.abs(u - Math.round(p[i][0])), dv = (int) Math.abs(v - Math.round(p[i][1]));
            if (du <= HAIRPIN && dv <= HAIRPIN) {
                return new double[] {Math.round(hf * cum[i] / total), Math.max(du, dv) == HAIRPIN ? ROAD : 0, cum[i]};
            }
        }
        double best = 1e9, at = 0;
        for (int i = 0; i + 1 < p.length; i++) {
            double du = p[i + 1][0] - p[i][0], dv = p[i + 1][1] - p[i][1], len = Math.hypot(du, dv);
            double t = Math.max(0, Math.min(1, ((u - p[i][0]) * du + (v - p[i][1]) * dv) / (len * len)));
            double d = Math.hypot(u - p[i][0] - t * du, v - p[i][1] - t * dv);
            if (d < best) {
                best = d;
                at = cum[i] + t * len;
            }
        }
        if (best > ROAD) {
            return null;
        }
        return new double[] {Math.round(hf * at / total), best, at};
    }

    /** The point s blocks along the polyline p. */
    private static double[] along(double[][] p, double s) {
        for (int i = 0; i + 1 < p.length; i++) {
            double du = p[i + 1][0] - p[i][0], dv = p[i + 1][1] - p[i][1], len = Math.hypot(du, dv);
            if (s <= len || i + 2 == p.length) {
                double t = Math.min(1, s / len);
                return new double[] {p[i][0] + t * du, p[i][1] + t * dv};
            }
            s -= len;
        }
        return p[p.length - 1];
    }

    static boolean nearRoad(Layout l, int u, int v, int margin) {
        for (int du = -margin; du <= margin; du += margin) {
            for (int dv = -margin; dv <= margin; dv += margin) {
                if (road(l, u + du, v + dv) >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final Map<Layout, int[][][]> SHELVES = new ConcurrentHashMap<>();

    /** Each terrace's shelves across the crack: {v where it starts, its height over the terrace}, from the far left on.
     *  Widths from {@code shelf_min} to {@code shelf_max}; each shelf one to {@code shelf_rise} off its neighbour. The
     *  last terrace (the gardens before the Conclave) stays level. */
    static int[][][] shelves(Layout l) {
        return SHELVES.computeIfAbsent(l, k -> {
            int n = tiers(k).length;
            int[][][] out = new int[n][][];
            for (int i = 0; i < n; i++) {
                java.util.List<int[]> s = new java.util.ArrayList<>();
                int v = -k.width() - 40, off = 0;
                for (int j = 0; v < k.width() + 40; j++) {
                    s.add(new int[] {v, i + 1 == n ? 0 : off});
                    v += k.shelfMin() + (int) Math.round(hash(i, j, 73) * (k.shelfMax() - k.shelfMin()));
                    if (k.shelfRise() > 0) {
                        off = (off + 1 + (int) (hash(i, j, 74) * k.shelfRise())) % (k.shelfRise() + 1);
                    }
                }
                out[i] = s.toArray(new int[0][]);
            }
            return out;
        });
    }

    /** The shelf height at v on terrace lvl; the shelf edges kink (never straight for more than a few blocks). */
    static int shelf(Layout l, int lvl, int u, int v) {
        int[][] s = shelves(l)[lvl];
        double w = v + 2.2 * Math.sin(u * 0.45 + lvl * 1.7) + 1.3 * Math.sin(u * 1.1 + lvl);
        int h = s[0][1];
        for (int[] e : s) {
            if (e[0] > w) {
                break;
            }
            h = e[1];
        }
        return h;
    }

    /** The middle of the direct stair at u. */
    static int stairLine(Layout l, int u) {
        return (int) Math.round(6 * Math.sin(u * 0.06) * taper(l, u));
    }

    /** The terrace's ground at (u, v): its tier and its shelf (the stair takes its middle's shelf, so it stays level
     *  across). */
    static int ground(Layout l, int u, int v) {
        int lvl = level(l, u, v);
        int sa = stairAt(l, u, v);
        return tiers(l)[lvl][1] + shelf(l, lvl, u, sa != Integer.MIN_VALUE ? sa : v);
    }

    /** The walking surface above the base: tier levels and shelves, the stair street climbing to the next tier in
     *  steps. */
    static int top(Layout l, int u, int v) {
        int[][] t = tiers(l);
        int lvl = level(l, u, v), h = ground(l, u, v);
        if (lvl + 1 < t.length && stair(l, u, v)) {
            for (int k = 1; k <= 12; k++) {
                if (level(l, u + k, v) > lvl) {
                    int next = ground(l, u + k, v);
                    h = Math.max(h, next - k + 1);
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
        double cu = (u - len * 0.6) / (len * 0.75 + 20), cv = v / (w + 40);
        double th = Math.atan2(cv, cu);
        double lobes = 1 + 0.12 * Math.sin(3 * th + 1) + 0.07 * Math.sin(7 * th + 0.4) + 0.04 * Math.sin(13 * th);
        double e = 1 - Math.hypot(cu, cv) / lobes;
        if (e <= 0) {
            return 0;
        }
        double dc;
        if (u < 0) {
            dc = Math.abs(v) - w;
        } else if (u <= len) {
            dc = (Math.abs(v) - halfWidth(l, u, v)) * 0.9;
        } else {
            dc = Math.hypot(u - len, v);
        }
        if (dc <= 0) {
            return 0;
        }
        double h = 8 + city(l, u) + Math.min(dc, 30) * 1.6 + Math.max(0, u) * 0.12
                + 4 * Math.sin(u * 0.13 + v * 0.07) + 3 * Math.sin(v * 0.21 - u * 0.05)
                + 6 * Math.sin(u * 0.041 - v * 0.057) * Math.sin(v * 0.033 + u * 0.019) + 2.5 * (hash(u >> 2, v >> 2, 41) - 0.5);
        // rounded off on every side: foothills that swell into the massif over its outer half, not a cut edge
        double t = Math.min(1, e / 0.5);
        double envelope = t * t * (3 - 2 * t);
        double ridge = 0.72 + 0.28 * (0.5 + 0.5 * Math.sin(u * 0.045 + 0.8) * Math.cos(v * 0.06 - 0.3));
        h = Math.min(h, l.peak() * ridge) * envelope + 3 * envelope * Math.sin(u * 0.19 - v * 0.11);
        return Math.max(0, (int) Math.round(h));
    }

    /** How high the city stands at u, on its middle line (the hall floor past the Conclave's front): the mountain
     *  beside it always rises higher. */
    static int city(Layout l, int u) {
        if (u <= 0) {
            return 0;
        }
        if (u >= front(l)) {
            return hallFloor(l);
        }
        return tiers(l)[level(l, u, 0)][1];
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
        if (u >= 0 && Math.abs(v) <= halfWidth(l, u, v)) {
            return Kind.CITY;
        }
        return mountain(l, u, v) > 0 ? Kind.MOUNTAIN : Kind.OUTSIDE;
    }

    /** The floor of the Conclave and of the terrace in front of it. */
    static int hallFloor(Layout l) {
        return top(l, front(l) - 1, 0);
    }

    /** House (i, j) of the cell grid (cells CU by CV): its corner (u0, v0) and size (su deep, sv wide), four to six
     *  each way, set anywhere in its cell, so the houses never line up in rows. */
    static int[] rect(int i, int j) {
        int su = 4 + (int) (hash(i, j, 61) * 3), sv = 4 + (int) (hash(i, j, 62) * 3);
        su = Math.min(su, CU - 1);
        sv = Math.min(sv, CV);
        int u0 = i * CU + 1 + (int) (hash(i, j, 63) * (CU - su)), v0 = j * CV + (int) (hash(i, j, 64) * (CV - sv + 1));   // a lane before every door
        return new int[] {u0, v0, su, sv};
    }

    static int houseFloor(Layout l, int[] r) {
        return top(l, r[0] + r[2] / 2, r[1] + r[3] / 2);
    }

    /** Whether cell (i, j) has a house: wholly inside the crack, on one tier, clear of the Ralinsa, the stair, the
     *  hospital and the gardens. */
    static boolean lot(Layout l, int i, int j) {
        int[] r = rect(i, j);
        int u0 = r[0], v0 = r[1], u1 = u0 + r[2] - 1, v1 = v0 + r[3] - 1;
        if (u0 < 2 || u1 >= front(l) - GARDEN || hash(i, j, 4) < 0.06) {
            return false;
        }
        int[][] pts = {{u0, v0}, {u1, v0}, {u0, v1}, {u1, v1}, {(u0 + u1) / 2, (v0 + v1) / 2}};
        for (int[] p : pts) {
            if (Math.abs(p[1]) > halfWidth(l, p[0], p[1]) - 2 || stair(l, p[0], p[1]) || nearRoad(l, p[0], p[1], 2)) {
                return false;
            }
        }
        for (int v = v0 - 1; v <= v1 + 1; v++) {
            if (stair(l, u0, v) || stair(l, u1, v)) {
                return false;
            }
        }
        int t = top(l, (u0 + u1) / 2, (v0 + v1) / 2);
        for (int[] p : pts) {
            if (Math.abs(top(l, p[0], p[1]) - t) > l.step() + l.shelfRise()) {
                return false;                                                    // at most one terrace step under it
            }
        }
        if (u1 >= HOSP_U - 1 && u0 <= HOSP_U + HOSP_DEEP && v1 >= HOSP_V - 1 && v0 <= HOSP_V + HOSP_WIDE) {
            return false;
        }
        return true;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        Layout l = ctx.config().layout();
        Palette c = ctx.config().palette();
        Terrace tr = ctx.config().terrace();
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
                v -= centre(l, u);                                               // the crack's wandering middle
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
                            int d = offshore(level, m, f, c, ctx.config().detail(), sea, x, z);
                            if (d > 0) {
                                any |= harbour(level, m, c, ctx.config().detail(), l, x, z, v, d, ground, floor);
                            }
                        } else if (u < -QUAY && Math.abs(v) > STAIR) {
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
                        // the crack's walls notched in ledges, up to rough + 1 deep, above the city's ground
                        double into = u >= 0 && u <= l.length() ? Math.abs(v) - halfWidth(l, u, v) : 99;
                        int sideSalt = v < 0 ? 0 : 1;
                        for (int y = floor - 1; y < h; y++) {
                            boolean notch = into <= l.rough() + 1 && y > base + city(l, u) + 4 && y < h - 3
                                    && hash(Math.floorDiv(y, 3), Math.floorDiv(u, 4), 77 + sideSalt) < 0.22
                                    && into <= 1 + 2 * hash(Math.floorDiv(y, 3), Math.floorDiv(u, 4), 79);
                            level.setBlock(m.set(x, y, z), notch ? Blocks.AIR.defaultBlockState() : rockAt(c, x, y, z, base, h), 2);
                        }
                        any = true;
                    }
                    case CITY -> {
                        if (hospital(u, v)) {
                            hospitalColumn(level, m, c, f, x, z, u - HOSP_U, v - HOSP_V, floor, base + top(l, HOSP_U, HOSP_V));
                            any = true;
                            continue;
                        }
                        int r = road(l, u, v);
                        if (r >= 0) {                                            // the Ralinsa, on its own walls
                            int t = base + r;
                            fill(level, m, x, z, floor, t, c.trim());
                            clear(level, m, x, z, t, Math.max(ground, t) + CLEAR + 40);
                            level.setBlock(m.set(x, t - 1, z), c.floor(), 2);
                            for (Direction dir : Direction.Plane.HORIZONTAL) {        // a step up where the road rises
                                int nu = u + dir.getStepX() * f.ix() + dir.getStepZ() * f.iz();
                                int nv = v - dir.getStepX() * f.iz() + dir.getStepZ() * f.ix();
                                if (road(l, nu, nv) == r + 1) {
                                    level.setBlock(m.set(x, t, z), stairs(Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState(), dir), 2);
                                    break;
                                }
                            }
                            double[] ri = roadAt(l, u, v);
                            if (ri[1] >= ROAD - 0.7) {                           // a parapet where the road stands over a drop
                                boolean drop = false;
                                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                                    if (road(l, u + d[0], v + d[1]) < 0 && top(l, u + d[0], v + d[1]) < r - 1
                                            && Math.abs(v + d[1]) <= halfWidth(l, u + d[0], v + d[1])) {
                                        drop = true;
                                    }
                                }
                                if (drop) {
                                    level.setBlock(m.set(x, t, z), c.rail(), 2);
                                    if (Math.floorMod((int) ri[2], l.roadLamp()) == 0) {
                                        level.setBlock(m.set(x, t + 1, z), c.lamp(), 2);
                                    }
                                }
                            }
                            any = true;
                            continue;
                        }
                        int tt = top(l, u, v), t = base + tt;
                        fill(level, m, x, z, floor, t, c.rock());
                        clear(level, m, x, z, t, Math.max(ground, t) + CLEAR + 40);
                        overhang(level, m, c, l, x, z, u, v, t, base);
                        int low = Math.min(Math.min(top(l, u + 1, v), top(l, u - 1, v)), Math.min(top(l, u, v + 1), top(l, u, v - 1)));
                        if (low < tt) {                                          // a retaining wall's face, capped
                            for (int y = base + low - 1; y < t - 1; y++) {
                                level.setBlock(m.set(x, y, z), hash(x * 31 + y, z, 78) < tr.accentShare() ? tr.accent() : tr.face(), 2);
                            }
                            level.setBlock(m.set(x, t - 1, z), tr.cap(), 2);
                        } else {
                            level.setBlock(m.set(x, t - 1, z), c.street(), 2);
                        }
                        any = true;
                        if (!stair(l, u, v) && u < front(l) - GARDEN && !houseAt(l, u, v)) {
                            buttress(level, m, tr, f, l, x, z, u, v, tt, base);
                        }
                        if (stair(l, u, v)) {
                            if (top(l, u + 1, v) > top(l, u, v)) {
                                level.setBlock(m.set(x, t, z), stairs(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), f.inland()), 2);
                            }
                            continue;
                        }
                        if (u >= front(l) - GARDEN) {
                            garden(level, m, c, x, z, v, t);
                            continue;
                        }
                        int i = Math.floorDiv(u, CU), j = Math.floorDiv(v, CV);
                        int[] rc = rect(i, j);
                        int hu = u - rc[0], hv = v - rc[1];
                        int i2 = Math.floorDiv(u + 1, CU);
                        int[] next = rect(i2, j);
                        if (hu >= 0 && hu < rc[2] && hv >= 0 && hv < rc[3] && lot(l, i, j)) {
                            int hf = base + houseFloor(l, rc);                   // on a footing of its own, over a terrace edge too
                            fill(level, m, x, z, t, hf, c.trim());
                            clear(level, m, x, z, hf, t + 1);
                            house(level, m, c, ctx.config().detail(), f, x, z, hu, hv, rc[2], rc[3], hf, i, j);
                        } else if (u + 1 == next[0] && v == next[1] + next[3] / 2 && lot(l, i2, j) && doorBell(i2, j)) {
                            t = Math.max(t, base + houseFloor(l, next));
                            // a beam out over the next house's door, a bell under it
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

    /** Whether (u, v) is inside a house. */
    static boolean houseAt(Layout l, int u, int v) {
        int i = Math.floorDiv(u, CU), j = Math.floorDiv(v, CV);
        int[] r = rect(i, j);
        return u - r[0] >= 0 && u - r[0] < r[2] && v - r[1] >= 0 && v - r[1] < r[3] && lot(l, i, j);
    }

    /** A buttress against the terrace wall beside (u, v), if one stands here: where a neighbour rises three or more
     *  over this column (and is not a house, the stair or the Ralinsa), one every buttress_min to buttress_max blocks
     *  along the wall's foot, its spacing the terrace's own. */
    private static void buttress(WorldGenLevel level, BlockPos.MutableBlockPos m, Terrace tr, Frame f, Layout l, int x, int z,
                                 int u, int v, int tt, int base) {
        int lvl = level(l, u, v);
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            int du = dir.getStepX() * f.ix() + dir.getStepZ() * f.iz(), dv = -dir.getStepX() * f.iz() + dir.getStepZ() * f.ix();
            int nu = u + du, nv = v + dv, tn = top(l, nu, nv);
            if (tn - tt < 3 || stair(l, nu, nv) || road(l, nu, nv) >= 0 || houseAt(l, nu, nv) || Math.abs(nv) > halfWidth(l, nu, nv)) {
                continue;
            }
            int salt = du != 0 ? 0 : 1, s = du != 0 ? v : u;
            int p = tr.buttressMin() + (int) (hash(lvl, salt, 75) * (Math.max(0, tr.buttressMax() - tr.buttressMin()) + 1));
            if (Math.floorMod(s + (int) (hash(lvl, salt, 76) * p), p) != 0) {
                continue;
            }
            for (int y = base + tt; y < base + tn - 2; y++) {
                level.setBlock(m.set(x, y, z), tr.face(), 2);
            }
            BlockState top = tr.buttressTop().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                    ? tr.buttressTop().setValue(BlockStateProperties.HORIZONTAL_FACING, dir) : tr.buttressTop();
            level.setBlock(m.set(x, base + tn - 2, z), top, 2);
            return;
        }
    }

    /** The crack's walls lean in over the city here and there, high up: up to {@code rough} blocks of overhang, never
     *  lower than 16 over the street. */
    private static void overhang(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Layout l, int x, int z, int u, int v,
                                 int t, int base) {
        if (l.rough() <= 0 || u < 0 || u > l.length()) {
            return;
        }
        double hw = halfWidth(l, u, v), gap = hw - Math.abs(v);
        if (gap >= l.rough()) {
            return;
        }
        int side = v < 0 ? -1 : 1;
        int mh = base + mountain(l, u, (int) Math.round(side * (hw + 2)));
        for (int y = t + 16; y < mh - 2; y++) {
            double bulge = l.rough() * (0.5 + 0.5 * Math.sin(y * 0.7 + u * 0.9 + side)) * Math.min(1, (y - t - 16) / 6.0);
            if (gap < bulge) {
                level.setBlock(m.set(x, y, z), rockAt(c, x, y, z, base, mh), 2);
            }
        }
    }

    private static BlockState rockAt(Palette c, int x, int y, int z, int base, int h) {
        if (y == h - 1 && h - base > 60) {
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

    /** A Kharbranthian house (canon, TWoK 3: blocky, of daub, square windows, painted bright, red and orange most,
     *  sometimes blue or yellow; people hang bells near their homes). Ours, built per column from the house's own dice:
     *  one to four storeys of three blocks; a plain block, or upper storeys stepped back to leave a roof terrace (behind
     *  a daub parapet, or a wooden balcony rail), or an arcaded porch under the first floor, or a narrow tower with an
     *  open loggia on top; windows glazed, open, or shuttered, some with wooden lintels; a stone plinth on some; doors
     *  facing down the crack, and onto each roof terrace; odds and ends on the roofs; a few are belfries. */
    private static void house(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Frame f, int x, int z,
                              int hu, int hv, int su, int sv, int floor, int i, int j) {
        double hs = hash(i, j, 5), st = hash(i, j, 9);
        boolean belfry = belfry(i, j);
        int style = belfry ? 0 : st < 0.3 ? 0 : st < 0.55 ? 1 : st < 0.75 ? 2 : st < 0.88 ? 3 : 4;   // block, stepped, balcony, arcade, tower
        if (style == 4 && (su > 5 || sv > 5)) {
            style = 1;
        }
        int n = style == 4 ? 3 + (hs < 0.5 ? 1 : 0) : style == 0 ? (hs < 0.3 ? 1 : hs < 0.8 ? 2 : 3) : 2 + (hs < 0.4 ? 1 : 0);
        int sideCut = hash(i, j, 10) < 0.5 ? -1 : 1;                             // which side a stepped house also steps back on
        BlockState daub = c.daub().get((int) (hash(i, j, 6) * c.daub().size()));
        int windowKind = (int) (hash(i, j, 11) * 3);                             // glazed, open, shuttered
        boolean lintels = hash(i, j, 12) < 0.5, plinth = hash(i, j, 13) < 0.35;
        // each storey's footprint: insets from the front, the low side and the high side
        int[][] r = new int[n][];
        for (int k = 0; k < n; k++) {
            int fr = 0, lo = 0, hi = 0;
            if (style == 1) {
                fr = Math.min(k * 2, su - 3);
                if (sideCut < 0) lo = Math.min(k, sv - 3); else hi = Math.min(k, sv - 3);
            } else if (style == 2 && k >= 1) {
                fr = 1;
            } else if (style == 3 && k == 0) {
                fr = 1;
            }
            r[k] = new int[] {fr, lo, hi};
        }
        int top = -1;
        for (int k = 0; k < n; k++) {
            if (inside(r[k], hu, hv, su, sv)) {
                top = k;
            }
        }
        level.setBlock(m.set(x, floor - 1, z), c.floor(), 2);
        if (top < 0) {
            return;
        }
        for (int k = 0; k <= top; k++) {
            int y0 = floor + k * 3;
            if (!inside(r[k], hu, hv, su, sv)) {                                 // under the arcade: posts, open between
                boolean post = hv == 0 || hv == sv - 1 || hv % 2 == 0;
                for (int y = y0; y < y0 + 3; y++) {
                    level.setBlock(m.set(x, y, z), post ? (y == y0 + 2 ? daub : c.trim()) : y == y0 + 2 ? daub : Blocks.AIR.defaultBlockState(), 2);
                }
                continue;
            }
            if (k > 0) {
                level.setBlock(m.set(x, y0 - 1, z), perimeter(r[k], hu, hv, su, sv) ? daub : c.floor(), 2);
            }
            if (!perimeter(r[k], hu, hv, su, sv)) {
                continue;
            }
            int fu = r[k][0], lo = r[k][1], hi = sv - 1 - r[k][2];
            boolean front = hu == fu, back = hu == su - 1, side = hv == lo || hv == hi, corner = (front || back) && side;
            int mid = (lo + hi) / 2;
            boolean loggia = style == 4 && k == n - 1;
            boolean terraceDoor = k > 0 && r[k][0] > r[k - 1][0];
            for (int y = y0; y < y0 + 3; y++) {
                int row = y - y0;
                BlockState b = daub;
                if (loggia && !corner) {
                    b = row == 2 ? daub : Blocks.AIR.defaultBlockState();
                } else if (front && hv == mid && row < 2 && (k == 0 || terraceDoor)) {
                    b = door(c, f, row == 0);
                } else if (!corner && row == 1 && (side ? (hu - fu) % 2 == 1 : (hv - lo) % 2 == (sv + i) % 2) && !(front && Math.abs(hv - mid) < 1)) {
                    b = window(c, dt, f, side, windowKind);
                } else if (!corner && row == 2 && lintels && (side ? (hu - fu) % 2 == 1 : (hv - lo) % 2 == (sv + i) % 2)) {
                    b = dt.beam();
                } else if (row == 0 && k == 0 && plinth) {
                    b = c.trim();
                }
                level.setBlock(m.set(x, y, z), b, 2);
            }
        }
        int roof = floor + (top + 1) * 3;
        boolean edge = perimeter(r[top], hu, hv, su, sv);
        boolean terrace = top < n - 1;
        level.setBlock(m.set(x, roof, z), terrace && style == 2 ? dt.deck() : daub, 2);
        int rw = sv - r[top][1] - r[top][2], rd = su - r[top][0];
        if (edge && !belfry && (terrace || rw >= 5 && rd >= 5)) {
            level.setBlock(m.set(x, roof + 1, z), terrace && style == 2 ? c.rail() : daub, 2);
        } else if (!edge && !belfry && hash(x, z, 14) < 0.06 && !dt.clutter().isEmpty()) {
            level.setBlock(m.set(x, roof + 1, z), dt.clutter().get((int) (hash(x, z, 15) * dt.clutter().size())), 2);
        }
        if (belfry) {
            int b = roof + 1;
            boolean corner = (hu == 0 || hu == su - 1) && (hv == 0 || hv == sv - 1), wall = hu == 0 || hu == su - 1 || hv == 0 || hv == sv - 1;
            for (int y = b; y < b + 4 && corner; y++) {
                level.setBlock(m.set(x, y, z), c.trim(), 2);
            }
            if (wall && !corner) {
                level.setBlock(m.set(x, b + 3, z), c.trim(), 2);                  // the arch heads
            }
            level.setBlock(m.set(x, b + 4, z), daub, 2);
            if (hu == su / 2 && hv == sv / 2) {
                level.setBlock(m.set(x, b + 2, z), Blocks.BELL.defaultBlockState()
                        .setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING).setValue(BellBlock.FACING, f.inland()), 2);
                level.setBlock(m.set(x, b + 3, z), c.trim(), 2);
            }
        }
    }

    private static boolean inside(int[] r, int hu, int hv, int su, int sv) {
        return hu >= r[0] && hv >= r[1] && hv <= sv - 1 - r[2] && hu <= su - 1;
    }

    private static boolean perimeter(int[] r, int hu, int hv, int su, int sv) {
        return hu == r[0] || hu == su - 1 || hv == r[1] || hv == sv - 1 - r[2];
    }

    private static BlockState door(Palette c, Frame f, boolean lower) {
        BlockState d = c.door();
        if (d.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            d = d.setValue(BlockStateProperties.HORIZONTAL_FACING, f.inland());
        }
        if (d.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            d = d.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, lower ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER);
        }
        return d;
    }

    /** A square window: a pane, an open hole, or a shutter (an open trapdoor folded against one side of the hole). */
    private static BlockState window(Palette c, Detail dt, Frame f, boolean side, int kind) {
        boolean alongX = side == (f.ix() != 0);
        if (kind == 1) {
            return Blocks.AIR.defaultBlockState();
        }
        if (kind == 2) {
            BlockState t = dt.shutter();
            if (t.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                t = t.setValue(BlockStateProperties.HORIZONTAL_FACING, alongX ? Direction.NORTH : Direction.EAST);
            }
            if (t.hasProperty(BlockStateProperties.OPEN)) {
                t = t.setValue(BlockStateProperties.OPEN, true);
            }
            return t;
        }
        BlockState w = c.window();
        if (w.hasProperty(BlockStateProperties.NORTH)) {
            w = alongX ? w.setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true)
                    : w.setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.SOUTH, true);
        }
        return w;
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

    /** How far out from dry land open water at (x, z) lies, looking inland up to a pier's length (read from the world,
     *  never more than a chunk away), or -1 if no land is that near. */
    static int offshore(WorldGenLevel level, BlockPos.MutableBlockPos m, Frame f, Palette c, Detail dt, int sea, int x, int z) {
        for (int k = 1; k <= PIER_LEN; k++) {
            BlockState b = level.getBlockState(m.set(x + k * f.ix(), sea - 1, z + k * f.iz()));
            // land is ground standing at sea level: not water, and not the harbour's own wharf and piers
            if (b.getFluidState().isEmpty() && !b.isAir() && !b.is(c.trim().getBlock()) && !b.is(c.pier().getBlock())
                    && !b.is(dt.deck().getBlock()) && !b.is(c.street().getBlock())) {
                return k;
            }
        }
        return -1;
    }

    private static final Map<Layout, int[][]> PIERS = new ConcurrentHashMap<>();

    /** The harbour's piers along the shore, each {v0, width, length, kind}: gaps, widths (two to four), lengths and
     *  kinds all differ; kinds are a wooden pier on posts, one with a T-shaped head, one with an L-shaped head, and a
     *  stone mole. No boats (Aaron: the dock and harbour only). */
    static int[][] piers(Layout l) {
        return PIERS.computeIfAbsent(l, k -> {
            java.util.List<int[]> out = new java.util.ArrayList<>();
            int v = -k.width() + 4;
            for (int i = 0; v < k.width() - 4; i++) {
                int w = 2 + (int) (hash(i, 3, 81) * 3), len = 7 + (int) (hash(i, 4, 82) * (PIER_LEN - 7));
                int kind = (int) (hash(i, 5, 83) * 4);
                if (Math.abs(v + w / 2) > STAIR + 2 || hash(i, 7, 85) < 0.7) {
                    out.add(new int[] {v, w, len, kind});
                }
                v += w + 9 + (int) (hash(i, 8, 86) * 16);
            }
            return out.toArray(new int[0][]);
        });
    }

    /** The harbour platform's depth out from the shore at v: a stone wharf whose edge juts and recedes. */
    static int wharf(int v) {
        return 2 + (int) (hash(Math.floorDiv(v, 11), 0, 87) * 6);
    }

    /** The harbour (canon, TWoK 3: a natural harbour; its docks are free to every ship): a stone wharf along the shore
     *  with cargo on it, and piers of different kinds and sizes out from it. */
    private static boolean harbour(WorldGenLevel level, BlockPos.MutableBlockPos m, Palette c, Detail dt, Layout l, int x,
                                   int z, int v, int d, int surface, int seabed) {
        int wh = wharf(v);
        if (d <= wh) {
            for (int y = seabed - 1; y <= surface; y++) {
                level.setBlock(m.set(x, y, z), c.trim(), 2);
            }
            level.setBlock(m.set(x, surface, z), c.street(), 2);
            if (d == wh && hash(x, z, 88) < 0.5) {
                level.setBlock(m.set(x, surface + 1, z), c.rail(), 2);              // bollards and a low wall at the edge
            } else if (d < wh && hash(x, z, 89) < 0.06 && !dt.cargo().isEmpty()) {
                level.setBlock(m.set(x, surface + 1, z), dt.cargo().get((int) (hash(x, z, 90) * dt.cargo().size())), 2);
            }
            return true;
        }
        for (int[] p : piers(l)) {
            int v0 = p[0], w = p[1], end = wh + p[2], kind = p[3];
            int out = d - wh;
            boolean onPier = v >= v0 && v < v0 + w && d <= end;
            boolean head = d > end - 3 && d <= end && (kind == 1 ? v >= v0 - 3 && v < v0 + w + 3
                    : kind == 2 && v >= v0 && v < v0 + w + 5);
            if (onPier || head) {
                if (kind == 3) {                                                 // a stone mole
                    for (int y = seabed - 1; y <= surface; y++) {
                        level.setBlock(m.set(x, y, z), c.trim(), 2);
                    }
                    level.setBlock(m.set(x, surface, z), c.street(), 2);
                    if (d == end && (v == v0 || v == v0 + w - 1)) {
                        level.setBlock(m.set(x, surface + 1, z), c.lamp(), 2);
                    }
                    return true;
                }
                boolean edgeV = v == v0 || v == v0 + w - 1 || head && !onPier;
                boolean post = edgeV && (out % 3 == 0 || d == end);
                if (post) {
                    for (int y = surface; y >= seabed - 1; y--) {
                        level.setBlock(m.set(x, y, z), c.pier(), 2);
                    }
                } else {
                    level.setBlock(m.set(x, surface, z), dt.deck(), 2);
                    if (hash(x, z, 91) < 0.05 && !dt.cargo().isEmpty()) {
                        level.setBlock(m.set(x, surface + 1, z), dt.cargo().get((int) (hash(x, z, 92) * dt.cargo().size())), 2);
                    }
                }
                return true;
            }
        }
        return false;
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
