package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;

/**
 * Kharbranth's plan (see {@link KharbranthFeature}): the pure functions that decide what each column of the city is,
 * from the layout alone, so each chunk builds its own part and tests can measure the plan without a world.
 */
public final class KharbranthPlan {
    private KharbranthPlan() {
    }

    /** Where and how big: the crack's size, the terraces (each about {@code tier_run} deep and rising about
     *  {@code step}), split across into shelves {@code shelf_min} to {@code shelf_max} wide, up to {@code shelf_rise} apart
     *  in height; the mountain's peak; how far the crack's walls bulge and notch ({@code rough}); stair alleys every
     *  {@code alley_min} to {@code alley_max} across; a lamp every {@code road_lamp} along the Ralinsa; the harbour. */
    public record Layout(int x, int z, int baseY, int width, int length, int tierRun, int step, int peak, int shelfMin,
                         int shelfMax, int shelfRise, int rough, int alleyMin, int alleyMax, int roadLamp, Port port) {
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
                Codec.intRange(4, 60).fieldOf("road_lamp").forGetter(Layout::roadLamp),
                Port.CODEC.fieldOf("harbour").forGetter(Layout::port)).apply(i, Layout::new));
    }

    /** A whole-number range, written [min, max] in data. */
    public record Range(int min, int max) {
        public static final Codec<Range> CODEC = Codec.INT.listOf().comapFlatMap(
                l -> l.size() == 2 && l.get(0) <= l.get(1) ? com.mojang.serialization.DataResult.success(new Range(l.get(0), l.get(1)))
                        : com.mojang.serialization.DataResult.error(() -> "a range is [min, max], got " + l),
                r -> java.util.List.of(r.min(), r.max()));

        /** min to max by h in [0, 1). */
        int pick(double h) {
            return min + Math.min(max - min, (int) Math.floor(h * (max - min + 1)));
        }
    }

    /** The harbour: the wharf's depth out from the quay ({@code wharf}, its edge bending every five to seven blocks);
     *  warehouses along its back ({@code store_deep} deep, {@code store_long} long); a crane every {@code crane} and
     *  steps down to the water every {@code steps} along its edge; piers {@code pier_width} wide and {@code pier_len}
     *  long, {@code pier_gap} apart; a breakwater {@code breakwater_width} wide curving round {@code breakwater_turn}
     *  degrees to a light tower {@code light} high; a bollard every {@code bollard} along every edge; cargo on
     *  {@code cargo} of the open wharf. */
    public record Port(Range wharf, Range storeDeep, Range storeLong, Range crane, Range steps, Range pierWidth, Range pierLen,
                       Range pierGap, Range breakwaterWidth, Range breakwaterTurn, Range light, int bollard, float cargo) {
        public static final Codec<Port> CODEC = RecordCodecBuilder.create(i -> i.group(
                Range.CODEC.fieldOf("wharf").forGetter(Port::wharf),
                Range.CODEC.fieldOf("store_deep").forGetter(Port::storeDeep),
                Range.CODEC.fieldOf("store_long").forGetter(Port::storeLong),
                Range.CODEC.fieldOf("crane").forGetter(Port::crane),
                Range.CODEC.fieldOf("steps").forGetter(Port::steps),
                Range.CODEC.fieldOf("pier_width").forGetter(Port::pierWidth),
                Range.CODEC.fieldOf("pier_len").forGetter(Port::pierLen),
                Range.CODEC.fieldOf("pier_gap").forGetter(Port::pierGap),
                Range.CODEC.fieldOf("breakwater_width").forGetter(Port::breakwaterWidth),
                Range.CODEC.fieldOf("breakwater_turn").forGetter(Port::breakwaterTurn),
                Range.CODEC.fieldOf("light").forGetter(Port::light),
                Codec.intRange(2, 40).fieldOf("bollard").forGetter(Port::bollard),
                Codec.floatRange(0, 1).fieldOf("cargo").forGetter(Port::cargo)).apply(i, Port::new));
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
     *  the quay QUAY deep in front of the city; the gardens GARDEN deep in front of the Conclave. */
    static final int CU = 9, CV = 9, STOREY = 4, STAIR = 2, ROAD = 2, HALL_LEN = 40, HALL_HALF = 17, HALL_H = 30, ALCOVE = 3, FORE = 8, FRAME = 6, BUTT = 2, FRONT = 18,
            LEVELS = 6, LEVEL_H = 5, PIT = 15, PAL = 2 * PIT + 5, PAL_H = 10, LIFT = 6, GARDEN = 16, CLEAR = 14, QUAY = 6,
            SHORE_REACH = 80, HAIRPIN = 3;
    static final double LEDGE = 2.5;

    static final Map<Layout, Frame> FRAMES = new ConcurrentHashMap<>();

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
        double hw = Math.max(0, l.width() * Math.max(0, 1 - u / l.length()) * wobble + rough * Math.min(1, (l.length() - u) / 20.0));
        int f = front(l);
        if (u < f) {                                                            // the forecourt cut back before the Conclave
            double t = Math.max(0, Math.min(1, (u - (f - GARDEN - 12)) / 20.0));
            hw = Math.max(hw, (HALL_HALF + FRAME + BUTT + 4) * t * t * (3 - 2 * t) + rough);
        }
        return hw;
    }

    /** How far up the city a point is: inland, the tiers curving back toward the sea at their ends, their edges wavy. */
    static double up(Layout l, double u, double v) {
        double k = taper(l, u) * 0.4 + 0.6;
        return u + v * v / (3.0 * l.width()) + k * (5 * Math.sin(u * 0.06 + v * 0.11) + 3 * Math.sin(v * 0.23 - u * 0.04));
    }

    /** The Veil's colonnade (ours; canon gives the Conclave a pillared hall behind its entrance, TWoK 7): two rows of
     *  2x2 pillars, VEIL_ROW in from each side wall, every VEIL_EVERY along the hall, clear of the front and back walls.
     *  2 = the shaft, 1 = the ring round it that only the foot and the head fill, 0 = open floor. */
    static final int VEIL_ROW = 5, VEIL_EVERY = 8;

    public static int veilPillar(int du, int v) {
        if (du < 4 || du > HALL_LEN - 4) {
            return 0;
        }
        int a = HALL_HALF - VEIL_ROW - Math.abs(v), b = Math.floorMod(du, VEIL_EVERY) - VEIL_EVERY / 2;  // shaft: a,b in {0,1}
        if (a >= 0 && a <= 1 && b >= 0 && b <= 1) {
            return 2;
        }
        return a >= -1 && a <= 2 && b >= -1 && b <= 2 ? 1 : 0;
    }

    static int front(Layout l) {
        return l.length() - FRONT;
    }

    static final Map<Layout, int[][]> TIERS = new ConcurrentHashMap<>();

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

    /** The direct stair (ours: canon's direct way from the docks to the Conclave, TWoK 3, is a street for rickshaws; the
     *  Ralinsa is that street here, and this stair a shortcut for walkers): a narrow flight that
     *  meanders up the crack rather than running straight. */
    static boolean stair(Layout l, int u, int v) {
        return stairAt(l, u, v) != Integer.MIN_VALUE;
    }

    /** The middle line of the stair or stair alley at (u, v), or MIN_VALUE off them. */
    static int stairAt(Layout l, int u, int v) {
        if (u >= front(l) - GARDEN - 24 && u < front(l) - GARDEN && Math.abs(v) <= 4) {
            return 0;                                                            // the grand stair, nine wide, up the last tiers
        }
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

    static final Map<Layout, int[][]> ALLEYS = new ConcurrentHashMap<>();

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
                        off = Math.max(-1, Math.min(1, off + (int) Math.floor(hash(j * 97 + q, side, 84) * 3) - 1));
                    }
                    out.add(a);
                }
            }
            return out.toArray(new int[0][]);
        });
    }

    static final Map<Layout, double[][]> RALINSA = new ConcurrentHashMap<>();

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
                pts[i] = new double[] {u, i == 0 ? 0 : i == legs ? side * 12 : side * reach};   // ends beside the grand stair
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

    static final Map<Layout, int[][][]> SHELVES = new ConcurrentHashMap<>();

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
        // ridgelines running down the slopes (ridged noise round the massif, wavering), standing 15-25 over the mean
        double r = Math.hypot(cu, cv);
        double rn = 1 - Math.abs(Math.sin(th * 5 + 1.3 * Math.sin(r * 9 + th * 2)));
        double ridgeline = (15 + 10 * hash((int) Math.floor(th * 5 / Math.PI + 10), 0, 43)) * rn * rn * rn - 5;
        // two or three gullies down the outer slopes, never toward the harbour
        double gully = 0;
        int ng = 2 + (hash(l.x(), l.z(), 44) < 0.5 ? 1 : 0);
        for (int g = 0; g < ng; g++) {
            double ga = -Math.PI * 0.55 + (g + 0.3 + 0.4 * hash(g, l.x(), 45)) * (Math.PI * 1.1 / ng);   // round the back
            double d = Math.abs(Math.atan2(Math.sin(th - ga), Math.cos(th - ga)));
            if (d < 0.12) {
                gully = Math.max(gully, 12 * (1 - d / 0.12) * (1 - d / 0.12) * Math.sin(Math.PI * Math.min(1, e / 0.8)));
            }
        }
        // rounded off on every side: foothills that swell into the massif over its outer half, not a cut edge
        double t = Math.min(1, e / 0.5);
        double envelope = t * t * (3 - 2 * t);
        double ridge = 0.72 + 0.28 * (0.5 + 0.5 * Math.sin(u * 0.045 + 0.8) * Math.cos(v * 0.06 - 0.3));
        h = Math.min(h, l.peak() * ridge) + ridgeline * Math.min(1, dc / 12.0) - gully;
        h = h * envelope + 3 * envelope * Math.sin(u * 0.19 - v * 0.11);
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
        return u >= f && u <= f + HALL_LEN && (Math.abs(v) <= HALL_HALF || Math.abs(v) <= HALL_HALF + ALCOVE && u > f && u < f + HALL_LEN)
                || u >= f - FORE && u < f && Math.abs(v) <= HALL_HALF + FRAME + BUTT   // the forecourt, its frame and buttresses
                || u > f + HALL_LEN && u <= f + HALL_LEN + PAL && Math.abs(v) <= PIT + 2;   // the Palanaeum, past the Veil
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

    /** House (i, j), try a (cell i of CU along the crack, slot j across): its corner (u0, v0) and size (su deep, six
     *  to nine; sv wide, nearly the slot's width, five to nine), set anywhere in its cell behind a lane at least one wide, so
     *  the houses never line up in rows. */
    static int[] rect(Layout l, int i, int j, int a) {
        int[] sl = slots(l)[j];
        int w = sl[1] - sl[0], shrink = a / 2;                                  // later tries are smaller
        if (w < 5) {
            return null;
        }
        int su = Math.max(5, Math.min(6 + (int) (hash(i, j, 61 + a * 10) * 3), CU - 1) - shrink);
        int sv = Math.max(5, Math.min(Math.min(9, w - (hash(i, j, 62 + a * 10) < 0.7 ? 0 : 1)) - shrink, w));
        int u0 = i * CU + 1 + (int) (hash(i, j, 63 + a * 10) * (CU - su)), v0 = sl[0] + (int) (hash(i, j, 64 + a * 10) * (w - sv + 1));
        return new int[] {u0, v0, su, sv};
    }

    static final Map<Layout, int[][]> SLOTS = new ConcurrentHashMap<>();

    /** The house slots across the city, {first v, end v}, left to right: the strips between the direct stair and the
     *  stair alleys (each kept clear by its jog and a block's margin), each strip cut into slots about CV wide, so
     *  every house lines up beside an alley rather than across it. */
    static int[][] slots(Layout l) {
        return SLOTS.computeIfAbsent(l, k -> {
            java.util.List<int[]> walls = new java.util.ArrayList<>();          // {from, to} of v kept clear
            walls.add(new int[] {-7, 7});                                       // the direct stair's meander
            for (int[] a : alleys(k)) {
                walls.add(new int[] {a[0] - 2, a[0] + 2});                      // the alley and its jog
            }
            walls.add(new int[] {Integer.MIN_VALUE / 2, -k.width() - 20});
            walls.add(new int[] {k.width() + 20, Integer.MAX_VALUE / 2});
            walls.sort(java.util.Comparator.comparingInt(w -> w[0]));
            java.util.List<int[]> out = new java.util.ArrayList<>();
            for (int q = 0; q + 1 < walls.size(); q++) {
                int from = walls.get(q)[1] + 1, to = walls.get(q + 1)[0];
                int n = Math.max(1, (int) Math.round((to - from) / 7.0));
                for (int t = 0; t < n; t++) {
                    out.add(new int[] {from + (to - from) * t / n, from + (to - from) * (t + 1) / n});
                }
            }
            return out.toArray(new int[0][]);
        });
    }

    /** The slot holding v, or -1 in a gap between strips. */
    static int slotOf(Layout l, int v) {
        int[][] s = slots(l);
        int lo = 0, hi = s.length - 1;
        while (lo <= hi) {
            int m = (lo + hi) >>> 1;
            if (v < s[m][0]) {
                hi = m - 1;
            } else if (v >= s[m][1]) {
                lo = m + 1;
            } else {
                return m;
            }
        }
        return -1;
    }

    static final int[] NO_HOUSE = new int[0];
    static final Map<Layout, Map<Long, int[]>> PLOTS = new ConcurrentHashMap<>();

    /** The house of cell (i, j): the first of a few tries at a footprint (the later ones smaller) that fits by
     *  {@link #lot}, or NO_HOUSE. */
    static int[] plot(Layout l, int i, int j) {
        if (j < 0) {
            return NO_HOUSE;
        }
        return PLOTS.computeIfAbsent(l, k -> new ConcurrentHashMap<>()).computeIfAbsent(((long) i << 32) ^ (j & 0xffffffffL), key -> {
            if (hash(i, j, 4) < 0.04) {
                return NO_HOUSE;
            }
            for (int a = 0; a < 10; a++) {
                int[] r = rect(l, i, j, a);
                if (r != null && lot(l, r)) {
                    return r;
                }
            }
            return NO_HOUSE;
        });
    }

    /** A house's {floor above the base, storeys, the storey with a back door onto the terrace behind or -1}. It stands
     *  at its lane's level (its front door opens onto the lane); where the ground behind rises it is cut into the
     *  terrace and built taller, up to four storeys, so its upper floor opens onto the terrace above (stacked against
     *  the terrace face, its front hiding the wall). One to three storeys otherwise. */
    static int[] houseShape(Layout l, int[] r) {
        int u0 = r[0], v0 = r[1], u1 = u0 + r[2] - 1, v1 = v0 + r[3] - 1, mid = v0 + r[3] / 2;
        int fl = top(l, u0 - 1, mid), hi = fl;
        for (int[] p : new int[][] {{u0, v0}, {u1, v0}, {u0, v1}, {u1, v1}, {(u0 + u1) / 2, mid}}) {
            hi = Math.max(hi, top(l, p[0], p[1]));
        }
        double h = hash(u0, v0, 65);
        int n = h < 0.25 ? 1 : h < 0.7 ? 2 : 3;
        if (hi > fl) {
            n = Math.max(n, (hi - fl + STOREY - 1) / STOREY + 1);
        }
        n = Math.min(4, n);
        int behind = top(l, u1 + 1, mid) - fl, back = -1;
        for (int k = 1; k < n; k++) {
            if (Math.abs(behind - k * STOREY) <= 1) {
                back = k;
            }
        }
        return new int[] {fl, n, back, hi - fl};
    }

    /** Whether house footprint r fits: wholly inside the crack, clear of the Ralinsa, the stairs, the hospital and the
     *  gardens; its lane's ground no higher than the ground it covers and at most three storeys under its highest
     *  corner. */
    static boolean lot(Layout l, int[] r) {
        int u0 = r[0], v0 = r[1], u1 = u0 + r[2] - 1, v1 = v0 + r[3] - 1;
        if (u0 < 2 || u1 >= front(l) - GARDEN) {
            return false;
        }
        int[][] pts = {{u0, v0}, {u1, v0}, {u0, v1}, {u1, v1}, {(u0 + u1) / 2, (v0 + v1) / 2}, {u0 - 1, (v0 + v1) / 2}};
        for (int[] p : pts) {
            if (Math.abs(p[1]) > halfWidth(l, p[0], p[1]) - 1) {
                return false;
            }
        }
        for (int u = u0 - 1; u <= u1; u++) {
            for (int v = v0; v <= v1; v++) {
                if (stair(l, u, v) || road(l, u, v) >= 0) {
                    return false;
                }
            }
        }
        int fl = top(l, u0 - 1, (v0 + v1) / 2);
        for (int[] p : pts) {
            int t = top(l, p[0], p[1]);
            if (t < fl - 2 || t > fl + 3 * STOREY) {
                return false;
            }
        }
        if (u1 >= HOSP_U - 1 && u0 <= HOSP_U + HOSP_DEEP && v1 >= HOSP_V - 1 && v0 <= HOSP_V + HOSP_WIDE) {
            return false;
        }
        return true;
    }

    /** Whether (u, v) is inside a house. */
    static boolean houseAt(Layout l, int u, int v) {
        int[] r = plot(l, Math.floorDiv(u, CU), slotOf(l, v));
        return r.length > 0 && u - r[0] >= 0 && u - r[0] < r[2] && v - r[1] >= 0 && v - r[1] < r[3];
    }

    /** The Veil (canon, TWoK 7: a tall hall before the Palanaeum, dozens of balconies rented by scholars in its walls):
     *  three rows of balconies along both side walls, four wide with a pillar between. */
    static final int[] BALCONIES = {5, 13, 21};

    /** Where the Conclave's domes sit across its front (both sides: v and -v). */
    static final int[] DOMES = {0, 13};

    static boolean balcony(int du) {
        int k = Math.floorMod(du - 1, 6);
        return du > 1 && du < HALL_LEN - 1 && k >= 1 && k <= 4;
    }

    static boolean belfry(int i, int j) {
        return hash(i, j, 7) < 0.08;
    }

    /** House (i, j)'s dice for its look, with n storeys: {stepping (none; the top storey set back from the front; from
     *  a side), which side, roof (plain, terrace, room, awning, belfry), windows (glazed, open, shuttered), tall windows,
     *  timber bands, sills, plinth, pilaster rhythm (3, 4, or 0 for corners only), shade (0 the main one, 1 the next)}. */
    static int[] look(int i, int j, int n) {
        double sp = hash(i, j, 10), rk = hash(i, j, 17), rh = hash(i, j, 19);
        return new int[] {
                n < 2 ? 0 : sp < 0.45 ? 0 : sp < 0.75 ? 1 : 2,
                hash(i, j, 16) < 0.5 ? -1 : 1,
                belfry(i, j) ? 4 : rk < 0.30 ? 1 : rk < 0.45 ? 2 : rk < 0.55 ? 3 : 0,
                (int) (hash(i, j, 11) * 3),
                hash(i, j, 18) < 0.4 ? 1 : 0,
                hash(i, j, 12) < 0.4 ? 1 : 0,
                hash(i, j, 20) < 0.6 ? 1 : 0,
                hash(i, j, 13) < 0.35 ? 1 : 0,
                rh < 0.15 ? 3 : rh < 0.35 ? 4 : 0,
                hash(i, j, 26) < 0.3 ? 1 : 0};
    }

    /** Which colour family house (i, j) takes, by weights (as {@code Detail.family} picks). */
    static int familyIndex(int i, int j, java.util.List<Integer> weights) {
        int total = 0;
        for (int w : weights) {
            total += w;
        }
        double pick = hash(i, j, 6) * total;
        for (int k = 0; k < weights.size(); k++) {
            pick -= weights.get(k);
            if (pick < 0) {
                return k;
            }
        }
        return weights.size() - 1;
    }

    /** Whether the house of lot (i, j) hangs a bell over its door (built from the street column in front of it). */
    static boolean doorBell(int i, int j) {
        return !belfry(i, j) && hash(i, j, 8) < 0.55;
    }

    static final Map<Layout, int[]> WHARF = new ConcurrentHashMap<>();

    /** The wharf's depth out from the quay at v: wharf min to max, the edge bending every five to seven blocks, rounding
     *  off to nothing at the mouth's sides. */
    static int wharf(Layout l, int v) {
        int w = l.width();
        if (Math.abs(v) > w) {
            return 0;
        }
        int[] d = WHARF.computeIfAbsent(l, k -> {
            int[] out = new int[2 * k.width() + 1];
            int at = -k.width(), seg = 0;
            while (at <= k.width()) {
                int run = 5 + (int) (hash(seg, 0, 94) * 3), depth = k.port().wharf().pick(hash(seg, 0, 87));
                for (int q = 0; q < run && at <= k.width(); q++, at++) {
                    double t = Math.max(0, (Math.abs(at) - (k.width() - 15)) / 15.0);
                    out[at + k.width()] = (int) Math.round(depth * Math.sqrt(Math.max(0, 1 - t * t)));
                }
                seg++;
            }
            return out;
        });
        return d[v + w];
    }

    /** The u of the wharf's outer row at v (the quay runs from there up to the city). */
    static int edge(Layout l, int v) {
        return -QUAY - wharf(l, v);
    }

    static final Map<Layout, int[][]> PIERS = new ConcurrentHashMap<>();

    /** The piers, {v0, width, length, kind} (kinds: wooden on posts, T-head, L-head, solid stone mole with a lamp, stone
     *  on pillars): across the mouth, pier_gap apart, none where the breakwater runs. */
    static int[][] piers(Layout l) {
        return PIERS.computeIfAbsent(l, k -> {
            Port p = k.port();
            java.util.List<int[]> out = new java.util.ArrayList<>();
            int v = -k.width() + 10;
            for (int i = 0; v < k.width() - 10; i++) {
                int w = p.pierWidth().pick(hash(i, 3, 81)), len = p.pierLen().pick(hash(i, 4, 82)), kind = (int) (hash(i, 5, 83) * 5);
                int root = edge(k, v + w / 2);
                boolean clear = Math.abs(v + w / 2) > 3;
                for (int q = 0; q <= len && clear; q += 3) {
                    clear = breakwater(k, root - q, v - 2) == 0 && breakwater(k, root - q, v + w + 1) == 0
                            && (kind != 1 || breakwater(k, root - q, v - 4) == 0 && breakwater(k, root - q, v + w + 3) == 0)
                            && (kind != 2 || breakwater(k, root - q, v + w + 6) == 0);
                }
                if (clear) {
                    out.add(new int[] {v, w, len, kind});
                }
                v += w + p.pierGap().pick(hash(i, 8, 86));
            }
            return out.toArray(new int[0][]);
        });
    }

    /** The pier at (u, v): {index, 1 on the deck or 2 on its head} or null. */
    static int[] pierAt(Layout l, int u, int v) {
        int[][] ps = piers(l);
        for (int i = 0; i < ps.length; i++) {
            int[] p = ps[i];
            int v0 = p[0], w = p[1], root = edge(l, v0 + w / 2), end = root - p[2];
            if (u >= root || u < end) {
                continue;
            }
            if (v >= v0 && v < v0 + w) {
                return new int[] {i, 1};
            }
            boolean head = u < end + 3 && (p[3] == 1 ? v >= v0 - 3 && v < v0 + w + 3 : p[3] == 2 && v >= v0 && v < v0 + w + 5);
            if (head) {
                return new int[] {i, 2};
            }
        }
        return null;
    }

    static final Map<Layout, int[][]> STORES = new ConcurrentHashMap<>();

    /** The warehouses along the back of the wharf, {v0, v1, deep}: in runs between the piers' roots and the way up the
     *  middle, each store_long long with a three-block passage between, store_deep deep but leaving at least four of
     *  open wharf before them. */
    static int[][] stores(Layout l) {
        return STORES.computeIfAbsent(l, k -> {
            Port p = k.port();
            java.util.List<int[]> gaps = new java.util.ArrayList<>();
            gaps.add(new int[] {-4, 4});
            for (int[] pr : piers(k)) {
                gaps.add(new int[] {pr[0] - 2, pr[0] + pr[1] + 1});
            }
            java.util.List<int[]> out = new java.util.ArrayList<>();
            int v = -k.width() + 14, n = 0;
            while (v < k.width() - 14) {
                int len = p.storeLong().pick(hash(n, 1, 95)), deep = p.storeDeep().pick(hash(n, 2, 96));
                int v1 = Math.min(v + len - 1, k.width() - 14), before = v;
                boolean ok = v1 - v + 1 >= p.storeLong().min();
                for (int[] g : gaps) {
                    if (g[0] <= v1 && g[1] >= v) {
                        ok = false;
                        v = Math.max(v, g[1] + 1);
                    }
                }
                if (ok) {
                    for (int q = v; q <= v1; q++) {
                        deep = Math.min(deep, wharf(k, q) - 5);
                    }
                    if (deep >= 5) {
                        out.add(new int[] {v, v1, deep});
                    }
                    v = v1 + 4;
                } else if (v == before) {
                    v++;
                }
                n++;
            }
            return out.toArray(new int[0][]);
        });
    }

    /** The warehouse at (u, v), or null. */
    static int[] storeAt(Layout l, int u, int v) {
        for (int[] s : stores(l)) {
            if (v >= s[0] && v <= s[1] && u <= -QUAY - 1 && u >= -QUAY - s[2]) {
                return s;
            }
        }
        return null;
    }

    static final Map<Layout, int[][]> EDGE_WORKS = new ConcurrentHashMap<>();

    /** Along the wharf's edge: {cranes' v}, {steps' first v (two wide)}: a crane every crane, steps every steps, none on
     *  a pier's root, the steps clear of the cranes. */
    static int[][] edgeWorks(Layout l) {
        return EDGE_WORKS.computeIfAbsent(l, k -> {
            Port p = k.port();
            java.util.List<Integer> cranes = new java.util.ArrayList<>(), steps = new java.util.ArrayList<>();
            int n = 0;
            for (int v = -k.width() + 12; v < k.width() - 12; v += p.crane().pick(hash(n++, 3, 97))) {
                int c = v;
                while (pierAt(k, edge(k, c) - 1, c) != null || pierAt(k, edge(k, c) - 1, c - 1) != null || pierAt(k, edge(k, c) - 1, c + 1) != null) {
                    c++;
                }
                cranes.add(c);
            }
            n = 0;
            for (int v = -k.width() + 18; v < k.width() - 12; v += p.steps().pick(hash(n++, 4, 98))) {
                int s = v;
                boolean moved = true;
                while (moved) {
                    moved = false;
                    for (int c : cranes) {
                        if (Math.abs(c - s) <= 2 || Math.abs(c - s - 1) <= 2) {
                            s++;
                            moved = true;
                        }
                    }
                    if (pierAt(k, edge(k, s) - 1, s) != null || pierAt(k, edge(k, s + 1) - 1, s + 1) != null) {
                        s++;
                        moved = true;
                    }
                }
                steps.add(s);
            }
            return new int[][] {cranes.stream().mapToInt(Integer::intValue).toArray(), steps.stream().mapToInt(Integer::intValue).toArray()};
        });
    }

    static boolean crane(Layout l, int v) {
        for (int c : edgeWorks(l)[0]) {
            if (c == v) {
                return true;
            }
        }
        return false;
    }

    static boolean steps(Layout l, int v) {
        for (int s : edgeWorks(l)[1]) {
            if (v == s || v == s + 1) {
                return true;
            }
        }
        return false;
    }

    /** The breakwater at (u, v): 0 off it, 1 on the mole, 2 in its light tower. A stone mole from one side of the mouth
     *  (which, by the city's place), out to sea and curving in toward the middle round breakwater_turn degrees on a
     *  circle of 0.7 the crack's half width, leaving the harbour's mouth wide open. */
    static int breakwater(Layout l, int u, int v) {
        Port p = l.port();
        int side = hash(l.x(), l.z(), 93) < 0.5 ? -1 : 1;
        double r = 0.7 * l.width(), su = -QUAY - 2, sv = side * (l.width() - 8);
        double cu = su, cv = sv - side * r;
        double turn = Math.toRadians(p.breakwaterTurn().pick(hash(l.x(), l.z(), 99)));
        double half = p.breakwaterWidth().pick(hash(l.z(), l.x(), 99)) / 2.0;
        double eu = cu - r * Math.sin(turn), ev = cv + side * r * Math.cos(turn);
        if (Math.hypot(u - eu, v - ev) <= 2.6) {
            return 2;
        }
        double th = Math.atan2(cu - u, side * (v - cv));
        if (th < 0 || th > turn) {
            return 0;
        }
        return Math.abs(Math.hypot(u - cu, v - cv) - r) <= half ? 1 : 0;
    }

    static double hash(int a, int b, int salt) {
        long h = a * 3129871L ^ b * 116129781L ^ salt * 0x9E3779B97F4A7C15L;
        h = h * h * 42317861L + h * 11L;
        return ((h >>> 16) & 0xffff) / 65536.0;
    }
}
