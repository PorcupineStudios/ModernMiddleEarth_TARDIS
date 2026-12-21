package com.porcupinestudios.stormlight.world;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.util.Mth;

/**
 * No rock floats on the Shattered Plains (used by {@link PlainsSupport}, density function
 * {@code stormlight_archive:plains_support}). The chasm walls'
 * overhangs, strata, swaying slot canyons and bridges are shaped column by column, so now and then a lump of rock comes
 * loose from everything under it. This finds those lumps and takes them away: the final density is
 * {@code min(interpolated(roshar_density), plains_support)}, and this gives {@code -1} at a block of loose rock and
 * {@link PlainsSupport#KEEP} everywhere else.
 * <p>
 * It works in tiles of {@value #TILE} blocks square. For a tile it rebuilds the rock exactly as the game will have it
 * (the density at cell corners every {@value #CELL} blocks, interpolated between them as Minecraft does), over the
 * tile and {@value #MARGIN} blocks round it, and floods out from the solid rock under the chasm floors through block
 * faces; rock the flood never reaches is loose. Rock that reaches the edge of that window counts as held, since it may
 * be held up outside it. Where rock that only the window's sides hold reaches into the tile, the window is widened
 * (to {@value #MAX_MARGIN} blocks round the tile) before it is judged, so a slab that just reaches the window's edge is
 * not taken as held. Where every column in the window only ever gets less solid going up (all of
 * the plains away from the chasms), nothing can be loose and the flood is skipped. Tiles are kept, a few hundred at a
 * time, for the current world seed.
 */
public final class LooseRock {
    private LooseRock() {
    }

    static final int TILE = 32;
    static final int MARGIN = 16;
    static final int MAX_MARGIN = 64;
    static final int CELL = 4;
    private static final int CACHED_TILES = 512;

    /** One tile's loose rock: a bit per block of the tile from {@code y0} for {@code height} blocks, or none. */
    record Tile(int y0, int height, long[] loose) {
        static final Tile NONE = new Tile(0, 0, null);

        boolean isLoose(int lx, int y, int lz) {
            if (loose == null || y < y0 || y >= y0 + height) {
                return false;
            }
            int i = ((y - y0) * TILE + lz) * TILE + lx;
            return (loose[i >>> 6] & 1L << (i & 63)) != 0;
        }
    }

