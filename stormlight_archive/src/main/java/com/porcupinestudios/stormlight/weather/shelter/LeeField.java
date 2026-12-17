package com.porcupinestudios.stormlight.weather.shelter;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;

/**
 * The storm shadow map of one world, free of Minecraft so it can be tested on its own (design:
 * docs/plans/highstorm-shelter.md). The storm blows from +x (the east). For each column of each chunk it holds:
 * <ul>
 * <li>{@code top}: the surface of the highest block that stops the wind (block y + 1);</li>
 * <li>{@code s}: the slope lee, swept east to west: {@code S(x) = max(T(x+1), min(S(x+1) - k, max(S(x+1, z±1)) + wrap))}.
 * An obstacle shelters {@code 1/k} blocks west for each block it stands above you; the wind wraps round thin things, so
 * the part carried from further east may stand at most {@code wrap} above its sideways neighbours;</li>
 * <li>{@code e}, {@code w}: the nearest high ground east and west, each fading {@code skim} a block. Between two rims
 * the wind skims over the hollow: the lee is held at {@code min(E, W) - 1};</li>
 * </ul>
 * and the lee line is {@code max(S, min(E, W) - 1)}: a point below it is sheltered. S and E only depend on columns east,
 * W only on columns west, so a change runs one way and stops where nothing changes: no cycles.
 *
 * <p>Chunks are added when they load ({@link #build}) and recomputed whole when marked dirty ({@link #process}); a chunk
 * whose edge values change marks the neighbours that read them. A neighbour not loaded reads as {@link Fallback}.
 */
public final class LeeField {
    /** The terrain's surface where no chunk is loaded (the height function), or NaN to repeat the nearest edge. */
    public interface Fallback {
        double top(int x, int z);
    }

    /** The tuning the sweep needs, in blocks. */
    public record Params(double k, double wrap, double skim) {}

    /** One chunk's columns, index {@code (z & 15) << 4 | (x & 15)}. */
    public static final class Chunk {
        public final short[] top = new short[256];
        final float[] s = new float[256];
        final float[] e = new float[256];
        final float[] w = new float[256];

        public float lee(int i) {
            return Math.max(s[i], Math.min(e[i], w[i]) - 1);
        }
    }

    private final Long2ObjectOpenHashMap<Chunk> chunks = new Long2ObjectOpenHashMap<>();
    private final LongLinkedOpenHashSet dirty = new LongLinkedOpenHashSet();
    private volatile Params params;
    private final Fallback fallback;
    private long recomputes;

    public LeeField(Params params, Fallback fallback) {
        this.params = params;
        this.fallback = fallback;
    }

    public void params(Params p) {
        this.params = p;
        for (long key : chunks.keySet()) {
            dirty.add(key);
        }
    }

    public static long key(int cx, int cz) {
        return (long) cx & 0xFFFFFFFFL | ((long) cz & 0xFFFFFFFFL) << 32;
    }

    private static int cx(long key) {
        return (int) key;
    }

    private static int cz(long key) {
        return (int) (key >>> 32);
    }

    public Chunk get(int cx, int cz) {
        return chunks.get(key(cx, cz));
    }

    public int size() {
        return chunks.size();
    }

    /** Chunks recomputed so far (for measuring). */
    public long recomputes() {
        return recomputes;
    }

    public Iterable<Long2ObjectMap.Entry<Chunk>> entries() {
        return chunks.long2ObjectEntrySet();
    }

