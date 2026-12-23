package com.porcupinestudios.stormlight.client.spren;

import static com.porcupinestudios.stormlight.client.spren.SprenShapes.hash;

import net.minecraft.world.phys.Vec3;

/**
 * A Cryptic in Shadesmar below its head: a robe of flat glassy facets with bright edges, tall pointed collars, wide
 * stiff sleeves, a hem broken like crumpled foil, and long bony hands. Two blocks tall with the pattern over it
 * ({@link #HEAD}); stands on the origin, faces +z. No game classes but {@link Vec3}.
 */
final class SprenRobe {
    /** The middle of the pattern it has for a head, and how wide that is. */
    static final Vec3 HEAD = new Vec3(0, 1.70, 0.03);
    static final double HEAD_RADIUS = 0.30;

    /**
     * How it stands.
     *
     * @param look which of the two robes: hands of obsidian, or of marble
     * @param sway the hem behind the stride, -1 to 1; {@code walk} how much it moves at all
     */
    record Stance(int look, boolean dead, double t, double sway, double walk) {
    }

    private final Brush to;
    private final Stance s;
    private final int glass;
    private final int edge;

    private SprenRobe(Brush to, Stance s) {
        this.to = to;
        this.s = s;
        glass = s.dead ? 0x4A484E : s.look == 0 ? 0x3A3550 : 0x51485E;
        edge = s.dead ? 0x6E6B72 : s.look == 0 ? 0xA9A2DC : 0xD2C0DC;
    }

