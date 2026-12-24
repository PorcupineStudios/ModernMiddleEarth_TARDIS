package com.porcupinestudios.stormlight.client.spren;

import static com.porcupinestudios.stormlight.client.spren.SoftShapes.argb;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.mix;
import static com.porcupinestudios.stormlight.client.spren.SprenShapes.hash;

import com.porcupinestudios.stormlight.client.spren.SprenWisps.Moment;
import com.porcupinestudios.stormlight.client.spren.SprenWisps.Tint;
import net.minecraft.world.phys.Vec3;

/**
 * Figures of light built the way Minecraft builds its creatures: boxes with pixels painted on them, jointed and turned
 * but never bent. {@link #PIXELS} of them make the figure, head to tail, so at a height of 0.62 blocks they are a
 * little finer than a block's own, as on the game's other small creatures. Clear in the middle and bright at the edges.
 * The boxes, and two of the figures made of them; the rest are in {@link SprenWisps}.
 */
final class SprenBlocks {
    /** Pixels in one unit of height. */
    static final double PIXELS = 12;
    /** The imp's, which is a little taller, so its pixels are as big as the others'. */
    private static final double IMP_PIXELS = 14.5;

    /** A joint: where it is and its three axes, each one pixel long. */
    record Joint(Vec3 at, Vec3 x, Vec3 y, Vec3 z) {
        Vec3 on(double px, double py, double pz) {
            return at.add(x.scale(px)).add(y.scale(py)).add(z.scale(pz));
        }

        /** At a point, its y running to another so that {@code pixels} of them just reach; {@code front} is about where its +z goes. */
        static Joint between(Vec3 from, Vec3 to, int pixels, double thick, Vec3 front) {
            Vec3 y = to.subtract(from);
            Vec3 x = y.cross(front).normalize();
            return new Joint(from, x.scale(thick), y.scale(1.0 / pixels), x.cross(y).normalize().scale(thick));
        }

        Joint move(double px, double py, double pz) {
            return new Joint(on(px, py, pz), x, y, z);
        }

        /** Tips back (what is up goes to -z). */
        Joint back(double a) {
            double c = Math.cos(a);
            double s = Math.sin(a);
            return new Joint(at, x, y.scale(c).subtract(z.scale(s)), z.scale(c).add(y.scale(s)));
        }

        /** Leans to its +x side. */
        Joint side(double a) {
            double c = Math.cos(a);
            double s = Math.sin(a);
            return new Joint(at, x.scale(c).subtract(y.scale(s)), y.scale(c).add(x.scale(s)), z);
        }
    }

    /** The colour (ARGB) of a pixel: its face (0 front, 1 back, 2 and 3 the sides, 4 top, 5 bottom), column, and row from the top. */
    @FunctionalInterface
    interface Skin {
        int at(int face, int column, int row, int columns, int rows);
    }

    /** How bright each face of a lock of hair is, so its blocks can be told apart. */
    private static final double[] SHADES = {0.85, 0.75, 0.62, 0.62, 1.0, 0.5};

    private SprenBlocks() {
    }

    /** A box from a corner, in whole pixels; only the sides turned to the eye are drawn, so it stays clear. */
    static void box(Brush to, Joint j, double x0, double y0, double z0, int w, int h, int d, Skin skin) {
        Vec3 o = j.on(x0, y0, z0);
        Vec3 x = j.x.scale(w);
        Vec3 y = j.y.scale(h);
        Vec3 z = j.z.scale(d);
        face(to, o.add(y).add(z), j.x, j.y.scale(-1), j.z, 0, w, h, skin);
        face(to, o.add(y).add(x), j.x.scale(-1), j.y.scale(-1), j.z.scale(-1), 1, w, h, skin);
        face(to, o.add(y).add(x).add(z), j.z.scale(-1), j.y.scale(-1), j.x, 2, d, h, skin);
        face(to, o.add(y), j.z, j.y.scale(-1), j.x.scale(-1), 3, d, h, skin);
        face(to, o.add(y), j.x, j.z, j.y, 4, w, d, skin);
        face(to, o.add(z), j.x, j.z.scale(-1), j.y.scale(-1), 5, w, d, skin);
    }

