package com.porcupinestudios.stormlight.client.spren;

/**
 * The figures of the spren that have no body, as lines on a flat unit disc: a Cryptic's pattern and the cracks an
 * ashspren grows through. Plain geometry with no game classes, so it can be drawn and looked at outside the game
 * ({@code SprenShapesTest} writes pictures to {@code build/spren-preview/}).
 */
public final class SprenShapes {
    /** Takes one line: its ends, how wide it is (1 the usual) and how strong (0 to 1). */
    @FunctionalInterface
    public interface Lines {
        void line(double x0, double y0, double x1, double y1, double width, double strength);
    }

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

    private static int pick(long seed, int i, int from, int to) {
        return from + (int) (hash(seed, i) * (to - from + 1));
    }

    private static double smooth(double f) {
        return f * f * (3 - 2 * f);
    }

    /** How long one figure lasts before it has turned into the next, in units of {@code t}. */
    private static final double FIGURE = 3.0;

    /**
     * A Cryptic's pattern at time {@code t} (seconds, about): stars within stars, with smaller figures turning on every
     * point, always on the way from one figure to the next.
     */
    public static void pattern(long seed, double t, Lines out) {
        double at = t / FIGURE;
        int k = (int) Math.floor(at);
        double f = smooth(at - k);
        figure(seed, k, t, 1 - f, 0.82 + 0.18 * (1 - f), out);
        figure(seed, k + 1, t, f, 0.82 + 0.18 * f, out);
    }

    private static void figure(long seed, int k, double t, double strength, double size, Lines out) {
        if (strength < 0.04) {
            return;
        }
        long s = seed * 31 + k;
        int n = pick(s, 0, 5, 9);
        int skip = pick(s, 1, 2, (n - 1) / 2);
        int innerSkip = pick(s, 2, 1, (n - 1) / 2);
        int m = pick(s, 3, 3, 5);
        double turn = t * (hash(s, 4) < 0.5 ? 0.35 : -0.35) + hash(s, 5) * 6;
        double inner = 0.38 + 0.2 * hash(s, 6);
        double small = 0.16 + 0.1 * hash(s, 7);
        double[] ox = new double[n];
        double[] oy = new double[n];
        double[] ix = new double[n];
        double[] iy = new double[n];
        for (int i = 0; i < n; i++) {
            double a = turn + i * 2 * Math.PI / n;
            double r = size * (0.76 + 0.06 * Math.sin(t * 1.3 + i * 2 * Math.PI * innerSkip / n));
            ox[i] = Math.cos(a) * r;
            oy[i] = Math.sin(a) * r;
            double b = -turn * 1.6 + (i + 0.5) * 2 * Math.PI / n;
            double q = size * inner * (1 + 0.18 * Math.sin(t * 1.9 + i * 2 * Math.PI * skip / n));
            ix[i] = Math.cos(b) * q;
            iy[i] = Math.sin(b) * q;
        }
        for (int i = 0; i < n; i++) {
            int j = (i + skip) % n;
            out.line(ox[i], oy[i], ox[j], oy[j], 1.2, strength);
            j = (i + innerSkip) % n;
            out.line(ix[i], iy[i], ix[j], iy[j], 0.9, strength);
            out.line(ox[i], oy[i], ix[(i + 1) % n], iy[(i + 1) % n], 0.6, strength * 0.7);
            // the same figure again, smaller, on each point
            double spin = -turn * 3 + i;
            for (int c = 0; c < m; c++) {
                double a = spin + c * 2 * Math.PI / m;
                double b = spin + (c + 1) * 2 * Math.PI / m;
                double r = size * small;
                double x0 = ox[i] + Math.cos(a) * r;
                double y0 = oy[i] + Math.sin(a) * r;
                double x1 = ox[i] + Math.cos(b) * r;
                double y1 = oy[i] + Math.sin(b) * r;
                out.line(x0, y0, x1, y1, 0.7, strength * 0.9);
                double h = 0.45; // and once more inside it
                out.line(ox[i] + (x0 - ox[i]) * h, oy[i] + (y0 - oy[i]) * h, (x0 + x1) / 2, (y0 + y1) / 2, 0.5, strength * 0.7);
            }
        }
    }

    /** A dead Cryptic's pattern: one figure stopped, bent and jagged, with its middle scraped through. */
    public static void brokenPattern(long seed, Lines out) {
        int[] i = {0};
        figure(seed, 0, 0, 1, 1, (x0, y0, x1, y1, w, s) -> {
            int c = i[0]++;
            double mx = (x0 + x1) / 2 + (hash(seed, c * 3) - 0.5) * 0.2;
            double my = (y0 + y1) / 2 + (hash(seed, c * 3 + 1) - 0.5) * 0.2;
            out.line(x0, y0, mx, my, w, s);
            if (hash(seed, c * 3 + 2) > 0.25) {
                out.line(mx, my, x1, y1, w, s);
            }
        });
        for (int c = 0; c < 14; c++) {
            double x = (hash(seed, 500 + c) - 0.5) * 0.5;
            double y = (hash(seed, 600 + c) - 0.5) * 0.4;
            double l = 0.15 + 0.3 * hash(seed, 700 + c);
            out.line(x - l, y - l * 0.7, x + l, y + l * 0.7 + (hash(seed, 800 + c) - 0.5) * 0.2, 1.3, 1);
        }
    }

    /**
     * Cracks branching out from the middle like a tree seen from above. {@code growth} (0 to 1) is how far they have
     * got. A line's strength is how fresh it is: 1 at the burning tips, falling toward the middle.
     */
    public static void cracks(long seed, double growth, Lines out) {
        int arms = 4 + (int) (hash(seed, 0) * 3);
        for (int a = 0; a < arms; a++) {
            double angle = (a + 0.6 * hash(seed, a + 1)) * 2 * Math.PI / arms;
            branch(seed * 131 + a, 0, 0, angle, 0, 1.6, growth, 0, out);
        }
    }

    private static void branch(long seed, double x, double y, double angle, double from, double width, double growth,
            int depth, Lines out) {
        double at = from;
        for (int i = 0; at < 1 && at < growth; i++) {
            double step = 0.07 + 0.06 * hash(seed, i * 5);
            double part = Math.min(1, (growth - at) / step); // the tip is still on its way
            double bend = angle + (hash(seed, i * 5 + 1) - 0.5) * 1.5;
            double x1 = x + Math.cos(bend) * step * part;
            double y1 = y + Math.sin(bend) * step * part;
            out.line(x, y, x1, y1, width * (1.05 - at), Math.max(0, 1 - (growth - at) * 1.6));
            if (part < 1) {
                return;
            }
            x = x1;
            y = y1;
            at += step;
            if (depth < 3 && hash(seed, i * 5 + 2) < 0.42) {
                double off = (hash(seed, i * 5 + 3) < 0.5 ? -1 : 1) * (0.5 + 0.5 * hash(seed, i * 5 + 4));
                branch(seed * 131 + i + 7, x, y, angle + off, at + 0.08, width * 0.65, growth, depth + 1, out);
            }
        }
    }
}