    static void draw(Brush to, Stance s) {
        new SprenRobe(to, s).draw();
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private void draw() {
        double breath = s.dead ? 0 : Math.sin(s.t * 1.1) * 0.006;
        // the gown: rings of corners from hem to shoulder, every other one a fold standing out
        double[][] rings = { // height, half width, half depth, how far its folds stand out, how crumpled
                {0.00, 0.330, 0.290, 0.10, 0.16}, {0.10, 0.285, 0.245, 0.16, 0.20}, {0.22, 0.245, 0.205, 0.16, 0.12}, {0.45, 0.215, 0.170, 0.14, 0.03},
                {0.85, 0.190, 0.145, 0.12, 0.015}, {1.12, 0.185, 0.135, 0.10, 0.01}, {1.32, 0.225, 0.140, 0.05, 0.01}, {1.43, 0.200, 0.115, 0.03, 0.0}};
        int n = 12;
        Vec3[][] p = new Vec3[rings.length][n];
        for (int j = 0; j < rings.length; j++) {
            double[] r = rings[j];
            double low = 1 - r[0] / 1.43;
            for (int i = 0; i < n; i++) {
                double a = (i + 0.5) * 2 * Math.PI / n;
                double k = 1 + (i % 2 == 0 ? r[3] : -r[3] * 0.6) + r[4] * (hash(s.look + 5, j * 20 + i) * 2 - 1);
                double y = r[0] + (j == 0 ? 0 : r[4] * 0.30 * (hash(s.look + 9, j * 20 + i) - 0.5));
                p[j][i] = v(Math.sin(a) * r[1] * k, y + breath * (1 - low), Math.cos(a) * r[2] * k - s.walk * 0.10 * low * low + s.sway * 0.05 * low * Math.sin(a));
            }
        }
        for (int j = 0; j < rings.length - 1; j++) {
            for (int i = 0; i < n; i++) {
                int q = (i + 1) % n;
                // each pane split the way its folds lean, so its two halves catch the light differently
                if ((i + j) % 2 == 0) {
                    pane(p[j][i], p[j][q], p[j + 1][q], j * 31 + i, 1);
                    pane(p[j][i], p[j + 1][q], p[j + 1][i], j * 31 + i + 500, 1);
                } else {
                    pane(p[j][i], p[j][q], p[j + 1][i], j * 31 + i, 1);
                    pane(p[j][q], p[j + 1][q], p[j + 1][i], j * 31 + i + 500, 1);
                }
                if (i % 2 == 0) {
                    line(p[j][i], p[j + 1][i], 0.0055, 1);
                }
                if (j < 3) {
                    line(p[j][i], p[j][q], 0.004, 0.75);
                    line(p[j][q], p[j + 1][i], 0.003, 0.5);
                }
            }
        }
        for (int i = 0; i < 9; i++) { // splinters of the hem, lying against it
            double a = i * 2 * Math.PI / 9 + 0.4 * hash(s.look, i);
            Vec3 out = v(Math.sin(a), 0, Math.cos(a));
            Vec3 side = v(out.z, 0, -out.x);
            double h = 0.13 + 0.15 * hash(s.look + 1, i);
            Vec3 foot = v(out.x * 0.34, 0, out.z * 0.30 - s.walk * 0.10);
            Vec3 top = v(out.x * 0.25, h, out.z * 0.21 - s.walk * 0.08).add(side.scale(0.05 * (hash(s.look + 2, i) - 0.5)));
            Vec3 l = foot.add(side.scale(-0.13)).add(out.scale(-0.05));
            Vec3 r = foot.add(side.scale(0.12)).add(out.scale(-0.05));
            Vec3 tip = foot.add(out.scale(0.055));
            pane(l, tip, top, 900 + i, 1.1);
            pane(tip, r, top, 920 + i, 1.1);
            line(tip, top, 0.0045, 1);
            line(l, top, 0.003, 0.7);
            line(r, top, 0.003, 0.7);
        }
        collar(breath);
        for (int side = -1; side <= 1; side += 2) {
            sleeve(side, breath);
        }
    }

    /** A deep V down the breast, and at each shoulder a tall point like a folded wing. */
    private void collar(double up) {
        Vec3 low = v(0, 1.08 + up, 0.165);
        Vec3 nape = v(0, 1.47 + up, -0.10);
        for (int s1 = -1; s1 <= 1; s1 += 2) {
            Vec3 neck = v(s1 * 0.075, 1.45 + up, 0.075);
            Vec3 mid = v(s1 * 0.155, 1.33 + up, 0.165);
            Vec3 shoulder = v(s1 * 0.285, 1.37 + up, 0.02);
            Vec3 back = v(s1 * 0.13, 1.42 + up, -0.135);
            Vec3 tip = v(s1 * 0.335, 1.80 + up, -0.03);
            Vec3 inner = v(s1 * 0.105, 1.56 + up, -0.03);
            Vec3 hip = v(s1 * 0.12, 1.02 + up, 0.150);
            pane(low, v(0, 1.40 + up, 0.03), neck, 40 + s1, 0.35); // the dark of the neck
            pane(low, neck, mid, 50 + s1, 1.35);
            pane(low, mid, hip, 60 + s1, 0.95);
            pane(mid, shoulder, hip, 70 + s1, 0.8);
            pane(mid, tip, shoulder, 80 + s1, 1.15);
            pane(mid, inner, tip, 90 + s1, 1.5);
            pane(neck, inner, mid, 100 + s1, 1.2);
            pane(shoulder, tip, back, 110 + s1, 0.85);
            pane(back, tip, inner, 120 + s1, 0.6);
            pane(back, inner, nape, 130 + s1, 0.5);
            pane(nape, inner, neck, 135 + s1, 0.35);
            pane(shoulder, back, v(s1 * 0.18, 1.15 + up, -0.13), 140 + s1, 0.8);
            line(low, neck, 0.006, 1);
            line(low, mid, 0.004, 0.8);
            line(mid, tip, 0.006, 1);
            line(shoulder, tip, 0.006, 1);
            line(inner, tip, 0.006, 1);
            line(neck, inner, 0.005, 0.9);
            line(back, tip, 0.005, 0.8);
        }
        pane(v(-0.075, 1.45 + up, 0.075), v(0.075, 1.45 + up, 0.075), nape, 150, 0.3);
        line(low, v(0, 0.45, 0.19 - s.walk * 0.03), 0.004, 0.7);
    }

    /** From the shoulder to a wide stiff cuff that hangs to a point, and the hand out of it. */
    private void sleeve(int side, double up) {
        double ease = s.dead ? 0 : Math.sin(s.t * 0.8 + side) * 0.02;
        double swing = s.sway * s.walk * side * 0.08;
        Vec3 shoulder = v(side * 0.245, 1.34 + up, 0.0);
        Vec3 elbow = v(side * 0.335, 1.07 + up, 0.01 + swing * 0.5);
        // the right hand held before the breast, the left open at its side; a dead one lets both hang
        Vec3 wrist = s.dead ? v(side * 0.33, 0.80, 0.08) : side < 0 ? v(-0.17, 1.05 + ease, 0.265 + swing) : v(0.375, 0.93 + ease, 0.245 + swing);
        Vec3 way = wrist.subtract(elbow).normalize();
        Vec3 across = v(0, 1, 0).cross(way).normalize();
        if (s.dead) {
            across = v(1, 0, 0);
        }
        Vec3 over = way.cross(across);
        over = over.y < 0 ? over.scale(-1) : over;
        Vec3[] a = square(shoulder, v(0.075, 0.02, 0), v(0, 0.02, 0.085));
        Vec3[] b = square(elbow, across.scale(0.090), over.scale(0.085));
        Vec3[] c = square(wrist, across.scale(0.115), over.scale(0.080));
        Vec3 drop = wrist.add(way.scale(-0.05)).add(0, -0.25, 0); // the long corner of the cuff
        for (int i = 0; i < 4; i++) {
            int q = (i + 1) % 4;
            pane(a[i], a[q], b[q], 200 + i + side * 7, 1);
            pane(a[i], b[q], b[i], 210 + i + side * 7, 1);
            pane(b[i], b[q], c[q], 220 + i + side * 7, 1.05);
            pane(b[i], c[q], c[i], 230 + i + side * 7, 1.05);
            line(a[i], b[i], 0.0045, 0.8);
            line(b[i], c[i], 0.0055, 1);
            line(c[i], c[q], 0.0055, 1);
            line(b[i], b[q], 0.003, 0.5);
        }
        for (int i = 0; i < 4; i++) { // down to the point from the cuff's two lower corners and the elbow's
            int q = (i + 1) % 4;
            if (c[i].y < wrist.y && c[q].y < wrist.y) {
                pane(c[i], c[q], drop, 240 + side, 1.1);
                pane(b[i], c[i], drop, 250 + side, 0.9);
                pane(b[q], c[q], drop, 260 + side, 0.9);
                pane(b[i], b[q], drop, 270 + side, 0.8);
                line(c[i], drop, 0.0055, 1);
                line(c[q], drop, 0.0055, 1);
                line(b[i], drop, 0.004, 0.7);
                line(b[q], drop, 0.004, 0.7);
            }
        }
        pane(c[0], c[1], c[2], 280, 0.3); // dark inside
        pane(c[0], c[2], c[3], 280, 0.3);
        hand(wrist, s.dead ? v(0, -1, 0.1).normalize() : way.add(side < 0 ? v(0.9, 0.05, 0) : v(0.25, -0.1, 0.1)).normalize(), side);
    }

    private static Vec3[] square(Vec3 at, Vec3 x, Vec3 y) {
        return new Vec3[] {at.add(x).add(y), at.subtract(x).add(y), at.subtract(x).subtract(y), at.add(x).subtract(y)};
    }

    /** Long, thin and all joints. */
    private void hand(Vec3 wrist, Vec3 way, int side) {
        int bone = s.look == 0 ? s.dead ? 0x2C2A30 : 0x17151E : s.dead ? 0x9C9AA0 : 0xE4E0E8;
        Vec3 flat = v(0, 1, 0).cross(way);
        flat = flat.lengthSqr() < 1e-6 ? v(1, 0, 0) : flat.normalize();
        Vec3 up = way.cross(flat);
        Vec3 palm = wrist.add(way.scale(0.085));
        stick(wrist.subtract(way.scale(0.06)), wrist.add(way.scale(0.02)), 0.017, 0.015, bone);
        stick(wrist.add(way.scale(0.01)), palm, 0.020, 0.032, bone);
        for (int f = 0; f < 5; f++) {
            boolean thumb = f == 4;
            double spread = thumb ? -side * 0.95 : (f - 1.5) * 0.22;
            Vec3 dir = way.add(flat.scale(spread)).normalize();
            Vec3 from = thumb ? wrist.add(way.scale(0.035)).add(flat.scale(-side * 0.022)) : palm.add(flat.scale((f - 1.5) * 0.018));
            double length = thumb ? 0.075 : 0.125 - 0.012 * Math.abs(f - 1.4);
            double curl = s.dead ? 0.1 : 0.25 + 0.10 * Math.sin(s.t * 0.9 + f * 0.7);
            Vec3 knuckle = from.add(dir.scale(length * 0.48)).add(up.scale(0.012));
            Vec3 bent = dir.subtract(up.scale(curl)).normalize();
            Vec3 joint = knuckle.add(bent.scale(length * 0.34));
            Vec3 tip = joint.add(bent.subtract(up.scale(curl)).normalize().scale(length * 0.32));
            stick(from, knuckle, 0.0085, 0.0100, bone);
            stick(knuckle, joint, 0.0100, 0.0075, bone);
            stick(joint, tip, 0.0075, 0.0025, bone);
        }
    }

    private void stick(Vec3 a, Vec3 b, double ra, double rb, int color) {
        Vec3 way = b.subtract(a).normalize();
        Vec3 x = SoftShapes.square(way);
        Vec3 y = way.cross(x);
        int n = 5;
        for (int i = 0; i < n; i++) {
            double p = i * 2 * Math.PI / n;
            double q = (i + 1) * 2 * Math.PI / n;
            Vec3 u = x.scale(Math.cos(p)).add(y.scale(Math.sin(p)));
            Vec3 w = x.scale(Math.cos(q)).add(y.scale(Math.sin(q)));
            to.lit(a.add(u.scale(ra)), a.add(w.scale(ra)), b.add(w.scale(rb)), b.add(u.scale(rb)), u.add(w).normalize(), 0xFF000000 | color);
        }
    }

    /** One flat pane: lighter where it faces up and to one side, as glass that holds some light. */
    private void pane(Vec3 a, Vec3 b, Vec3 c, int seed, double by) {
        Vec3 out = b.subtract(a).cross(c.subtract(a));
        if (out.lengthSqr() < 1e-12) {
            return;
        }
        out = out.normalize();
        Vec3 mid = a.add(b).add(c).scale(1 / 3.0);
        if (out.dot(mid.subtract(0, mid.y, 0)) < 0) {
            out = out.scale(-1);
        }
        double shade = by * (0.72 + 0.50 * hash(s.look + 31, seed) + 0.35 * Math.max(0, out.x * 0.6 + out.y * 0.5 + out.z * 0.3));
        to.lit(a, b, c, c, out, 0xFF000000 | SprenWisps.scale(glass, shade));
    }

    /** A bright edge, a little off the glass. */
    private void line(Vec3 a, Vec3 b, double wide, double bright) {
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 view = to.eye().subtract(mid).normalize();
        Vec3 side = b.subtract(a).cross(view);
        if (side.lengthSqr() < 1e-12) {
            return;
        }
        side = side.normalize().scale(wide * 0.6);
        Vec3 off = view.scale(0.004);
        int color = 0xFF000000 | SoftShapes.mix(glass, edge, bright);
        to.lit(a.add(off).add(side), b.add(off).add(side), b.add(off).subtract(side), a.add(off).subtract(side), v(0, 1, 0), color);
    }
}
