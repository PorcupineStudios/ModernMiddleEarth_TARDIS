package com.porcupinestudios.stormlight.client.spren;

/**
 * A Cryptic's pattern, whole and broken, and the wheel it has for a head, in pixels on a square grid. Plain numbers with
 * no game classes, so they can be drawn and looked at outside the game ({@code SprenShapesTest} writes pictures to
 * {@code build/spren-preview/}).
 */
public final class SprenShapes {
    /** Pixels across a pattern lying on the blocks. */
    public static final int PATTERN = 21;
    /** Pixels across a Cryptic's head. */
    public static final int WHEEL = 17;
    private static final double FRAMES = 6; // a second: it moves as Minecraft's animated textures do

    private SprenShapes() {
    }

    /** A number from 0 to 1 for a seed and an index, always the same. */
    static double hash(long seed, int i) {
        long h = seed * 0x9E3779B97F4A7C15L + i * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53;
    }

    /** How far a point (radius, angle) is from the nearest of {@code n} arms; an arm is bent by {@code bend} at its tip. */
    private static double arm(double r, double a, int n, double turn, double bend) {
        double p = (a - turn - bend * r) * n / (2 * Math.PI);
        return Math.abs(p - Math.round(p)) * 2 * Math.PI * r / n / Math.hypot(1, bend * r); // square to the arm, or a slanting one breaks into dots
    }

    /**
     * A Cryptic's pattern at time {@code t} (seconds): eight arms curling out from the middle, four of them great and four
     * thin, each thin one with a bar across it. It is never still: the arms turn, wind and unwind. By row
     * and column, how solid each pixel is, 0 to 1; under 0.5 is smoke.
     */
    public static double[][] pattern(long seed, double t) {
        double at = Math.floor(t * FRAMES) / FRAMES;
        double hand = hash(seed, 1) < 0.5 ? -1 : 1;
        double turn = hand * at * 0.16 + hash(seed, 2) * 6;
        double wind = hand * (1.9 + 0.7 * Math.sin(at * 0.37 + hash(seed, 3) * 6));
        double pulse = 0.5 + 0.5 * Math.sin(at * 0.9);
        double half = PATTERN / 2.0;
        double px = 1 / half;
        double[][] out = new double[PATTERN][PATTERN];
        for (int j = 0; j < PATTERN; j++) {
            for (int i = 0; i < PATTERN; i++) {
                double x = (i + 0.5 - half) * px;
                double y = (j + 0.5 - half) * px;
                double r = Math.hypot(x, y);
                double a = Math.atan2(y, x);
                if (r > 0.99) {
                    continue;
                }
                double great = arm(r, a, 4, turn, wind);
                double small = arm(r, a, 4, turn + Math.PI / 4, wind * 0.8);
                if (r < px * 1.2 || great < px * (0.7 - 0.15 * r) || r > 0.30 && r < 0.80 && small < px * 0.5
                        || r > 0.62 && r < 0.62 + px * (1 + 0.4 * pulse) && small < px * 1.1) {
                    out[j][i] = 1;
                } else if (r < 0.85 && great < px * (1.3 - 0.4 * r)) {
                    out[j][i] = 0.25 * (1 - r * 0.6);
                }
            }
        }
        return out;
    }

    /** What a Cryptic has for a head: long arms curling away like a wheel turning, thorned, and a rosette in the middle. */
    public static double[][] wheel(long seed, double t) {
        double at = Math.floor(t * FRAMES) / FRAMES;
        double hand = hash(seed, 1) < 0.5 ? -1 : 1;
        double turn = hand * at * 0.25;
        double half = WHEEL / 2.0;
        double px = 1 / half;
        double[][] out = new double[WHEEL][WHEEL];
        for (int j = 0; j < WHEEL; j++) {
            for (int i = 0; i < WHEEL; i++) {
                double x = (i + 0.5 - half) * px;
                double y = (j + 0.5 - half) * px;
                double r = Math.hypot(x, y);
                double a = Math.atan2(y, x);
                if (r > 0.99) {
                    continue;
                }
                double arms = arm(r, a, 8, turn, hand * (1.3 + 0.3 * Math.sin(at * 0.5)));
                double petals = arm(r, a, 8, -turn, -hand * 0.8);
                if (r < px * 0.6 || r > 0.22 && arms < px * 0.52 || r > 0.62 && r < 0.62 + px && arms < px) {
                    out[j][i] = 1;
                } else if (r > px && r < 0.46 && petals < px * 0.55) {
                    out[j][i] = 0.7;
                }
            }
        }
        return out;
    }

    /** A dead one's: stopped, whole rows of it slipped aside and the middle scraped through. */
    public static double[][] broken(long seed, double[][] whole) {
        int n = whole.length;
        double[][] out = new double[n][n];
        for (int j = 0; j < n; j++) {
            int slip = hash(seed, 700 + j / 2) < 0.5 ? (int) (hash(seed, 800 + j / 2) * 5) - 2 : 0;
            for (int i = 0; i < n; i++) {
                int from = i - slip;
                boolean scraped = Math.abs(i - j + (hash(seed, 900 + j) - 0.5) * 2) < 1.4 && Math.abs(j - n / 2) < n / 3;
                out[j][i] = scraped || from < 0 || from >= n || hash(seed, 1000 + j * n + i) < 0.18 ? 0 : whole[j][from];
            }
        }
        return out;
    }
}
