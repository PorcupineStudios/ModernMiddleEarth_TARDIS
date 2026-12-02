package com.porcupinestudios.lotrport.world.delve;

/**
 * A map fragment of a delve, without the game: a {@code size} x {@code size} square of one level around a spot, each
 * pixel {@code step} blocks, as {@link DelvePlan#chart} codes, with the parchment torn away round the edges (-1).
 * {@code DelveMapFunction} paints it onto a vanilla map; the harness and tests can look at it directly.
 */
public final class DelveMap {
    /** Torn off: nothing drawn. */
    public static final byte TORN = -1;

    public final int level;
    public final int x0;
    public final int z0;
    public final int step;
    public final int size;
    public final byte[] pixels;

    private DelveMap(int level, int x0, int z0, int step, int size, byte[] pixels) {
        this.level = level;
        this.x0 = x0;
        this.z0 = z0;
        this.step = step;
        this.size = size;
        this.pixels = pixels;
    }

    /**
     * The fragment of the level at {@code y} over the square whose first pixel's corner is ({@code x0}, {@code z0}),
     * or null if {@code y} is on no level. The piece kept is a ragged blob between the spot ({@code x}, {@code z})
     * and the square's middle,
     * about {@code coverage} of the square across (1: the whole square, ragged only at its edge), its outline from
     * {@code salt} so no two fragments tear alike.
     */
    public static DelveMap of(DelvePlan plan, int x, int y, int z, int x0, int z0, int step, int size,
            double coverage, long salt) {
        int level = plan.levelAt(y);
        if (level < 0) {
            return null;
        }
        byte[] px = plan.chart(level, x0, z0, step, size);
        // the blob's middle: halfway from the square's middle to the spot, so a spot near a corner still gets a fair
        // piece of map round it
        double ci = (size / 2.0 + (x - x0) / (double) step) / 2;
        double cj = (size / 2.0 + (z - z0) / (double) step) / 2;
        double radius = coverage * size / 2;
        long seed = Rng.mix(plan.seed ^ salt);
        for (int j = 0; j < size; j++) {
            for (int i = 0; i < size; i++) {
                double d = Math.hypot(i - ci, j - cj);
                double angle = Math.atan2(j - cj, i - ci);
                // a ragged edge: a wobble round the outline plus a finer fray
                double wobble = Rng.noise(seed, Math.cos(angle) * 3, 0, Math.sin(angle) * 3, 1) - 0.5;
                double fray = Rng.noise(seed + 1, i, 0, j, 3) - 0.5;
                double edge = Math.min(i, Math.min(j, Math.min(size - 1 - i, size - 1 - j)));
                if (d > radius * (1 + 0.6 * wobble) + fray * 6 || edge + fray * 4 < 1) {
                    px[j * size + i] = TORN;
                }
            }
        }
        return new DelveMap(level, x0, z0, step, size, px);
    }

    /** The level's name in the spec ("level_7"), for the fragment's label. */
    public static String levelName(DelvePlan plan, int level) {
        return plan.spec.levels.get(level).name();
    }

    /** Pixels of a code (tests). */
    public int count(byte code) {
        int n = 0;
        for (byte b : pixels) {
            if (b == code) {
                n++;
            }
        }
        return n;
    }
}
