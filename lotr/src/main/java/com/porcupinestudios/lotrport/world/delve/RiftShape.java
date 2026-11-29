package com.porcupinestudios.lotrport.world.delve;

/**
 * A goblin town's cavern: a long rift under the mountain along x or z, {@code length} long, about {@code halfWidth}
 * either side of its axis, from a narrow crevasse at {@code bottom} (where a pool collects) widening to its widest
 * and closing in a vault under {@code top}; blunt at both ends. Its walls are roughened by 3D noise. A pure function,
 * so every chunk and the planner agree where rock is.
 * <p>Along its length the cross-section changes ({@link Shape}, issue #109: the first towns were one long uniform
 * eye with a pointed ridge): it swells into chambers and pinches between them, each wall on its own (one side can
 * bulge while the other runs straight), the widest point rises and falls, the floor crevasse opens and narrows, and
 * the roof dips and changes from a high pointed arch to a low flat vault.
 */
final class RiftShape {
    final boolean alongX;
    /** World coordinate along the axis at u = 0, and of the axis line across it. */
    final int start;
    final int line;
    final int length;
    final int bottom;
    final int top;
    final double halfWidth;
    final double roughness;
    final long seed;
    final Shape shape;

    /**
     * How the cross-section varies along the length, every value from 1D noise along the axis {@code wave} blocks
     * between features, each pair {@code [lo, hi]}: {@code width} times the half width (chambers and pinches),
     * {@code lumps} (smaller swellings, {@code wave}/3 apart), {@code side} (how much the two walls differ),
     * {@code knee} (where the walls are widest, as a share of the height), {@code floor} (the crevasse's width at
     * the bottom, a share of the widest), {@code roof} (how high the roof reaches, a share of the height) and
     * {@code round} (the vault's shape: 1 a pointed arch, 2 round, 3 and up flatter).
     */
    record Shape(double wave, double[] width, double lumps, double side, double[] knee, double[] floor,
                 double[] roof, double[] round) {
        static Shape of(com.google.gson.JsonObject o) {
            return new Shape(J.d(o, "wave"), pair(o, "width"), J.d(o, "lumps"), J.d(o, "side"), pair(o, "knee"),
                    pair(o, "floor"), pair(o, "roof"), pair(o, "round"));
        }

        private static double[] pair(com.google.gson.JsonObject o, String k) {
            com.google.gson.JsonArray a = J.a(o, k);
            return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble()};
        }
    }

    RiftShape(boolean alongX, int start, int line, int length, int bottom, int top, double halfWidth,
              double roughness, long seed, Shape shape) {
        this.alongX = alongX;
        this.start = start;
        this.line = line;
        this.length = length;
        this.bottom = bottom;
        this.top = top;
        this.halfWidth = halfWidth;
        this.roughness = roughness;
        this.seed = seed;
        this.shape = shape;
    }

    int x(double u, double v) {
        return (int) Math.floor(alongX ? start + u : line + v);
    }

    int z(double u, double v) {
        return (int) Math.floor(alongX ? line + v : start + u);
    }

    double u(int x, int z) {
        return alongX ? x - start : z - start;
    }

    double v(int x, int z) {
        return alongX ? z - line : x - line;
    }

    /** Direction index (DelveSpec N/E/S/W) of +u and of +v. */
    int plusU() {
        return alongX ? DelveSpec.E : DelveSpec.S;
    }

    int plusV() {
        return alongX ? DelveSpec.S : DelveSpec.E;
    }

    /** Noise along the axis in [0, 1). */
    private double along(int salt, double u, double wave) {
        return Rng.noise(seed + salt, u, 0, 0, wave);
    }

    private static double lerp(double[] r, double t) {
        return r[0] + (r[1] - r[0]) * t;
    }

    /** The roof's height at u (the cavern's {@code top} where it reaches highest). */
    int topAt(double u) {
        return bottom + (int) Math.round((top - bottom) * lerp(shape.roof, along(21, u, shape.wave)));
    }

    /** The furthest any wall can be from the axis (bounds of what the rift's pieces draw). */
    int reach() {
        return (int) Math.ceil(halfWidth * shape.width[1] * (1 + shape.lumps / 2) * (1 + shape.side / 2) * 1.12
                * (1 + roughness / 2)) + 1;
    }

    /** The narrower wall's distance from the axis at (u, y), before the 3D roughness. */
    double halfAt(double u, double y) {
        return Math.min(halfAt(u, y, -1), halfAt(u, y, 1));
    }

    /** The wall's distance from the axis at (u, y) on side {@code sign} (of v), before the 3D roughness. */
    double halfAt(double u, double y, int sign) {
        double s = u / length;
        if (s <= 0 || s >= 1 || y < bottom) {
            return 0;
        }
        int roof = topAt(u);
        if (y > roof) {
            return 0;
        }
        double taper = Math.pow(Math.sin(Math.PI * s), 0.3);
        double h = (y - bottom) / (double) Math.max(1, roof - bottom);
        int side = sign < 0 ? 0 : 1;
        double knee = lerp(shape.knee, along(31 + side, u, shape.wave * 0.8));
        double profile;
        if (h < knee) {
            double floor = lerp(shape.floor, along(41, u, shape.wave * 0.7));
            profile = floor + (1 - floor) * Math.sin(Math.PI / 2 * h / knee);
        } else {
            // a superellipse quarter: p 1 is a straight-sided (pointed) arch, 2 a round vault, more a flatter one
            double p = lerp(shape.round, along(51, u, shape.wave * 1.3));
            double t = Math.min(1, (h - knee) / (1 - knee));
            profile = Math.pow(Math.max(0, 1 - Math.pow(t, p)), 1 / p);
        }
        double width = lerp(shape.width, along(61, u, shape.wave))
                * (1 + shape.lumps * (along(65 + side, u, shape.wave / 3) - 0.5))
                * (1 + shape.side * (along(71 + side, u, shape.wave * 0.6) - 0.5));
        double wobble = 1 + 0.24 * (Rng.noise(seed + 5 + side, u, y, 0, 23) - 0.5);
        return halfWidth * taper * profile * width * wobble;
    }

    boolean inside(int x, int y, int z) {
        double v = v(x, z);
        double half = halfAt(u(x, z), y, v < 0 ? -1 : 1);
        if (half <= 0) {
            return false;
        }
        double rough = 1 + roughness * (Rng.noise(seed + 9, x, y, z, 7) - 0.5);
        return Math.abs(v) < half * rough;
    }

    /** How far out from the axis (|v|) the first rock is at (u, y) on side {@code sign}, scanning from {@code from}. */
    int wallFrom(double u, int y, int sign, int from, int max) {
        for (int a = from; a <= max; a++) {
            if (!inside(x(u, sign * a), y, z(u, sign * a))) {
                return a;
            }
        }
        return max + 1;
    }
}
