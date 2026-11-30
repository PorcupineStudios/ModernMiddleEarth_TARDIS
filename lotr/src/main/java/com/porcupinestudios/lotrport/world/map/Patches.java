package com.porcupinestudios.lotrport.world.map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Small round patches of a biome of their own inside another, seeded per world: LOTR's oases in the Near Harad
 * deserts (LOTRGenLayerNearHaradOasis, a pool in the middle: LOTRGenLayerOasisLake) and the Taurethrim's clearings in
 * the Far Harad jungle, where their villages stand. LOTR placed these with its own layers, not on the map, so the
 * port never placed them (2026-11-30). Unlike {@link Lairs} nothing lives off them: they are only a biome, and an
 * oasis a hollow with water.
 *
 * <p>Per kind the land is cut into {@code cell}-block cells; each holds a patch with chance {@code chance}, its middle
 * drawn from the world seed and the cell and kept inside the cell by its reach, where the map's land at the middle and
 * round it ({@code radius}) is one of {@code on} and no road comes within {@code road_gap} blocks. A column within
 * {@code radius} (its edge ragged by {@code ragged}) is {@code biome}. With {@code bowl} the ground sinks towards
 * {@code bowl.floor} (a y under sea level, so water stands there) inside {@code bowl.pond} of the radius and climbs
 * smoothly back to the land at the edge, and the hills' noise fades out over the patch; with {@code flat} (0..1) the
 * hills are calmed by that much inside (a clearing for a village).
 *
 * <p>Kinds without a {@code biome} only shape the ground ({@code shape}: {@code dome} lone hills in Rohan, {@code mesa}
 * buttes in Harad, {@code pit} craters on Gorgoroth and Dagorlad), keeping the land's biome.
 *
 * <p>map.json: {@code "patches": {"near_harad_oasis": {"biome": "lotr_port:near_harad_oasis", "on": [...],
 * "cell": 1536, "chance": 0.45, "radius": 48, "ragged": 0.25, "road_gap": 24, "bowl": {"floor": 58, "pond": 0.4}}}}.
 */
public final class Patches {
    /** A shape a patch gives the ground: none, a rounded lone hill, a flat-topped mesa with stepped cliffs, a pit. */
    public enum Shape { NONE, DOME, MESA, PIT }

    /**
     * One kind of patch. {@code biome} is -1 for a kind that only shapes the ground and keeps the land's biome;
     * {@code shape} and {@code height} (blocks up for a dome or mesa, down for a pit) and {@code terraces} (a mesa's
     * cliff steps) shape it.
     */
    public record Kind(String name, int index, int biome, boolean[] on, int cell, double chance, int radius,
            double ragged, int roadGap, double floor, double pond, double flat, Shape shape, double height,
            int terraces) {
        int reach() {
            return (int) Math.ceil(radius * (1 + ragged)) + 1;
        }

        boolean bowl() {
            return pond > 0;
        }

        /** Whether it shapes the terrain (a hollow, calmer hills, a hill, a mesa, a pit). */
        boolean shapes() {
            return pond > 0 || flat > 0 || shape != Shape.NONE;
        }
    }

    /** One patch: its kind, middle and the number its shape comes from. */
    public record Patch(Kind kind, int x, int z, long seed) {
        public double distance(int bx, int bz) {
            double dx = bx - x;
            double dz = bz - z;
            return Math.sqrt(dx * dx + dz * dz);
        }

        /** The patch's edge in this direction (blocks from the middle), ragged by three waves. */
        double edge(int bx, int bz) {
            double a = Math.atan2(bz - z, bx - x);
            double wave = 0;
            for (int k = 2; k <= 4; k++) {
                wave += Math.sin(k * a + unit(seed, 30 + k) * Math.PI * 2) / k;
            }
            return kind.radius() * (1 + kind.ragged() * wave / 1.1);
        }

        public boolean contains(int bx, int bz) {
            double d = distance(bx, bz);
            return d <= kind.reach() && d <= edge(bx, bz);
        }

        /**
         * How much the hills' noise is calmed at a column: a bowl's {@link #depth}; else {@code flat} inside, easing
         * out over the outer 40% of the radius (a clearing's floor is gentler than the jungle round it).
         */
        double calm(int bx, int bz) {
            if (kind.bowl()) {
                return depth(bx, bz);
            }
            if (kind.shape() != Shape.NONE && kind.flat() <= 0) {
                double t = distance(bx, bz) / edge(bx, bz);
                double k = kind.shape() == Shape.MESA ? 1 : kind.shape() == Shape.PIT ? 0.8 : 0.45;
                return t >= 1 ? 0 : k * Math.min(1, (1 - t) / 0.3);
            }
            double t = distance(bx, bz) / edge(bx, bz);
            if (t >= 1) {
                return 0;
            }
            double s = Math.min(1, (1 - t) / 0.4);
            return kind.flat() * s * s * (3 - 2 * s);
        }