    /** A box of something solid, stone say: it takes the light round it. */
    static void solid(Brush to, Joint j, double x0, double y0, double z0, int w, int h, int d, Skin skin) {
        box(new Brush() {
            @Override
            public Vec3 eye() {
                return to.eye();
            }

            @Override
            public void soft(Vec3 a, Vec3 b, Vec3 c, Vec3 e, int ca, int cb, int cc, int cd) {
                to.lit(a, b, c, e, e.subtract(a).cross(b.subtract(a)).normalize(), ca);
            }

            @Override
            public void lit(Vec3 a, Vec3 b, Vec3 c, Vec3 e, Vec3 out, int color) {
                to.lit(a, b, c, e, out, color);
            }

            @Override
            public void halo(Vec3 at, double size, int rgb, double bright) {
                to.halo(at, size, rgb, bright);
            }
        }, j, x0, y0, z0, w, h, d, skin);
    }

    private static void face(Brush to, Vec3 corner, Vec3 right, Vec3 down, Vec3 out, int face, int columns, int rows, Skin skin) {
        if (to.eye().subtract(corner).dot(out) <= 0) {
            return;
        }
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                Vec3 p = corner.add(right.scale(c)).add(down.scale(r));
                to.soft(p, p.add(right), p.add(right).add(down), p.add(down), skin.at(face, c, r, columns, rows));
            }
        }
    }

    /** Clear blue pixels, mottled, with the brighter ones along the edges; {@code edge} is how bright those are. */
    static Skin light(Tint c, int seed, double clear, double edge, double fade) {
        return (face, x, y, w, h) -> {
            double n = hash(seed + face, y * 16 + x);
            boolean rim = w > 2 && (x == 0 || x == w - 1) || h > 2 && (y == 0 || y == h - 1);
            double k = rim ? edge * (0.70 + 0.30 * n) : 0.22 * n;
            // lighter toward the top, as Minecraft paints its mobs
            k = Math.min(1, k + (face == 4 ? 0.20 : 0.12 * (1 - y / (double) h)));
            return argb((clear + (0.95 - clear) * k) * fade, mix(c.core(), c.rim(), k));
        };
    }

    /**
     * The honorspren: a small person of blue light. A big square head with a pixel face, flames for hair in stepped
     * blocks blown back, a little body, and a tail instead of legs.
     */
    static void wisp(Brush to, Moment m, Tint c) {
        double t = m.t();
        double px = 1 / PIXELS;
        double back = SoftShapes.clamp(-m.flow().z);
        double drift = Math.max(-1, Math.min(1, m.flow().x));
        double bob = 0.35 * Math.sin(t * 1.7);
        to.halo(new Vec3(0, 0.5, 0), 0.62, c.light(), 0.34);
        to.halo(new Vec3(0, 0.62, 0), 0.34, c.light(), 0.25);
        // its waist: everything hangs from here, and leans into the way it goes
        Joint waist = new Joint(new Vec3(0, (3.4 + bob) * px, 0), new Vec3(px, 0, 0), new Vec3(0, px, 0), new Vec3(0, 0, px))
                .back(-0.35 * back).side(0.25 * drift);

        Skin body = light(c, 11, 0.46, 0.50, 1);
        box(to, waist, -1.5, 0, -1, 3, 3, 2, body);
        // the tail: three blocks, each smaller, each following the last
        Joint tail = waist;
        for (int i = 0; i < 3; i++) {
            double sway = 0.13 * Math.sin(t * 2.0 - i * 1.1);
            tail = tail.back(-0.10 - 0.30 * back - 0.06 * Math.sin(t * 1.4 - i)).side(sway);
            int wide = i == 0 ? 2 : 1;
            int deep = i == 0 ? 2 : 1;
            int tall = i == 2 ? 1 : 2;
            box(to, tail, -wide / 2.0, -tall, -deep / 2.0, wide, tall, deep, light(c, 20 + i, 0.46 - 0.06 * i, 0.7, 1 - 0.15 * i));
            tail = tail.move(0, -tall, 0);
        }
        for (int s = -1; s <= 1; s += 2) { // arms
            Joint arm = waist.move(s * 2.0, 2.8, 0).back(0.25 * Math.sin(t * 1.3 + s) - 0.15 + 0.9 * back).side(-s * (0.28 + 0.06 * Math.sin(t * 1.1)));
            box(to, arm, -0.5, -3, -0.5, 1, 3, 1, light(c, 31 + s, 0.48, 0.60, 1));
        }

        Joint head = waist.move(0, 3, 0).back(0.20 * back + 0.04 * Math.sin(t * 1.1));
        double blink = t % 4.3;
        int dark = argb(0.97, mix(c.core(), 0x04101E, 0.80));
        int iris = argb(0.95, mix(c.core(), 0x04101E, 0.45));
        int hair = argb(0.68, mix(c.core(), c.rim(), 0.85));
        int strand = argb(0.58, mix(c.core(), c.rim(), 0.50));
        Skin plain = light(c, 41, 0.46, 0.42, 1);
        box(to, head, -2.5, 0, -2.5, 5, 5, 5, (face, x, y, w, h) -> {
            boolean front = face == 0;
            // its hair, painted on: a parted fringe, tufts before the ears, down the back
            boolean parted = front && y == 1 && (x == 0 || x == 1 || x == 4);
            int ahead = face == 2 ? x : 4 - x; // on the sides, 0 at the front
            boolean ear = (face == 2 || face == 3) && y <= 1 + (ahead + 1) / 2 - (ahead == 1 ? 1 : 0);
            if (face == 4 || y == 0 && face < 4 || parted || ear || face == 1 && y < 4 - x % 2) {
                return hash(57 + face, y * 8 + x) < 0.40 ? strand : hair;
            }
            if (front && (x == 1 || x == 3) && (y == 2 || y == 3)) {
                return blink < 0.15 ? y == 3 ? dark : plain.at(face, x, y, w, h) : y == 2 ? dark : iris;
            }
            return plain.at(face, x, y, w, h);
        });

        // the flames of its hair: where on the head, how thick at the root, how far they lean at first
        double[][] locks = {{0, 4.7, -1.5, 2, 0.95}, {0, 2.9, -2.4, 2, 1.45}, {-1.8, 4.4, -1.4, 1, 1.05}, {1.8, 4.3, -1.7, 1, 1.15}, {-1.9, 2.0, -2.3, 1, 1.60},
                {1.9, 1.4, -2.3, 1, 1.75}};
        for (int i = 0; i < locks.length; i++) {
            double[] l = locks[i];
            double beat = t * 3.0 + i * 1.7;
            Joint lock = head.move(l[0], l[1], l[2]).back(l[4] + 0.45 * back + 0.10 * Math.sin(beat)).side(l[0] * 0.14 + 0.08 * Math.sin(beat * 0.7));
            boolean behind = l[2] < -2 && head.z.dot(to.eye().subtract(head.at)) > 0; // or it would shine through the face
            lock(to, lock, l[3] > 1 ? THICK_LOCK : THIN_LOCK, beat, 0.15 * back, 0.68, behind, 60 + i, c);
        }
        loose(to, m, head, new Vec3(0, 0.55, -0.75).add(m.flow()).normalize(), c);
    }

    static final int[][] THICK_LOCK = {{2, 2}, {2, 1}, {1, 2}, {1, 1}};
    static final int[][] THIN_LOCK = {{1, 2}, {1, 1}, {1, 1}};

    /**
     * A flame of stepped blocks, licking from its root: {@code parts} are how thick and how long each is. {@code faint}
     * dims the first, which would shine through what is in front of it.
     */
    static void lock(Brush to, Joint at, int[][] parts, double beat, double blown, double solid, boolean faint, int seed, Tint c) {
        double fade = 1;
        boolean first = true;
        for (int[] p : parts) {
            double glow = fade * (first && faint ? 0.4 : 1); // brightest at the root
            box(to, at, -p[0] / 2.0, 0, -p[0] / 2.0, p[0], p[1], p[0], (face, x, y, w, h) -> argb(solid * glow, mix(c.core(), c.rim(),
                    SHADES[face] * (0.35 + 0.65 * glow * glow) + 0.08 * hash(seed + face, y * 4 + x))));
            at = at.move(0, p[1], 0).back(-0.22 + 0.16 * Math.sin(beat - 1.3) + blown).side(0.16 * Math.sin(beat * 0.8 - 1));
            fade *= 0.82;
            first = false;
        }
    }

    /** Bits of flame that have come loose, square as everything else. */
    static void loose(Brush to, Moment m, Joint head, Vec3 way, Tint c) {
        for (int i = 0; i < 5; i++) {
            double f = m.t() * (0.35 + 0.2 * hash(m.seed(), i)) + hash(m.seed(), i + 50);
            long turn = (long) Math.floor(f);
            f -= turn;
            double size = f < 0.6 ? 1 : 0.5;
            Vec3 at = head.on(5 * (hash(m.seed() + turn, i + 100) - 0.5), 4 + 2 * hash(m.seed() + turn, i + 150), -3).add(way.scale(0.40 * f));
            Joint bit = new Joint(at, head.x.scale(size), head.y.scale(size), head.z.scale(size));
            box(to, bit, -0.5, -0.5, -0.5, 1, 1, 1, light(c, 80 + i, 0.6, 1, Math.min(1, 2.2 * (1 - f))));
        }
    }

    /**
     * The white imp: a big square head with round-ringed dark eyes and a grin of pixel teeth, a flame of blocks for its
     * back, hung low on four thin jointed limbs with long fingers, and a tail with a flame at its end.
     */
    static void imp(Brush to, Moment m, Tint c) {
        double t = m.t();
        double px = 1 / IMP_PIXELS;
        double back = SoftShapes.clamp(-m.flow().z);
        double drift = Math.max(-1, Math.min(1, m.flow().x));
        double bob = 0.25 * Math.sin(t * 2.1) + 0.35 * Math.abs(Math.sin(m.step())) * m.stride();
        to.halo(new Vec3(0, 0.50, 0), 0.60, c.light(), 0.36);
        Vec3 front = new Vec3(0, 0, 1);
        Tint skin = new Tint(mix(c.core(), c.light(), 0.38), c.rim(), c.light());
        Joint chest = new Joint(new Vec3(0, (4.2 + bob) * px, -1.5 * px), new Vec3(px, 0, 0), new Vec3(0, px, 0), new Vec3(0, 0, px)).back(0.10);
        box(to, chest, -1.5, -1, -4, 3, 2, 5, light(skin, 11, 0.86, 0.45, 1));

        for (int i = 0; i < 4; i++) { // limbs: elbows and knees out and up, hands on the ground
            int s = i % 2 == 0 ? -1 : 1;
            boolean fore = i < 2;
            double beat = m.step() + (i == 0 || i == 3 ? 0 : Math.PI);
            double lift = Math.max(0, Math.cos(beat)) * 1.3 * m.stride();
            Vec3 hip = chest.on(s * 1.3, 0, fore ? 0 : -3);
            Vec3 foot = new Vec3(s * (fore ? 4.2 : 3.6), 1 + lift, (fore ? 2.4 : -5.8) + Math.sin(beat) * 1.5 * m.stride()).scale(px);
            Vec3 knee = hip.add(foot).scale(0.5).add(new Vec3(s * 1.6, 2.3 + lift * 0.4, fore ? 0 : -0.8).scale(px));
            Skin limb = light(skin, 20 + i, 0.86, 0.75, 1);
            box(to, Joint.between(hip, knee, 3, px, front), -0.5, 0, -0.5, 1, 3, 1, limb);
            box(to, Joint.between(knee, foot, 4, px, front), -0.5, 0, -0.5, 1, 4, 1, limb);
            for (int k = -1; k <= 1; k++) {
                Vec3 out = new Vec3(s * 0.35 + k * 0.75, 0, fore ? 1 : 0.6).normalize();
                box(to, Joint.between(foot.add(0, -0.4 * px, 0), foot.add(out.scale(2 * px)).add(0, (-0.7 - lift * 0.3) * px, 0), 2, 0.55 * px, SoftShapes.UP),
                        -0.5, 0, -0.5, 1, 2, 1, limb);
            }
        }

        // the tail, up and over, and the flame on it
        Joint tail = chest.move(0, 0.3, -3.6).back(1.35 + 0.05 * Math.sin(t * 1.6));
        for (int i = 0; i < 4; i++) {
            box(to, tail, -0.5, 0, -0.5, 1, 2, 1, light(skin, 30 + i, 0.86, 0.6, 1));
            tail = tail.move(0, 2, 0).back(-0.34 + 0.10 * back).side(0.10 * Math.sin(t * 1.6 - i * 0.6) + 0.06);
        }
        lock(to, tail.move(0, -0.5, 0), THICK_LOCK, t * 3.0, 0.15 * back, 0.85, false, 40, c);

        Joint head = chest.move(0, 0.2, 3.2).back(-0.06 - 0.10 * back).side(0.14 * Math.sin(t * 0.7) + 0.1 * drift);
        // its back is all flame: where from, how it leans to the side, how far it starts leaning back
        double[][] flames = {{0, 4.2, -2.4, 0, 0.42, 0}, {-2.0, 4.0, -1.8, -0.26, 0.30, 1}, {2.0, 4.0, -1.8, 0.26, 0.34, 1}, {-1.2, 3.0, -4.0, -0.14, 0.80, 1},
                {1.2, 3.0, -4.0, 0.14, 0.86, 1}, {-3.0, 2.6, -2.4, -0.60, 0.55, 2}, {3.0, 2.6, -2.4, 0.60, 0.60, 2}};
        Tint violet = new Tint(mix(c.core(), 0xB890F0, 0.45), c.rim(), c.light());
        boolean ahead = head.z.dot(to.eye().subtract(head.at)) > 0;
        for (int i = 0; i < flames.length; i++) {
            double[] l = flames[i];
            double beat = t * 3.0 + i * 1.7;
            Joint root = head.move(l[0], l[1], l[2]).back(l[4] + 0.45 * back + 0.08 * Math.sin(beat)).side(l[3] + 0.06 * Math.sin(beat * 0.7));
            lock(to, root, l[5] == 0 ? CROWN : l[5] == 1 ? THICK_LOCK : THIN_LOCK, beat, 0.12 * back, 0.80, ahead, 60 + i, i % 3 == 2 ? violet : c);
        }

        double blink = t % 5.1;
        int dark = 0xFF14101E;
        int ring = argb(1, mix(c.core(), 0x1E1A2C, 0.62));
        int tooth = 0xFFF6F4FC;
        Skin plain = light(new Tint(mix(c.core(), c.light(), 0.16), c.rim(), c.light()), 41, 0.95, 0.5, 1);
        box(to, head, -3.5, -1.7, -3, 7, 6, 6, (face, x, y, w, h) -> {
            if (face == 0) {
                boolean eye = x <= 2 || x >= 4;
                int in = x <= 2 ? x : 6 - x; // 0 at the outside
                if (eye && in <= 1 && (y == 1 || y == 2)) {
                    return blink < 0.15 ? y == 2 ? dark : plain.at(face, x, y, w, h) : in == 1 && y == 1 ? tooth : dark;
                }
                if (y == 4) { // the grin, a tooth in every other pixel
                    return x % 2 == 1 ? tooth : dark;
                }
            }
            // the grin runs on round the corners and up, and so do the rings of its eyes
            int along = face == 2 ? x : face == 3 ? w - 1 - x : 9;
            if (along == 0 && y == 4 || along == 1 && y == 3) {
                return dark;
            }
            if (along == 0 && (y == 1 || y == 2)) {
                return ring;
            }
            return plain.at(face, x, y, w, h);
        });
        loose(to, m, head, new Vec3(0, 1, -0.35).add(m.flow()).normalize(), c);
    }

    private static final int[][] CROWN = {{3, 2}, {2, 2}, {2, 2}, {1, 2}, {1, 2}};
}
