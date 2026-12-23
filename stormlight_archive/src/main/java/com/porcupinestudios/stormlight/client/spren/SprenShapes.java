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

    /**
     * A Cryptic's pattern at time {@code t} (seconds, about): a wheel of curling arms, ribbed like ferns, with thin
     * beaded stems between them that end in spirals. It is never still: the arms wind and unwind, a wave runs along
     * them, the spirals roll up and open. A wide faint line is smoke, for the shading behind the drawn ones.
     */
    public static void pattern(long seed, double t, Lines out) {
        int n = pick(seed, 0, 7, 9);
        double hand = hash(seed, 1) < 0.5 ? -1 : 1;
        double spin = hand * t * 0.12 + hash(seed, 2) * 6;
        double wind = 0.95 + 0.35 * Math.sin(t * 0.37 + hash(seed, 3) * 6);
        for (int i = 0; i < n; i++) {
            double at = spin + i * 2 * Math.PI / n;
            // a great arm: an S, thick in its first half
            int steps = 9;
            double[] px = new double[steps + 1];
            double[] py = new double[steps + 1];
            double reach = 0.90 + 0.08 * Math.sin(t * 0.8 + i * 2.4);
            for (int k = 0; k <= steps; k++) {
                double f = k / (double) steps;
                double a = at + hand * wind * (1.15 * Math.sin(f * 2.6) - 0.45 * f * f) + 0.07 * Math.sin(t * 1.7 - f * 6 + i * 1.3);
                px[k] = Math.cos(a) * reach * f;
                py[k] = Math.sin(a) * reach * f;
            }
            for (int k = 0; k < steps; k++) {
                double f = (k + 0.5) / steps;
                out.line(px[k], py[k], px[k + 1], py[k + 1], 0.8 + 2.6 * Math.sin(Math.PI * Math.min(1, f * 1.15)) * (1 - f * 0.6), 1);
                double dx = px[k + 1] - px[k];
                double dy = py[k + 1] - py[k];
                double l = Math.max(1e-6, Math.hypot(dx, dy));
                double sx = -dy / l * hand;
                double sy = dx / l * hand;
                if (k > 1) { // ribs off its hollow side, bent toward the tip
                    double rib = 0.17 * Math.sin(Math.PI * Math.min(1, f * 1.05)) * (0.85 + 0.15 * Math.sin(t * 2 + k + i));
                    double mx = px[k] + sx * rib * 0.6 + dx / l * rib * 0.12;
                    double my = py[k] + sy * rib * 0.6 + dy / l * rib * 0.12;
                    out.line(px[k], py[k], mx, my, 0.55, 0.8);
                    out.line(mx, my, px[k] + sx * rib + dx / l * rib * 0.5, py[k] + sy * rib + dy / l * rib * 0.5, 0.4, 0.7);
                }
                if (k > 0 && k % 2 == 1 && k < steps - 1) { // the smoke
                    out.line(px[k] + sx * 0.06, py[k] + sy * 0.06, px[k + 2] + sx * 0.05, py[k + 2] + sy * 0.05, 11 * (1 - f * 0.8), 0.18 * (1 - f));
                }
            }
            // a thin stem between two arms, beads along it and a spiral at its end
            double b = at + Math.PI / n + hand * 0.10 * Math.sin(t * 0.6 + i);
            double x = 0;
            double y = 0;
            for (int k = 1; k <= 5; k++) {
                double f = k / 5.0;
                double a = b + hand * wind * 0.55 * f;
                double nx = Math.cos(a) * 0.66 * f;
                double ny = Math.sin(a) * 0.66 * f;
                out.line(x, y, nx, ny, 1.3 - 0.8 * f, 0.9);
                if (k > 2) {
                    double bx = nx - Math.sin(a) * 0.035 * hand;
                    double by = ny + Math.cos(a) * 0.035 * hand;
                    out.line(bx - 0.012, by, bx + 0.012, by, 1.7, 0.9);
                }
                x = nx;
                y = ny;
            }
            double from = b + hand * wind * 0.55;
            double turns = (1.35 + 0.35 * Math.sin(t * 0.9 + i * 1.9)) * 2 * Math.PI;
            double big = 0.085;
            double cx = x + Math.cos(from) * big;
            double cy = y + Math.sin(from) * big;
            for (int k = 1; k <= 9; k++) {
                double f = k / 9.0;
                double a = from + Math.PI + hand * turns * f;
                double nx = cx + Math.cos(a) * big * (1 - 0.8 * f);
                double ny = cy + Math.sin(a) * big * (1 - 0.8 * f);
                out.line(x, y, nx, ny, 0.8 - 0.3 * f, 0.9);
                x = nx;
                y = ny;
            }
        }
    }

    /**
     * What a Cryptic has for a head in Shadesmar: a rosette of loops, and round it long thorned lines that curl away like
     * a wheel turning.
     */
    public static void crown(long seed, double t, Lines out) {
        int n = pick(seed, 0, 11, 13);
        double hand = hash(seed, 1) < 0.5 ? -1 : 1;
        double spin = hand * t * 0.25;
        for (int i = 0; i < n; i++) {
            double at = spin + i * 2 * Math.PI / n;
            double x = Math.cos(at) * 0.10;
            double y = Math.sin(at) * 0.10;
            double curl = 1.25 + 0.30 * Math.sin(t * 0.5 + i * 0.5);
            for (int k = 1; k <= 8; k++) {
                double f = k / 8.0;
                double a = at + hand * curl * f * f;
                double r = 0.10 + 0.88 * Math.sin(f * 1.45) * (0.94 + 0.06 * Math.sin(t * 1.1 + i * 2.1));
                double nx = Math.cos(a) * r;
                double ny = Math.sin(a) * r;
                out.line(x, y, nx, ny, 1.5 - 0.9 * f, 1);
                if (k > 2) { // a thorn on each side by turns
                    double l = Math.max(1e-6, Math.hypot(nx - x, ny - y));
                    double s = k % 2 == 0 ? 0.045 : -0.045;
                    out.line(nx, ny, nx - (ny - y) / l * s + (nx - x) / l * 0.03, ny + (nx - x) / l * s + (ny - y) / l * 0.03, 0.8, 1);
                }
                x = nx;
                y = ny;
            }
            // two rows of petals, turning against each other
            petal(-spin * 0.7 + i * 2 * Math.PI / n, 0.50 + 0.03 * Math.sin(t + i), 0.10, 0.9, out);
            petal(spin * 0.6 + (i + 0.5) * 2 * Math.PI / n, 0.28, 0.06, 0.75, out);
        }
    }

    private static void petal(double angle, double length, double half, double width, Lines out) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        for (int side = -1; side <= 1; side += 2) {
            double x = 0;
            double y = 0;
            for (int k = 1; k <= 5; k++) {
                double f = k / 5.0;
                double w = side * half * Math.sin(Math.PI * Math.pow(f, 1.6));
                double nx = c * length * f - s * w;
                double ny = s * length * f + c * w;
                out.line(x, y, nx, ny, width, 0.9);
                x = nx;
                y = ny;
            }
        }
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