        /**
         * How much the shape lifts (or, a pit, lowers) the ground at a column, in blocks: a dome rounds up to its height
         * with a gentle foot; a mesa stands flat to 70% of its radius, then drops in {@code terraces} sheer steps to a
         * low skirt of scree; a pit falls to its depth in the middle with a low rim round its lip.
         */
        public double lift(int bx, int bz) {
            double t = distance(bx, bz) / edge(bx, bz);
            if (t >= 1.15) {
                return 0;
            }
            double h = kind.height();
            switch (kind.shape()) {
                case DOME -> {
                    if (t >= 1) {
                        return 0;
                    }
                    double k = 1 - t * t;
                    return h * k * k * (0.7 + 0.3 * k);
                }
                case MESA -> {
                    if (t < 0.7) {
                        return h;
                    }
                    if (t < 0.84) {
                        int n = Math.max(1, kind.terraces());
                        double x = 1 - (t - 0.7) / 0.14; // 1 at the top edge, 0 at the foot
                        double step = Math.floor(x * n) / n;
                        double inner = x * n - Math.floor(x * n); // a short slope at the back of each step
                        return h * (step + Math.max(0, inner - 0.8) * 5 / n) * 0.82 + h * 0.18;
                    }
                    if (t < 1) {
                        double x = 1 - (t - 0.84) / 0.16;
                        return h * 0.18 * x * x;
                    }
                    return 0;
                }
                case PIT -> {
                    if (t < 1) {
                        double k = 1 - t * t;
                        double rim = t > 0.75 ? Math.sin((t - 0.75) / 0.25 * Math.PI) : 0;
                        return -h * Math.pow(k, 1.5) + 0.18 * h * rim;
                    }
                    return 0.18 * h * Math.max(0, Math.sin((t - 0.75) / 0.25 * Math.PI)) * (1.15 - t) / 0.15;
                }
                default -> {
                    return 0;
                }
            }
        }

        /** How far into the hollow of a bowl a column is: 1 over the pond, falling smoothly to 0 at the edge. */
        double depth(int bx, int bz) {
            double t = distance(bx, bz) / edge(bx, bz);
            if (t >= 1) {
                return 0;
            }
            if (t <= kind.pond()) {
                return 1;
            }
            double s = (1 - t) / (1 - kind.pond());
            return s * s * (3 - 2 * s);
        }
    }

    private static final Patch NONE = new Patch(null, 0, 0, 0);

    private final List<Kind> kinds = new ArrayList<>();
    private final boolean[] onAny = new boolean[256];
    private final ThreadLocal<Cache> cache = ThreadLocal.withInitial(Cache::new);

    Patches(JsonObject json, List<MiddleEarthMap.Entry> biomes) {
        if (json == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            boolean[] on = new boolean[256];
            for (JsonElement b : o.getAsJsonArray("on")) {
                on[index(biomes, b.getAsString())] = true;
            }
            JsonObject bowl = o.has("bowl") ? o.getAsJsonObject("bowl") : null;
            JsonObject shape = o.has("shape") ? o.getAsJsonObject("shape") : null;
            Shape kindShape = shape == null ? Shape.NONE
                    : Shape.valueOf(shape.get("kind").getAsString().toUpperCase(java.util.Locale.ROOT));
            int biome = o.has("biome") ? index(biomes, o.get("biome").getAsString()) : -1;
            Kind kind = new Kind(e.getKey(), kinds.size(), biome, on,
                    o.get("cell").getAsInt(), o.get("chance").getAsDouble(), o.get("radius").getAsInt(),
                    o.has("ragged") ? o.get("ragged").getAsDouble() : 0,
                    o.has("road_gap") ? o.get("road_gap").getAsInt() : 0,
                    bowl == null ? 0 : bowl.get("floor").getAsDouble(),
                    bowl == null ? 0 : bowl.get("pond").getAsDouble(),
                    o.has("flat") ? o.get("flat").getAsDouble() : 0, kindShape,
                    shape == null ? 0 : shape.get("height").getAsDouble(),
                    shape != null && shape.has("terraces") ? shape.get("terraces").getAsInt() : 0);
            if (2 * kind.reach() >= kind.cell()) {
                throw new IllegalArgumentException("patch " + kind.name() + " reaches past its cell");
            }
            kinds.add(kind);
            for (int i = 0; i < 256; i++) {
                onAny[i] |= on[i];
            }
        }
    }