    /** Adds (or replaces) a chunk with its column tops; it and its neighbours are computed at the next {@link #process}. */
    public Chunk build(int cx, int cz, short[] top) {
        Chunk c = new Chunk();
        System.arraycopy(top, 0, c.top, 0, 256);
        for (int i = 0; i < 256; i++) {
            c.s[i] = c.e[i] = c.w[i] = top[i];
        }
        chunks.put(key(cx, cz), c);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (chunks.containsKey(key(cx + dx, cz + dz))) {
                    dirty.add(key(cx + dx, cz + dz));
                }
            }
        }
        return c;
    }

    /** Forgets an unloaded chunk; neighbours keep what they read from it until they next change. */
    public void remove(int cx, int cz) {
        chunks.remove(key(cx, cz));
        dirty.remove(key(cx, cz));
    }

    /**
     * A column's top changed (a block that stops the wind was placed above it or its top block removed). The chunk is
     * recomputed, and so is each neighbour that reads that column's top directly.
     */
    public void topChanged(int x, int z, int newTop) {
        int cx = x >> 4;
        int cz = z >> 4;
        Chunk c = get(cx, cz);
        if (c == null) {
            return;
        }
        c.top[(z & 15) << 4 | (x & 15)] = (short) newTop;
        markDirty(cx, cz);
        if ((x & 15) == 0) {
            markDirty(cx - 1, cz);
        }
        if ((x & 15) == 15) {
            markDirty(cx + 1, cz);
        }
    }

    public void markDirty(int cx, int cz) {
        if (chunks.containsKey(key(cx, cz))) {
            dirty.add(key(cx, cz));
        }
    }

    public int pending() {
        return dirty.size();
    }

    /** Recomputes up to {@code budget} dirty chunks, east ones first where it can; how many it did. */
    public int process(int budget) {
        int done = 0;
        while (done < budget && !dirty.isEmpty()) {
            long key = dirty.removeFirstLong();
            Chunk c = chunks.get(key);
            if (c != null) {
                recompute(cx(key), cz(key), c);
                done++;
            }
        }
        return done;
    }

    /** The lee line over a column, in blocks (the terrain's surface where no chunk is held). */
    public double lee(int x, int z) {
        Chunk c = get(x >> 4, z >> 4);
        if (c == null) {
            double f = fallback.top(x, z);
            return Double.isNaN(f) ? Double.NEGATIVE_INFINITY : f;
        }
        return c.lee((z & 15) << 4 | (x & 15));
    }

    /** The top of what stops the wind in a column (block y + 1), or NaN if not held. */
    public double top(int x, int z) {
        Chunk c = get(x >> 4, z >> 4);
        if (c == null) {
            return fallback.top(x, z);
        }
        return c.top[(z & 15) << 4 | (x & 15)];
    }

    // ---- the sweep ----

    private static final float UNKNOWN = Float.NaN;

    private void recompute(int cx, int cz, Chunk c) {
        recomputes++;
        Params p = params;
        float k = (float) p.k();
        float wrap = (float) p.wrap();
        float skim = (float) p.skim();
        Chunk east = get(cx + 1, cz);
        Chunk west = get(cx - 1, cz);
        Chunk north = get(cx, cz - 1);
        Chunk south = get(cx, cz + 1);
        Chunk ne = get(cx + 1, cz - 1);
        Chunk se = get(cx + 1, cz + 1);
        int bx = cx << 4;
        int bz = cz << 4;
        float[] s = new float[256];
        float[] e = new float[256];
        float[] w = new float[256];
        // East to west: S and E from the column at x + 1.
        for (int lx = 15; lx >= 0; lx--) {
            for (int lz = 0; lz < 16; lz++) {
                int i = lz << 4 | lx;
                float t1;
                float s1;
                float e1;
                if (lx < 15) {
                    int j = i + 1;
                    t1 = c.top[j];
                    s1 = s[j];
                    e1 = e[j];
                } else if (east != null) {
                    int j = lz << 4;
                    t1 = east.top[j];
                    s1 = east.s[j];
                    e1 = east.e[j];
                } else {
                    t1 = edge(bx + 16, bz + lz, c.top[i]);
                    s1 = t1;
                    e1 = t1;
                }
                float carried = s1 - k;
                float sideN = sAt(lx + 1, lz - 1, s, c, east, north, ne, south, se);
                float sideS = sAt(lx + 1, lz + 1, s, c, east, north, ne, south, se);
                float side = Float.isNaN(sideN) ? sideS : Float.isNaN(sideS) ? sideN : Math.max(sideN, sideS);
                if (!Float.isNaN(side)) {
                    carried = Math.min(carried, side + wrap);
                }
                s[i] = Math.max(t1, carried);
                e[i] = Math.max(t1, e1 - skim);
            }
        }
        // West to east: W from the column at x - 1.
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int i = lz << 4 | lx;
                float t1;
                float w1;
                if (lx > 0) {
                    t1 = c.top[i - 1];
                    w1 = w[i - 1];
                } else if (west != null) {
                    int j = lz << 4 | 15;
                    t1 = west.top[j];
                    w1 = west.w[j];
                } else {
                    t1 = edge(bx - 1, bz + lz, c.top[i]);
                    w1 = t1;
                }
                w[i] = Math.max(t1, w1 - skim);
            }
        }
        // Who reads what changed: the west chunk reads column 0's S and E, the east chunk column 15's W, the north and
        // south chunks rows 0 and 15's S (wrap, one column east, so the diagonal west chunks too).
        boolean toWest = false;
        boolean toEast = false;
        boolean toNorth = false;
        boolean toSouth = false;
        for (int lz = 0; lz < 16; lz++) {
            int i0 = lz << 4;
            int i15 = i0 | 15;
            toWest |= s[i0] != c.s[i0] || e[i0] != c.e[i0];
            toEast |= w[i15] != c.w[i15];
        }
        for (int lx = 0; lx < 16; lx++) {
            toNorth |= s[lx] != c.s[lx];
            toSouth |= s[15 << 4 | lx] != c.s[15 << 4 | lx];
        }
        boolean nwCorner = s[0] != c.s[0];
        boolean swCorner = s[15 << 4] != c.s[15 << 4];
        System.arraycopy(s, 0, c.s, 0, 256);
        System.arraycopy(e, 0, c.e, 0, 256);
        System.arraycopy(w, 0, c.w, 0, 256);
        if (toWest) {
            markDirty(cx - 1, cz);
        }
        if (toEast) {
            markDirty(cx + 1, cz);
        }
        if (toNorth) {
            markDirty(cx, cz - 1);
        }
        if (toSouth) {
            markDirty(cx, cz + 1);
        }
        if (nwCorner) {
            markDirty(cx - 1, cz - 1);
        }
        if (swCorner) {
            markDirty(cx - 1, cz + 1);
        }
    }

    /** The terrain's top just outside a chunk with no neighbour loaded: the fallback, else the chunk's own edge. */
    private float edge(int x, int z, float own) {
        double f = fallback.top(x, z);
        return Double.isNaN(f) ? own : (float) f;
    }

    /** S at a column relative to the chunk (x 0-16, z -1-16), from this pass where it is inside, else stored; NaN unknown. */
    private static float sAt(int lx, int lz, float[] fresh, Chunk c, Chunk east, Chunk north, Chunk ne, Chunk south,
            Chunk se) {
        boolean inX = lx < 16;
        if (lz >= 0 && lz < 16) {
            if (inX) {
                return fresh[lz << 4 | lx];
            }
            return east == null ? UNKNOWN : east.s[lz << 4];
        }
        Chunk side = lz < 0 ? (inX ? north : ne) : (inX ? south : se);
        if (side == null) {
            return UNKNOWN;
        }
        int z = lz & 15;
        return side.s[z << 4 | (inX ? lx : 0)];
    }

    /** Every held chunk's key (for audits and rebuilds). */
    public long[] keys() {
        long[] out = new long[chunks.size()];
        int n = 0;
        for (LongIterator it = chunks.keySet().iterator(); it.hasNext();) {
            out[n++] = it.nextLong();
        }
        return out;
    }

    public static int keyX(long key) {
        return cx(key);
    }

    public static int keyZ(long key) {
        return cz(key);
    }
}
