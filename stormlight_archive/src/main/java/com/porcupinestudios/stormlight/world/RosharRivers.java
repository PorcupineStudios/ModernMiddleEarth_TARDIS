package com.porcupinestudios.stormlight.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.List;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.util.Mth;

/**
 * Roshar's rivers, carved for boats (Create's ships included): each river from {@code roshar_rivers.json} is a chain of
 * reaches of still water, each reach level from end to end, with a rock weir between two reaches where the land climbs
 * (a place for a lock). Water above sea level comes from {@link RiverFluidPicker}, which the chunk generator asks for
 * Roshar's fluids; the channel and its valley are cut into the land here. Numbers: {@code rivers} in
 * {@code roshar_map.json}.
 *
 * <p>Arc length {@code s} runs from a river's source (0) to its mouth. A weir at {@code s0} holds the reach above it
 * (level {@code L1}) over the one below ({@code L2}): from {@code s0} for {@code weir_length} blocks downstream the
 * channel is rock to a block under {@code L1}, the river's whole width and {@code weir_overhang} past each bank. The
 * fluid level switches from {@code L1} to {@code L2} in the weir's middle, where every cell corner the game
 * interpolates between is rock, so no water stands against air except in the spillway, where
 * {@link RiverSpillFeature} sets it flowing: a small fall from each weir into the reach below.
 *
 * <p>On the cube-sphere ({@link RosharGlobe}) a river is a line on the planet, sampled every {@code SAMPLE} blocks
 * along it. Each sample has a place on every face whose plane reaches it ({@code fx}, {@code fz}: NaN where not), and a
 * column looks only at the river's line as laid on the face that owns it, so a river runs on across an edge that
 * meets nothing in the world, in that face's carried-on ground, as it does on the face beyond.
 */
public final class RosharRivers {
    private static volatile RosharRivers instance;

    /** The rivers, loaded on first use (after {@link RosharMap}). */
    public static RosharRivers get() {
        RosharRivers r = instance;
        if (r == null) {
            synchronized (RosharRivers.class) {
                if (instance == null) {
                    instance = load();
                }
                r = instance;
            }
        }
        return r;
    }

    private static final double SAMPLE = 16; // blocks between a river's samples
    private static final int GRID = 64; // blocks per lookup cell

    /** How far (blocks) past a face's square its plane carries a river's line: past view distance from the edge. */
    private static final double FACE_MARGIN = 1024;

    /** One river, sampled along its course. */
    private static final class River {
        final int[] face; // the face each sample lies on
        final double[][] fx; // [face][sample] world x of the sample laid on that face's plane, NaN where it isn't
        final double[][] fz;
        final double[] s;
        final double[] w;
        final int into;
        double[] stepS = new double[0]; // weirs, ascending s (source first)
        int[] reach = new int[0]; // fluid level of each reach: reach k lies between weirs k-1 and k

        River(int[] face, double[][] fx, double[][] fz, double[] s, double[] w, int into) {
            this.face = face;
            this.fx = fx;
            this.fz = fz;
            this.s = s;
            this.w = w;
            this.into = into;
        }

        int size() {
            return s.length;
        }

        double length() {
            return s[s.length - 1];
        }
    }

    /** Where a column is relative to a river: its distance to the line, the arc length there and the width. */
    public record Near(int river, double distance, double s, double width, int side) {
    }

    /**
     * What the water does at one arc length: its level, the level the banks are cut for, whether it is a weir, and the
     * level the valley's sides start from (below a weir it eases down from the upper reach's over a while, so the
     * valley floor slopes down past the fall instead of dropping in one wall).
     */
    public record Level(int fluid, int bank, boolean weir, double floor) {
    }