    private static final Object LOCK = new Object();
    private static ShatteredPlains cachedFor;
    private static final Map<Long, Tile> TILES = new LinkedHashMap<>(CACHED_TILES, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Tile> eldest) {
            return size() > CACHED_TILES;
        }
    };

    /** Whether the block at x, y, z would be rock that nothing holds up (and so is left out). */
    public static boolean loose(int x, int y, int z) {
        ShatteredPlains plains = ShatteredPlains.current();
        RosharMap map = RosharMap.get();
        if (!plains.near(map.unwrapX(x), z)) {
            return false;
        }
        return tile(plains, Math.floorDiv(x, TILE), Math.floorDiv(z, TILE))
                .isLoose(Math.floorMod(x, TILE), y, Math.floorMod(z, TILE));
    }

    static Tile tile(ShatteredPlains plains, int tx, int tz) {
        long key = (long) tx << 32 | (tz & 0xFFFFFFFFL);
        synchronized (LOCK) {
            if (cachedFor != plains) {
                TILES.clear();
                cachedFor = plains;
            }
            Tile t = TILES.get(key);
            if (t != null) {
                return t;
            }
        }
        Tile t = build(plains, tx, tz); // outside the lock: two threads may both build a tile, and agree
        synchronized (LOCK) {
            if (cachedFor == plains) {
                TILES.put(key, t);
            }
        }
        return t;
    }

    /** The rock as the game has it: {@link RosharRock} at cell corners, interpolated between them. */
    static Tile build(ShatteredPlains plains, int tx, int tz) {
        Tile t = null;
        for (int margin = MARGIN; t == null; margin *= 2) {
            t = build(plains, tx, tz, margin, margin >= MAX_MARGIN);
        }
        return t;
    }

    /** One tile's loose rock with {@code margin} blocks round it, or null when that is too narrow to tell. */
    private static Tile build(ShatteredPlains plains, int tx, int tz, int margin, boolean last) {
        RosharMap map = RosharMap.get();
        final int WINDOW = TILE + 2 * margin;
        final int MARGIN = margin;
        int ox = tx * TILE - MARGIN, oz = tz * TILE - MARGIN; // a multiple of CELL
        int corners = WINDOW / CELL + 1;
        double lowBase = Double.MAX_VALUE, highBase = -Double.MAX_VALUE;
        for (int k = 0; k < corners; k++) {
            for (int i = 0; i < corners; i++) {
                double b = map.baseSurfaceAt(ox + i * CELL, oz + k * CELL);
                lowBase = Math.min(lowBase, b);
                highBase = Math.max(highBase, b);
            }
        }
        int y0 = Math.floorDiv((int) Math.floor(lowBase - plains.maxDepth()) - 8, CELL) * CELL;
        int y1 = Math.floorDiv((int) Math.ceil(highBase + plains.maxRise()) + 8, CELL) * CELL + CELL;
        int layers = (y1 - y0) / CELL + 1;
        double[] d = new double[corners * corners * layers];
        boolean monotone = true;
        for (int k = 0; k < corners; k++) {
            for (int i = 0; i < corners; i++) {
                double below = Double.MAX_VALUE;
                for (int j = 0; j < layers; j++) {
                    double v = RosharRock.at(ox + i * CELL, y0 + j * CELL, oz + k * CELL);
                    d[(j * corners + k) * corners + i] = v;
                    if (v > below + 1e-9) {
                        monotone = false;
                    }
                    below = v;
                }
            }
        }
        if (monotone) {
            return Tile.NONE; // every column is solid from the bottom up to one height: nothing is loose
        }
        int height = y1 - y0;
        boolean[] rock = new boolean[WINDOW * WINDOW * height];
        for (int y = 0; y < height; y++) {
            int j = y / CELL;
            double fy = (y % CELL) / (double) CELL;
            for (int z = 0; z < WINDOW; z++) {
                int k = z / CELL;
                double fz = (z % CELL) / (double) CELL;
                for (int x = 0; x < WINDOW; x++) {
                    int i = x / CELL;
                    double fx = (x % CELL) / (double) CELL;
                    double v = Mth.lerp3(fx, fy, fz,
                            corner(d, corners, i, j, k), corner(d, corners, i + 1, j, k),
                            corner(d, corners, i, j + 1, k), corner(d, corners, i + 1, j + 1, k),
                            corner(d, corners, i, j, k + 1), corner(d, corners, i + 1, j, k + 1),
                            corner(d, corners, i, j + 1, k + 1), corner(d, corners, i + 1, j + 1, k + 1));
                    rock[(y * WINDOW + z) * WINDOW + x] = v > 0;
                }
            }
        }
        boolean[] held = holdUp(rock, WINDOW, height);
        if (!last) {
            // rock the sides hold but the ground doesn't, reaching the tile: the window may cut a loose slab, widen it
            boolean[] grounded = holdUp(rock, WINDOW, height, false);
            for (int y = 0; y < height; y++) {
                for (int z = 0; z < TILE; z++) {
                    for (int x = 0; x < TILE; x++) {
                        int w = (y * WINDOW + z + MARGIN) * WINDOW + x + MARGIN;
                        if (rock[w] && !grounded[w]) {
                            return null;
                        }
                    }
                }
            }
        }
        long[] loose = new long[(TILE * TILE * height + 63) / 64];
        boolean any = false;
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < TILE; z++) {
                for (int x = 0; x < TILE; x++) {
                    int w = (y * WINDOW + z + MARGIN) * WINDOW + x + MARGIN;
                    if (rock[w] && !held[w]) {
                        int i = (y * TILE + z) * TILE + x;
                        loose[i >>> 6] |= 1L << (i & 63);
                        any = true;
                    }
                }
            }
        }
        return any ? new Tile(y0, height, loose) : Tile.NONE;
    }

    private static double corner(double[] d, int corners, int i, int j, int k) {
        return d[(j * corners + k) * corners + i];
    }

    /**
     * Which rock is held: flooded through block faces from the bottom layer and from rock on the window's sides.
     * {@code rock} is x fastest, then z, then y, {@code size} square.
     */
    public static boolean[] holdUp(boolean[] rock, int size, int height) {
        return holdUp(rock, size, height, true);
    }

    /** {@link #holdUp(boolean[], int, int)}, with or without the window's sides holding rock. */
    static boolean[] holdUp(boolean[] rock, int size, int height, boolean sides) {
        boolean[] held = new boolean[rock.length];
        int[] queue = new int[rock.length];
        int head = 0, tail = 0;
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    int idx = (y * size + z) * size + x;
                    boolean edge = y == 0 || sides && (x == 0 || z == 0 || x == size - 1 || z == size - 1);
                    if (edge && rock[idx]) {
                        held[idx] = true;
                        queue[tail++] = idx;
                    }
                }
            }
        }
        int layer = size * size;
        while (head < tail) {
            int idx = queue[head++];
            int x = idx % size, z = (idx / size) % size, y = idx / layer;
            if (x > 0) tail = visit(rock, held, queue, tail, idx - 1);
            if (x < size - 1) tail = visit(rock, held, queue, tail, idx + 1);
            if (z > 0) tail = visit(rock, held, queue, tail, idx - size);
            if (z < size - 1) tail = visit(rock, held, queue, tail, idx + size);
            if (y > 0) tail = visit(rock, held, queue, tail, idx - layer);
            if (y < height - 1) tail = visit(rock, held, queue, tail, idx + layer);
        }
        return held;
    }

    private static int visit(boolean[] rock, boolean[] held, int[] queue, int tail, int n) {
        if (rock[n] && !held[n]) {
            held[n] = true;
            queue[tail++] = n;
        }
        return tail;
    }
}
