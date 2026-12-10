package com.porcupinestudios.stormlight.world;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.List;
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
 * channel is rock up to {@code L1}, but for a spillway {@code spill_width} wide down its middle, one block lower. The
 * fluid level switches from {@code L1} to {@code L2} in the weir's middle, where every cell corner the game
 * interpolates between is rock, so no water stands against air except in the spillway, where
 * {@link RiverSpillFeature} sets it flowing: a small fall from each weir into the reach below.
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

    /** One river, sampled along its course. */
    private static final class River {
        final double[] x;
        final double[] z;
        final double[] s;
        final double[] w;
        final int into;
        double[] stepS = new double[0]; // weirs, ascending s (source first)
        int[] reach = new int[0]; // fluid level of each reach: reach k lies between weirs k-1 and k

        River(double[] x, double[] z, double[] s, double[] w, int into) {
            this.x = x;
            this.z = z;
            this.s = s;
            this.w = w;
            this.into = into;
        }

        double length() {
            return s[s.length - 1];
        }
    }

    /** Where a column is relative to a river: its distance to the line, the arc length there and the width. */
    public record Near(int river, double distance, double s, double width) {
    }

    /** What the water does at one arc length: its level, the level the banks are cut for, and whether it is a weir. */
    public record Level(int fluid, int bank, boolean weir) {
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
    private final double reachRadius;
    // segments (sample i to i + 1 of a river) in a grid that wraps east-west like the world
    private final int gridW;
    private final int gridZ0;
    private final int gridH;
    private final int[][] cells;
    private final int[] segRiver;
    private final int[] segIndex;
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
        this.spill = params.get("spill_width").getAsDouble();

        int bpp = map.blocksPerPixel();
        double ox = map.mapX(0); // map pixel at world 0
        double oz = map.mapZ(0);
        List<River> list = new ArrayList<>();
        double widest = 0;
        for (JsonElement e : data.getAsJsonArray("rivers")) {
            JsonObject o = e.getAsJsonObject();
            JsonArray pts = o.getAsJsonArray("points");
            // resample the line every SAMPLE blocks
            List<double[]> raw = new ArrayList<>();
            for (JsonElement pe : pts) {
                JsonArray p = pe.getAsJsonArray();
                raw.add(new double[] {(p.get(0).getAsDouble() - ox) * bpp, (p.get(1).getAsDouble() - oz) * bpp,
                        p.get(2).getAsDouble() * widthScale});
            }
            List<double[]> out = new ArrayList<>();
            out.add(new double[] {raw.get(0)[0], raw.get(0)[1], raw.get(0)[2], 0});
            double carried = 0; // arc length since the last sample
            double total = 0;
            for (int i = 1; i < raw.size(); i++) {
                double[] a = raw.get(i - 1);
                double[] b = raw.get(i);
                double len = Math.hypot(b[0] - a[0], b[1] - a[1]);
                double t = SAMPLE - carried;
                while (t < len) {
                    double f = t / len;
                    out.add(new double[] {Mth.lerp(f, a[0], b[0]), Mth.lerp(f, a[1], b[1]), Mth.lerp(f, a[2], b[2]),
                            total + t});
                    t += SAMPLE;
                }
                carried = len - (t - SAMPLE);
                total += len;
            }
            double[] last = raw.get(raw.size() - 1);
            if (total - out.get(out.size() - 1)[3] > 1e-6) {
                out.add(new double[] {last[0], last[1], last[2], total});
            }
            int n = out.size();
            double[] x = new double[n], z = new double[n], s = new double[n], w = new double[n];
            for (int i = 0; i < n; i++) {
                x[i] = out.get(i)[0];
                z[i] = out.get(i)[1];
                w[i] = out.get(i)[2];
                s[i] = out.get(i)[3];
                widest = Math.max(widest, w[i]);
            }
            list.add(new River(x, z, s, w, o.get("into").getAsInt()));
        }
        this.rivers = List.copyOf(list);
        this.reachRadius = widest / 2 + Math.max(shore + maxValley, levee) + 2;

        // the water's levels, parents first (a tributary always comes after the river it joins)
        int top = seaLevel;
        for (int r = 0; r < rivers.size(); r++) {
            River river = rivers.get(r);
            int mouth = seaLevel;
            if (river.into >= 0 && river.into < r) {
                River parent = rivers.get(river.into);
                int n = river.x.length - 1;
                Near near = nearestOn(river.into, parent, river.x[n], river.z[n], Double.MAX_VALUE);
                mouth = level(parent, near.s()).fluid();
            }
            levels(map, river, mouth);
            for (int l : river.reach) {
                top = Math.max(top, l);
            }
        }
        this.maxLevel = top;

        // the lookup grid
        this.gridW = (int) Math.ceil(circumference / GRID);
        double zMin = Double.MAX_VALUE, zMax = -Double.MAX_VALUE;
        for (River river : rivers) {
            for (double v : river.z) {
                zMin = Math.min(zMin, v);
                zMax = Math.max(zMax, v);
            }
        }
        this.gridZ0 = (int) Math.floor((zMin - reachRadius) / GRID);
        this.gridH = (int) Math.floor((zMax + reachRadius) / GRID) - gridZ0 + 1;
        List<List<Integer>> build = new ArrayList<>(gridW * gridH);
        for (int i = 0; i < gridW * gridH; i++) {
            build.add(null);
        }
        List<Integer> sr = new ArrayList<>();
        List<Integer> si = new ArrayList<>();
        for (int r = 0; r < rivers.size(); r++) {
            River river = rivers.get(r);
            for (int i = 0; i + 1 < river.x.length; i++) {
                int id = sr.size();
                sr.add(r);
                si.add(i);
                double rad = Math.max(river.w[i], river.w[i + 1]) / 2 + Math.max(shore + maxValley, levee) + 2;
                int cx0 = (int) Math.floor((Math.min(river.x[i], river.x[i + 1]) - rad - seamX) / GRID);
                int cx1 = (int) Math.floor((Math.max(river.x[i], river.x[i + 1]) + rad - seamX) / GRID);
                int cz0 = (int) Math.floor((Math.min(river.z[i], river.z[i + 1]) - rad) / GRID) - gridZ0;
                int cz1 = (int) Math.floor((Math.max(river.z[i], river.z[i + 1]) + rad) / GRID) - gridZ0;
                for (int cz = cz0; cz <= cz1; cz++) {
                    for (int cx = cx0; cx <= cx1; cx++) {
                        int cell = cz * gridW + Math.floorMod(cx, gridW);
                        List<Integer> l = build.get(cell);
                        if (l == null) {
                            build.set(cell, l = new ArrayList<>());
                        }
                        l.add(id);
                    }
                }
            }
        }
        this.cells = new int[gridW * gridH][];
        for (int i = 0; i < cells.length; i++) {
            List<Integer> l = build.get(i);
            cells[i] = l == null ? null : l.stream().mapToInt(Integer::intValue).toArray();
        }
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
        int n = river.x.length;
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

    /** The lowest land at a sample: on the line and just past each shore. */
    private double landBeside(RosharMap map, River river, int i) {
        int n = river.x.length;
        int a = Math.max(0, i - 1), b = Math.min(n - 1, i + 1);
        double dx = river.x[b] - river.x[a], dz = river.z[b] - river.z[a];
        double len = Math.max(1e-9, Math.hypot(dx, dz));
        double off = river.w[i] / 2 + shore + 2;
        double nx = -dz / len * off, nz = dx / len * off;
        double land = map.baseSurfaceAt(river.x[i], river.z[i]);
        land = Math.min(land, map.baseSurfaceAt(river.x[i] + nx, river.z[i] + nz));
        return Math.min(land, map.baseSurfaceAt(river.x[i] - nx, river.z[i] - nz));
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
            return new Level(s - river.stepS[k - 1] < weirLength / 2 ? above : fluid, above, true);
        }
        return new Level(fluid, fluid, false);
    }

    /** The water of river {@code r} at arc length {@code s}. */
    public Level level(int r, double s) {
        return level(rivers.get(r), s);
    }

    /** The nearest point of one river's line to (x, z), x compared across the seam; null past {@code within}. */
    private Near nearestOn(int r, River river, double x, double z, double within) {
        double best = within * within;
        Near near = null;
        for (int i = 0; i + 1 < river.x.length; i++) {
            Near q = segment(r, river, i, x, z, best);
            if (q != null) {
                best = q.distance() * q.distance();
                near = q;
            }
        }
        return near;
    }

    private Near segment(int r, River river, int i, double x, double z, double bestSq) {
        double ax = river.x[i], az = river.z[i], bx = river.x[i + 1], bz = river.z[i + 1];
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
        return new Near(r, Math.sqrt(d2), Mth.lerp(t, river.s[i], river.s[i + 1]),
                Mth.lerp(t, river.w[i], river.w[i + 1]));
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
        List<Near> out = new ArrayList<>(2);
        int current = -1;
        Near best = null;
        double bestSq = reachRadius * reachRadius;
        for (int id : ids) {
            int r = segRiver[id];
            if (r != current) {
                if (best != null) {
                    out.add(best);
                }
                current = r;
                best = null;
                bestSq = reachRadius * reachRadius;
            }
            Near q = segment(r, rivers.get(r), segIndex[id], blockX, blockZ, bestSq);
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
        int cz = (int) Math.floor(blockZ / GRID) - gridZ0;
        if (cz < 0 || cz >= gridH) {
            return null;
        }
        int cx = Math.floorMod((int) Math.floor((blockX - seamX) / GRID), gridW);
        return cells[cz * gridW + cx];
    }

    /** The water depth of a channel this wide. */
    public double depth(double width) {
        return Mth.clamp(width * depthPerWidth, depthMin, depthMax);
    }

    /** The ground of one river's channel and valley at a column, over land whose height there is {@code land}. */
    private double carve(Near near, Level level, double land) {
        double half = near.width() / 2;
        double d = near.distance();
        int bank = level.bank();
        if (d < half) {
            if (level.weir()) {
                // rock up to the upper reach's water, with a spillway one block down its middle: the water that runs
                // out of it falls to the reach below ({@link RiverSpillFeature} sets it running)
                return d < spill / 2 ? bank - 1 : bank;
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
        double top = bank + 1; // the shore: one block above the water
        double v;
        double rise = land - top;
        if (rise <= 0) {
            v = land;
        } else {
            double vw = Mth.clamp(rise * valleySlope, 1, maxValley);
            double t = (e - shore) / vw;
            v = t <= 0 ? top : t >= 1 ? land : top + rise * t * t * (3 - 2 * t);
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
            double v = carve(n, level(rivers.get(n.river()), n.s()), land);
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

    /** The world position and width at arc length {@code s} of river {@code r}. */
    public double[] at(int r, double s) {
        River river = rivers.get(r);
        int i = 0;
        while (i + 2 < river.s.length && river.s[i + 1] < s) {
            i++;
        }
        double t = Mth.clamp((s - river.s[i]) / Math.max(1e-9, river.s[i + 1] - river.s[i]), 0, 1);
        return new double[] {Mth.lerp(t, river.x[i], river.x[i + 1]), Mth.lerp(t, river.z[i], river.z[i + 1]),
                Mth.lerp(t, river.w[i], river.w[i + 1])};
    }

    /** The river river {@code r} flows into, or -1 for the sea. */
    public int into(int r) {
        return rivers.get(r).into;
    }
}