    private final List<River> rivers;
    private final int seaLevel;
    private final double circumference;
    private final double seamX;
    private final double widthScale;
    private final double depthPerWidth;
    private final double depthMin;
    private final double depthMax;
    private final double sideRamp;
    private final double shore;
    private final double valleySlope;
    private final double maxValley;
    private final double maxCut;
    private final double stepCut;
    private final double weirLength;
    private final double minReach;
    private final double levee;
    private final double spill;
    private final double weirFade;
    // the valley sides, varied along each river and between its banks so no two slopes match
    private final double sideLo, sideHi, shapeLo, shapeHi, slopeLength, wiggle, wiggleScale, benchShare, bump;
    private final double reachRadius;
    // segments (sample i to i + 1 of a river, laid on one face) by grid cell; x wraps east-west like the world
    private final RosharGlobe globe;
    private final int gridW;
    private final Long2ObjectOpenHashMap<int[]> cells;
    private final int[] segRiver;
    private final int[] segIndex;
    private final int[] segFace;
    private final int maxLevel;

    private RosharRivers(RosharMap map, JsonObject params, JsonObject data) {
        this.seaLevel = map.seaLevel();
        this.circumference = map.circumference();
        this.seamX = map.seamX();
        this.widthScale = params.get("width_scale").getAsDouble();
        this.depthPerWidth = params.get("depth_per_width").getAsDouble();
        JsonArray depth = params.getAsJsonArray("depth");
        this.depthMin = depth.get(0).getAsDouble();
        this.depthMax = depth.get(1).getAsDouble();
        this.sideRamp = params.get("side_ramp").getAsDouble();
        this.shore = params.get("shore").getAsDouble();
        this.valleySlope = params.get("valley_slope").getAsDouble();
        this.maxValley = params.get("max_valley").getAsDouble();
        this.maxCut = params.get("max_cut").getAsDouble();
        this.stepCut = params.get("step_cut").getAsDouble();
        this.weirLength = params.get("weir_length").getAsDouble();
        this.minReach = Math.max(params.get("min_reach").getAsDouble(), weirLength * 2);
        this.levee = params.get("levee").getAsDouble();
        this.spill = params.get("weir_overhang").getAsDouble();
        this.weirFade = params.get("weir_fade").getAsDouble();
        JsonObject sides = params.getAsJsonObject("sides");
        this.sideLo = sides.getAsJsonArray("steepness").get(0).getAsDouble();
        this.sideHi = sides.getAsJsonArray("steepness").get(1).getAsDouble();
        this.shapeLo = sides.getAsJsonArray("shape").get(0).getAsDouble();
        this.shapeHi = sides.getAsJsonArray("shape").get(1).getAsDouble();
        this.slopeLength = sides.get("length").getAsDouble();
        this.wiggle = sides.get("wiggle").getAsDouble();
        this.wiggleScale = sides.get("wiggle_scale").getAsDouble();
        this.benchShare = sides.get("bench_share").getAsDouble();
        this.bump = sides.get("bump").getAsDouble();

        this.globe = map.globe();
        double radius = globe.radius();
        List<River> list = new ArrayList<>();
        double widest = 0;
        for (JsonElement e : data.getAsJsonArray("rivers")) {
            JsonObject o = e.getAsJsonObject();
            JsonArray pts = o.getAsJsonArray("points");
            // the line on the planet (unit vectors, width), resampled every SAMPLE blocks along it
            List<double[]> raw = new ArrayList<>();
            for (JsonElement pe : pts) {
                JsonArray p = pe.getAsJsonArray();
                double[] v = CubeSphere.fromLonLat(globe.lonOfMap(p.get(0).getAsDouble()),
                        globe.latOfMap(p.get(1).getAsDouble()));
                raw.add(new double[] {v[0], v[1], v[2], p.get(2).getAsDouble() * widthScale});
            }
            List<double[]> out = new ArrayList<>();
            out.add(new double[] {raw.get(0)[0], raw.get(0)[1], raw.get(0)[2], raw.get(0)[3], 0});
            double carried = 0; // arc length since the last sample
            double total = 0;
            for (int i = 1; i < raw.size(); i++) {
                double[] a = raw.get(i - 1);
                double[] b = raw.get(i);
                double len = radius * Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1])
                        + (b[2] - a[2]) * (b[2] - a[2]));
                double t = SAMPLE - carried;
                while (t < len) {
                    double f = t / len;
                    double px = Mth.lerp(f, a[0], b[0]), py = Mth.lerp(f, a[1], b[1]), pz = Mth.lerp(f, a[2], b[2]);
                    double l = Math.sqrt(px * px + py * py + pz * pz);
                    out.add(new double[] {px / l, py / l, pz / l, Mth.lerp(f, a[3], b[3]), total + t});
                    t += SAMPLE;
                }
                carried = len - (t - SAMPLE);
                total += len;
            }
            double[] last = raw.get(raw.size() - 1);
            if (total - out.get(out.size() - 1)[4] > 1e-6) {
                out.add(new double[] {last[0], last[1], last[2], last[3], total});
            }
            int n = out.size();
            int[] face = new int[n];
            double[][] fx = new double[CubeSphere.FACES][n];
            double[][] fz = new double[CubeSphere.FACES][n];
            double[] s = new double[n], w = new double[n];
            for (int i = 0; i < n; i++) {
                double[] q = out.get(i);
                double[] p = {q[0], q[1], q[2]};
                face[i] = globe.cube().face(p);
                for (int f = 0; f < CubeSphere.FACES; f++) {
                    double[] b = globe.blockOnFace(f, p);
                    fx[f][i] = b == null ? Double.NaN : b[0];
                    fz[f][i] = b == null ? Double.NaN : b[1];
                }
                w[i] = q[3];
                s[i] = q[4];
                widest = Math.max(widest, w[i]);
            }
            list.add(new River(face, fx, fz, s, w, o.get("into").getAsInt()));
        }
        this.rivers = List.copyOf(list);
        this.reachRadius = widest / 2 + Math.max(shore + maxValley + wiggle, levee) + 2;

        // the water's levels, parents first (a tributary always comes after the river it joins)
        int top = seaLevel;
        for (int r = 0; r < rivers.size(); r++) {
            River river = rivers.get(r);
            int mouth = seaLevel;
            if (river.into >= 0 && river.into < r) {
                River parent = rivers.get(river.into);
                int n = river.size() - 1;
                int f = river.face[n];
                Near near = nearestOn(river.into, parent, f, river.fx[f][n], river.fz[f][n], Double.MAX_VALUE);
                mouth = level(parent, near.s()).fluid();
            }
            levels(map, river, mouth);
            for (int l : river.reach) {
                top = Math.max(top, l);
            }
        }
        this.maxLevel = top;

        // the lookup grid: each segment on every face whose square it lies within FACE_MARGIN of
        this.gridW = (int) Math.ceil(circumference / GRID);
        Long2ObjectOpenHashMap<List<Integer>> build = new Long2ObjectOpenHashMap<>();
        List<Integer> sr = new ArrayList<>();
        List<Integer> si = new ArrayList<>();
        List<Integer> sf = new ArrayList<>();
        for (int r = 0; r < rivers.size(); r++) {
            River river = rivers.get(r);
            for (int f = 0; f < CubeSphere.FACES; f++) {
                double[] fx = river.fx[f], fz = river.fz[f];
                for (int i = 0; i + 1 < river.size(); i++) {
                    if (Double.isNaN(fx[i]) || Double.isNaN(fx[i + 1])
                            || Math.min(globe.outside(f, fx[i], fz[i]), globe.outside(f, fx[i + 1], fz[i + 1]))
                            > FACE_MARGIN) {
                        continue;
                    }
                    int id = sr.size();
                    sr.add(r);
                    si.add(i);
                    sf.add(f);
                    double rad = Math.max(river.w[i], river.w[i + 1]) / 2 + Math.max(shore + maxValley + wiggle, levee)
                            + 2;
                    int cx0 = (int) Math.floor((Math.min(fx[i], fx[i + 1]) - rad - seamX) / GRID);
                    int cx1 = (int) Math.floor((Math.max(fx[i], fx[i + 1]) + rad - seamX) / GRID);
                    int cz0 = (int) Math.floor((Math.min(fz[i], fz[i + 1]) - rad) / GRID);
                    int cz1 = (int) Math.floor((Math.max(fz[i], fz[i + 1]) + rad) / GRID);
                    for (int cz = cz0; cz <= cz1; cz++) {
                        for (int cx = cx0; cx <= cx1; cx++) {
                            build.computeIfAbsent(cellKey(cx, cz), k -> new ArrayList<>()).add(id);
                        }
                    }
                }
            }
        }
        this.cells = new Long2ObjectOpenHashMap<>(build.size());
        for (var en : build.long2ObjectEntrySet()) {
            // by river, so each river's segments in a cell come together (near() takes one point per river)
            cells.put(en.getLongKey(), en.getValue().stream().mapToInt(Integer::intValue).sorted().toArray());
        }
        this.segFace = sf.stream().mapToInt(Integer::intValue).toArray();
        this.segRiver = sr.stream().mapToInt(Integer::intValue).toArray();
        this.segIndex = si.stream().mapToInt(Integer::intValue).toArray();
    }

    private static RosharRivers load() {
        long t = System.nanoTime();
        RosharMap map = RosharMap.get();
        JsonObject params = map.json().getAsJsonObject("rivers");
        RosharRivers r = new RosharRivers(map, params, RosharMap.readJson(params.get("file").getAsString()));
        int weirs = 0;
        double length = 0;
        for (River river : r.rivers) {
            weirs += river.stepS.length;
            length += river.length();
        }
        StormlightArchive.LOG.info("Roshar rivers: {} rivers, {} blocks long, {} weirs, loaded in {} ms",
                r.rivers.size(), Math.round(length), weirs, (System.nanoTime() - t) / 1_000_000);
        return r;
    }

    /**
     * Sets a river's reaches and weirs, from its mouth (at {@code mouth}) up to its source: the water stays level
     * until the land beside it stands {@code max_cut} above it, then a weir lifts it to {@code step_cut} below the land,
     * or less where land further upstream is lower.
     */
    private void levels(RosharMap map, River river, int mouth) {
        int n = river.size();
        List<Double> steps = new ArrayList<>();
        List<Integer> reach = new ArrayList<>();
        double[] land = new double[n];
        double[] cap = new double[n]; // the lowest land from the source down to each sample: water above it would spill
        for (int i = 0; i < n; i++) {
            land[i] = landBeside(map, river, i);
            cap[i] = Math.min(i == 0 ? Double.MAX_VALUE : cap[i - 1], land[i] - 1);
        }
        int level = mouth;
        double lastStep = river.length();
        for (int i = n - 1; i >= 0; i--) {
            if (land[i] - level > maxCut && lastStep - river.s[i] >= minReach && river.s[i] > 0) {
                // the land beside the water climbs: lift the water, but never above land further upstream (where
                // the river crosses a ridge between lower ground it cuts a gorge instead)
                int lifted = (int) Math.floor(Math.min(land[i] - stepCut, cap[i]));
                if (lifted > level) {
                    reach.add(level);
                    steps.add(river.s[i]);
                    level = lifted;
                    lastStep = river.s[i];
                }
            }
        }
        reach.add(level);
        // built mouth first; store source first
        int k = steps.size();
        river.stepS = new double[k];
        river.reach = new int[k + 1];
        for (int j = 0; j < k; j++) {
            river.stepS[j] = steps.get(k - 1 - j);
        }
        for (int j = 0; j <= k; j++) {
            river.reach[j] = reach.get(k - j);
        }
    }

    /** The lowest land at a sample: on the line and just past each shore (on the sample's own face). */
    private double landBeside(RosharMap map, River river, int i) {
        int n = river.size();
        int f = river.face[i];
        double[] x = river.fx[f], z = river.fz[f];
        int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
        if (Double.isNaN(x[a])) {
            a = i;
        }
        if (Double.isNaN(x[b])) {
            b = i;
        }
        double dx = x[b] - x[a], dz = z[b] - z[a];
        double len = Math.max(1e-9, Math.hypot(dx, dz));
        double off = river.w[i] / 2 + shore + 2;
        double nx = -dz / len * off, nz = dx / len * off;
        double land = map.baseSurfaceAt(x[i], z[i]);
        land = Math.min(land, map.baseSurfaceAt(x[i] + nx, z[i] + nz));
        return Math.min(land, map.baseSurfaceAt(x[i] - nx, z[i] - nz));
    }

    /** The water at arc length {@code s} of a river. */
    private Level level(River river, double s) {
        int k = 0;
        while (k < river.stepS.length && river.stepS[k] <= s) {
            k++;
        }
        int fluid = river.reach[k];
        if (k > 0 && s - river.stepS[k - 1] <= weirLength) {
            int above = river.reach[k - 1];
            return new Level(s - river.stepS[k - 1] < weirLength / 2 ? above : fluid, above, true, above);
        }
        if (k > 0) {
            int above = river.reach[k - 1];
            double fade = (above - fluid) * weirFade;
            double t = (s - river.stepS[k - 1] - weirLength) / Math.max(1, fade);
            if (t < 1) {
                double f = t * t * (3 - 2 * t);
                return new Level(fluid, fluid, false, Mth.lerp(f, above, fluid));
            }
        }
        return new Level(fluid, fluid, false, fluid);
    }

    /** The water of river {@code r} at arc length {@code s}. */
    public Level level(int r, double s) {
        return level(rivers.get(r), s);
    }

    /**
     * The nearest point of one river's line, laid on face {@code f}, to (x, z), x compared across the seam; null past
     * {@code within}.
     */
    private Near nearestOn(int r, River river, int f, double x, double z, double within) {
        double best = within * within;
        Near near = null;
        for (int i = 0; i + 1 < river.size(); i++) {
            if (Double.isNaN(river.fx[f][i]) || Double.isNaN(river.fx[f][i + 1])) {
                continue;
            }
            Near q = segment(r, river, i, f, x, z, best);
            if (q != null) {
                best = q.distance() * q.distance();
                near = q;
            }
        }
        return near;
    }

    private Near segment(int r, River river, int i, int f, double x, double z, double bestSq) {
        double ax = river.fx[f][i], az = river.fz[f][i], bx = river.fx[f][i + 1], bz = river.fz[f][i + 1];
        double shift = circumference * Math.round(((ax + bx) / 2 - x) / circumference);
        ax -= shift;
        bx -= shift;
        double dx = bx - ax, dz = bz - az;
        double t = Mth.clamp(((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz + 1e-12), 0, 1);
        double qx = ax + dx * t - x, qz = az + dz * t - z;
        double d2 = qx * qx + qz * qz;
        if (d2 >= bestSq) {
            return null;
        }
        int side = dx * (z - az) - dz * (x - ax) >= 0 ? 1 : 0;
        return new Near(r, Math.sqrt(d2), Mth.lerp(t, river.s[i], river.s[i + 1]),
                Mth.lerp(t, river.w[i], river.w[i + 1]), side);
    }

    /**
     * The nearest point of each river within reach of a column, nearest river first; empty where no river reaches.
     * Each river counts once, at the point of its line nearest the column, so a weir is never cut by the next sample.
     */
    public List<Near> near(double blockX, double blockZ) {
        int[] ids = cellAt(blockX, blockZ);
        if (ids == null) {
            return List.of();
        }
        int face = globe.owner(blockX, blockZ);
        List<Near> out = new ArrayList<>(2);
        int current = -1;
        Near best = null;
        double bestSq = reachRadius * reachRadius;
        for (int id : ids) {
            if (segFace[id] != face) {
                continue;
            }
            int r = segRiver[id];
            if (r != current) {
                if (best != null) {
                    out.add(best);
                }
                current = r;
                best = null;
                bestSq = reachRadius * reachRadius;
            }
            Near q = segment(r, rivers.get(r), segIndex[id], face, blockX, blockZ, bestSq);
            if (q != null) {
                best = q;
                bestSq = q.distance() * q.distance();
            }
        }
        if (best != null) {
            out.add(best);
        }
        if (out.size() > 1) {
            out.sort((a, b) -> Double.compare(a.distance(), b.distance()));
        }
        return out;
    }

    private int[] cellAt(double blockX, double blockZ) {
        return cells.get(cellKey((int) Math.floor((blockX - seamX) / GRID), (int) Math.floor(blockZ / GRID)));
    }

    private long cellKey(int cx, int cz) {
        return ((long) cz << 32) | (Math.floorMod(cx, gridW) & 0xFFFFFFFFL);
    }

    /** The water depth of a channel this wide. */
    public double depth(double width) {
        return Mth.clamp(width * depthPerWidth, depthMin, depthMax);
    }

    /** A hash of three numbers to [0, 1). */
    private static double hash(long a, long b, long c) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Smooth value noise along a line, in [0, 1). */
    private static double noise1(double t, long seed) {
        long i = (long) Math.floor(t);
        double f = t - i;
        f = f * f * (3 - 2 * f);
        return Mth.lerp(f, hash(i, seed, 1), hash(i + 1, seed, 1));
    }

    /** Smooth value noise over the ground, in [0, 1); x is taken round the world so it repeats with it. */
    private double noise2(double x, double z, double scale, long seed) {
        double u = Math.floorMod((long) Math.floor(x - seamX), (long) circumference) / scale, v = z / scale;
        long i = (long) Math.floor(u), j = (long) Math.floor(v);
        double fu = u - i, fv = v - j;
        fu = fu * fu * (3 - 2 * fu);
        fv = fv * fv * (3 - 2 * fv);
        return Mth.lerp(fv, Mth.lerp(fu, hash(i, j, seed), hash(i + 1, j, seed)),
                Mth.lerp(fu, hash(i, j + 1, seed), hash(i + 1, j + 1, seed)));
    }

    /**
     * How a valley side climbs from the shore ({@code t} 0) to the land ({@code t} 1) on one bank at one place: its
     * steepness, whether it bows out or in, and now and then a bench part way up, each wandering along the river and
     * different on the two banks.
     */
    private double sideProfile(double t, Near near) {
        long seed = near.river() * 2L + near.side();
        double p = Mth.lerp(noise1(near.s() / slopeLength + 17.3, seed + 101), shapeLo, shapeHi);
        double f = Math.pow(t, p);
        f = f * f * (3 - 2 * f);
        if (noise1(near.s() / (slopeLength * 0.7) + 5.1, seed + 202) > 1 - benchShare) {
            // a bench: a gentle ledge a third to half way up, steeper above and below
            f = f < 0.35 ? f / 0.35 * 0.42 : f < 0.65 ? 0.42 + (f - 0.35) / 0.3 * 0.08 : 0.5 + (f - 0.65) / 0.35 * 0.5;
        }
        return f;
    }

    /** The ground of one river's channel and valley at a column, over land whose height there is {@code land}. */
    private double carve(Near near, Level level, double land, double x, double z) {
        double half = near.width() / 2;
        double d = near.distance();
        int bank = level.bank();
        // at a weir and in the gorge below it the cut reaches a little past the banks, so the game's smoothing
        // between cell corners doesn't round the crest's ends off: the whole river pours over, bank to bank
        if (level.weir() || level.floor() > level.fluid()) {
            half += spill;
        }
        if (d < half) {
            if (level.weir()) {
                // rock a block under the upper reach's water: the whole river runs over it and falls to the reach
                // below ({@link RiverSpillFeature} sets it running)
                return bank - 1;
            }
            double depth = depth(near.width());
            double ramp = Math.min(sideRamp, half * 0.5);
            double bed = level.fluid() - depth;
            if (d > half - ramp) {
                bed = Mth.lerp((d - (half - ramp)) / ramp, bed, level.fluid() - 1);
            }
            return Math.min(bed, land);
        }
        double e = d - half;
        double top = Math.max(bank, level.floor()) + 1; // the shore: one block above the water
        double v;
        double rise = land - top;
        if (rise <= 0 || e < shore) {
            v = rise <= 0 ? land : top;
        } else {
            long seed = near.river() * 2L + near.side();
            double steep = Mth.lerp(noise1(near.s() / slopeLength, seed), sideLo, sideHi);
            double vw = Mth.clamp(rise * valleySlope * steep, 1, maxValley);
            // the foot of the slope wanders in and out, and the slope itself is lumpy
            double wig = (noise2(x, z, wiggleScale, 7) - 0.5) * 2 * wiggle;
            double t = (e - shore + wig) / vw;
            if (t <= 0) {
                v = top;
            } else if (t >= 1) {
                v = land;
            } else {
                double f = sideProfile(t, near);
                v = Math.max(top, top + rise * f + (noise2(x, z, wiggleScale * 0.5, 11) - 0.5) * 2 * bump * 4 * f * (1 - f));
            }
        }
        if (e < levee && bank > seaLevel) {
            v = Math.max(v, top); // keep the water in where the land beside it is lower
        }
        return v;
    }

    /** The land at a column after the rivers have cut it, from the land before ({@code land}). */
    public double surface(double blockX, double blockZ, double land) {
        List<Near> near = near(blockX, blockZ);
        double out = land;
        for (int i = 0; i < near.size(); i++) {
            Near n = near.get(i);
            double v = carve(n, level(rivers.get(n.river()), n.s()), land, blockX, blockZ);
            out = i == 0 ? v : Math.min(out, v);
        }
        return out;
    }

    /**
     * The river water's level at a column (water fills every open block below it), or {@code Integer.MIN_VALUE}
     * where no river's water reaches. The nearest river's water whose channel holds the column wins.
     */
    public int fluidLevel(double blockX, double blockZ) {
        for (Near n : near(blockX, blockZ)) {
            if (n.distance() < n.width() / 2 + levee) {
                return level(rivers.get(n.river()), n.s()).fluid();
            }
        }
        return Integer.MIN_VALUE;
    }

    /**
     * A column at a weir or just below it: how far past the weir's start it lies along the river (the crest runs from 0
     * to {@link #weirLength()}), its distance from the line and the river's half-width there (with the overhang the
     * crest is cut to), and the water above and below the weir.
     */
    public record Weir(double along, double distance, double half, int upper, int lower) {
    }

    /** The weir a column is at or just below (within {@code below} blocks past its crest), or null. */
    public Weir weirNear(double blockX, double blockZ, double below) {
        for (Near n : near(blockX, blockZ)) {
            if (n.distance() >= n.width() / 2 + levee) {
                continue;
            }
            River river = rivers.get(n.river());
            int k = 0;
            while (k < river.stepS.length && river.stepS[k] <= n.s()) {
                k++;
            }
            if (k == 0) {
                return null;
            }
            double along = n.s() - river.stepS[k - 1];
            return along <= weirLength + below
                    ? new Weir(along, n.distance(), n.width() / 2 + spill, river.reach[k - 1], river.reach[k])
                    : null;
        }
        return null;
    }

    public double weirLength() {
        return weirLength;
    }

    /** Whether a column's river water is a weir's (where it may fall to the reach below). */
    public boolean weirAt(double blockX, double blockZ) {
        for (Near n : near(blockX, blockZ)) {
            if (n.distance() < n.width() / 2 + levee) {
                return level(rivers.get(n.river()), n.s()).weir();
            }
        }
        return false;
    }

    /** The highest river water anywhere: above it every block is dry. */
    public int maxLevel() {
        return maxLevel;
    }

    public int count() {
        return rivers.size();
    }

    /** Weirs of river {@code r}, by arc length from its source. */
    public double[] weirs(int r) {
        return rivers.get(r).stepS.clone();
    }

    /** Fluid levels of river {@code r}'s reaches, source first. */
    public int[] reaches(int r) {
        return rivers.get(r).reach.clone();
    }

    public double length(int r) {
        return rivers.get(r).length();
    }

    /** The world position (on the face it lies on) and width at arc length {@code s} of river {@code r}. */
    public double[] at(int r, double s) {
        River river = rivers.get(r);
        int i = 0;
        while (i + 2 < river.s.length && river.s[i + 1] < s) {
            i++;
        }
        double t = Mth.clamp((s - river.s[i]) / Math.max(1e-9, river.s[i + 1] - river.s[i]), 0, 1);
        int f = river.face[t < 0.5 ? i : i + 1];
        double[] x = river.fx[f], z = river.fz[f];
        double x0 = Double.isNaN(x[i]) ? x[i + 1] : x[i], x1 = Double.isNaN(x[i + 1]) ? x[i] : x[i + 1];
        double z0 = Double.isNaN(z[i]) ? z[i + 1] : z[i], z1 = Double.isNaN(z[i + 1]) ? z[i] : z[i + 1];
        return new double[] {Mth.lerp(t, x0, x1), Mth.lerp(t, z0, z1), Mth.lerp(t, river.w[i], river.w[i + 1])};
    }

    /** The river river {@code r} flows into, or -1 for the sea. */
    public int into(int r) {
        return rivers.get(r).into;
    }
}