    private static int index(List<MiddleEarthMap.Entry> biomes, String id) {
        for (int i = 0; i < biomes.size(); i++) {
            if (biomes.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new IllegalArgumentException("patch biome " + id + " is not in the biome table");
    }

    /** Whether any kind may lie on this land biome. */
    boolean on(int land) {
        return onAny[land];
    }

    public List<Kind> kinds() {
        return List.copyOf(kinds);
    }

    /** The patch holding a column standing on land {@code land}, or null. */
    Patch at(MiddleEarthMap map, int x, int z, int land) {
        for (Kind k : kinds) {
            if (!k.on()[land]) {
                continue;
            }
            Patch p = cell(map, k, Math.floorDiv(x, k.cell()), Math.floorDiv(z, k.cell()));
            if (p != NONE && p.contains(x, z)) {
                return p;
            }
        }
        return null;
    }

    /** The patch that shapes the terrain (a bowl, calmer hills) within reach of a column (any land), or null. */
    Patch shapingAt(MiddleEarthMap map, int x, int z) {
        Patch best = null;
        double nearest = Double.MAX_VALUE;
        for (Kind k : kinds) {
            if (!k.shapes()) {
                continue;
            }
            Patch p = cell(map, k, Math.floorDiv(x, k.cell()), Math.floorDiv(z, k.cell()));
            if (p != NONE && p.distance(x, z) <= k.reach()) {
                double t = p.distance(x, z) / Math.max(1, p.edge(x, z));
                if (t < nearest) {
                    nearest = t;
                    best = p;
                }
            }
        }
        return best;
    }

    /** The patch of a kind planned in the cell holding a column, or null. */
    public Patch inCellOf(MiddleEarthMap map, Kind kind, int x, int z) {
        Patch p = cell(map, kind, Math.floorDiv(x, kind.cell()), Math.floorDiv(z, kind.cell()));
        return p == NONE ? null : p;
    }

    private Patch cell(MiddleEarthMap map, Kind kind, int cx, int cz) {
        long seed = MiddleEarthMap.seed();
        Cache c = cache.get();
        if (c.seed != seed) {
            java.util.Arrays.fill(c.values, null);
            c.seed = seed;
        }
        long key = MiddleEarthMap.mixHash(((long) cx << 32 | (cz & 0xFFFFFFFFL)) * 31 + kind.index());
        int slot = (int) (key & (Cache.SIZE - 1));
        if (c.values[slot] != null && c.keys[slot] == key) {
            return c.values[slot];
        }
        Patch p = plan(map, kind, cx, cz, seed);
        c.keys[slot] = key;
        c.values[slot] = p == null ? NONE : p;
        return c.values[slot];
    }

    /** Works out a cell's patch for a world seed from scratch; null if it has none. */
    Patch plan(MiddleEarthMap map, Kind kind, int cx, int cz, long seed) {
        long h = MiddleEarthMap.mixHash(cx * 0x9E3779B97F4A7C15L ^ cz * 0xC2B2AE3D27D4EB4FL
                ^ (kind.index() + 1) * 0x5041544348L ^ MiddleEarthMap.mixHash(seed ^ 0x50415443L));
        if (unit(h, 0) >= kind.chance()) {
            return null;
        }
        int margin = kind.reach();
        int x = cx * kind.cell() + margin + (int) (unit(h, 1) * (kind.cell() - 2 * margin));
        int z = cz * kind.cell() + margin + (int) (unit(h, 2) * (kind.cell() - 2 * margin));
        // the land all round it is what it may lie on (the map pixel, so rivers and beaches don't matter)
        int r = kind.reach();
        int[][] points = { { 0, 0 }, { r, 0 }, { -r, 0 }, { 0, r }, { 0, -r }, { r * 7 / 10, r * 7 / 10 },
                { -r * 7 / 10, r * 7 / 10 }, { r * 7 / 10, -r * 7 / 10 }, { -r * 7 / 10, -r * 7 / 10 } };
        for (int[] p : points) {
            if (!kind.on()[map.pixelBiomeAt(x + p[0], z + p[1])]) {
                return null;
            }
        }
        if (kind.roadGap() > 0 && Roads.get().distance(x, z) < r + kind.roadGap()) {
            return null;
        }
        return new Patch(kind, x, z, h);
    }

    private static final class Cache {
        static final int SIZE = 64;
        long seed = Long.MIN_VALUE;
        final long[] keys = new long[SIZE];
        final Patch[] values = new Patch[SIZE];
    }

    private static double unit(long h, int n) {
        return (MiddleEarthMap.mixHash(h + n * 0x632BE59BD9B4E019L) >>> 11) * 0x1.0p-53;
    }
}
