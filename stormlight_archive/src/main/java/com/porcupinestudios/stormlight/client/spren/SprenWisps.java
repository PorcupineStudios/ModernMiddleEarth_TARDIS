package com.porcupinestudios.stormlight.client.spren;

import static com.porcupinestudios.stormlight.client.spren.SoftShapes.argb;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.mix;
import static com.porcupinestudios.stormlight.client.spren.SprenBlocks.box;
import static com.porcupinestudios.stormlight.client.spren.SprenBlocks.light;
import static com.porcupinestudios.stormlight.client.spren.SprenBlocks.lock;
import static com.porcupinestudios.stormlight.client.spren.SprenBlocks.loose;
import static com.porcupinestudios.stormlight.client.spren.SprenBlocks.solid;
import static com.porcupinestudios.stormlight.client.spren.SprenShapes.hash;

import com.porcupinestudios.stormlight.client.spren.SprenBlocks.Joint;
import com.porcupinestudios.stormlight.client.spren.SprenBlocks.Skin;
import net.minecraft.world.phys.Vec3;

/**
 * What people in Roshar see of the intelligent spren: small beings of light, no two kinds alike, built of see-through
 * pixel boxes ({@link SprenBlocks}, which also has the honorspren's and the imp). Each is drawn about one unit tall,
 * standing on the origin and facing +z; which kind wears which, how big and in what colours is data
 * ({@link SprenLooks}).
 */
final class SprenWisps {
    /**
     * A figure's moment.
     *
     * @param t seconds, its own clock
     * @param flow the way the air streams past it, in its own space (ahead is +z): nothing at rest, about 1 at full speed
     * @param step how far it has walked, for its feet, in radians; {@code stride} how much it is walking, 0 to 1
     * @param still 0 on the move, 1 after a second at rest
     * @param seed its own number
     */
    record Moment(double t, Vec3 flow, double step, double stride, double still, long seed) {
    }

    /** A figure's three colours: its middle, its bright edge, the light round it. */
    record Tint(int core, int rim, int light) {
    }

    private SprenWisps() {
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    /** Upright, facing ahead, {@code px} to a pixel; the point is given in pixels. */
    private static Joint upright(double x, double y, double z, double px) {
        return new Joint(v(x * px, y * px, z * px), v(px, 0, 0), v(0, px, 0), v(0, 0, px));
    }

    /** One small cube, turned about the way up. */
    private static void bit(Brush to, Vec3 at, double size, double turn, Skin skin) {
        double c = Math.cos(turn) * size;
        double s = Math.sin(turn) * size;
        box(to, new Joint(at, v(c, 0, s), v(0, size, 0), v(-s, 0, c)), -0.5, -0.5, -0.5, 1, 1, 1, skin);
    }

    // ---------------------------------------------------------------- inkspren

    /** A slip of living ink: someone in a long coat that trails off in blocks, black, oil's colours sliding on the edges. */
    static void ink(Brush to, Moment m, Tint c) {
        double t = m.t;
        double px = 1 / 14.5;
        double back = SoftShapes.clamp(-m.flow.z);
        double bob = 0.2 * Math.sin(t * 1.4);
        to.halo(v(0, 0.5, 0), 0.5, c.light, 0.20);
        Joint waist = upright(0, 6 + bob, 0, px).back(-0.25 * back);
        box(to, waist, -1.5, 0, -1, 3, 4, 2, oil(c, t, 1, 1));
        // the coat: a panel to each side, each hanging in ever thinner pieces
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + Math.PI / 6;
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            Joint panel = new Joint(waist.on(sin * 1.1, 0.6, cos * 0.8), waist.x().scale(cos).subtract(waist.z().scale(sin)), waist.y(),
                    waist.x().scale(sin).add(waist.z().scale(cos)));
            panel = panel.back(0.24 + (cos < 0 ? 0.35 : -0.25) * back);
            for (int k = 0; k < 3; k++) {
                int wide = 2 - k / 2;
                box(to, panel, -wide / 2.0, -2, -0.5, wide, 2, 1, oil(c, t, 10 + i * 3 + k, 1 - 0.22 * k));
                panel = panel.move(0, -2, 0).back(0.06 + 0.12 * Math.sin(t * 1.5 + i - k)).side(0.12 * Math.sin(t * 1.1 + i * 2 - k));
            }
        }
        for (int s = -1; s <= 1; s += 2) { // sharp shoulders, straight arms
            box(to, waist.move(s * 1.4, 3.2, 0).side(s * 0.5), -0.5 + s * 0.6, 0, -1, 1, 1, 2, oil(c, t, 40 + s, 1));
            Joint arm = waist.move(s * 2.1, 3.6, 0).side(-s * 0.16).back(0.5 * Math.sin(m.step) * m.stride * s + 0.3 * back);
            box(to, arm, -0.5, -4, -0.5, 1, 4, 1, oil(c, t, 43 + s, 0.95));
        }
        Joint head = waist.move(0, 4.2, 0).back(0.08 * Math.sin(t * 0.9)).side(0.06 * Math.sin(t * 0.7));
        double[][] hair = {{0, 3.6, -1.2, 0.9}, {-1.2, 3.2, -1.4, 1.2}, {1.2, 3.2, -1.4, 1.3}, {0, 1.6, -1.8, 1.7}};
        for (int i = 0; i < hair.length; i++) { // like ink let into water
            double beat = t * 1.8 + i * 1.7;
            Joint l = head.move(hair[i][0], hair[i][1], hair[i][2]).back(hair[i][3] + 0.3 * back + 0.08 * Math.sin(beat)).side(hair[i][0] * 0.2);
            for (int k = 0; k < 3; k++) {
                box(to, l, -0.5, 0, -0.5, 1, 2 - k / 2, 1, oil(c, t, 50 + i * 3 + k, 0.95 - 0.25 * k));
                l = l.move(0, 2 - k / 2, 0).back(-0.25 + 0.2 * Math.sin(beat - k)).side(0.15 * Math.sin(beat * 0.7 - k));
            }
        }
        Skin face = oil(c, t, 2, 1);
        double blink = t % 4.7;
        box(to, head, -2, 0, -2, 4, 4, 4, (f, x, y, w, h) -> f == 0 && y == 2 && (x == 0 || x == 3) && blink > 0.15 ? argb(1, 0xE6ECFF) : face.at(f, x, y, w, h));
        // the blade that hangs in the air beside it
        Joint blade = upright(-3.9, 9 + 0.35 * Math.sin(t * 1.2), 0.3, px * 0.8).side(0.05);
        box(to, blade, -0.5, 0, -0.5, 1, 2, 1, oil(c, t, 70, 1));
        box(to, blade, -1.5, -1, -0.5, 3, 1, 1, oil(c, t, 71, 1));
        box(to, blade, -0.5, -8, -0.5, 1, 7, 1, (f, x, y, w, h) -> argb(0.95, mix(c.core, rainbow(t * 0.08 + y * 0.09), f == 0 || f == 2 ? 0.6 : 0.3)));
        for (int i = 0; i < 5; i++) { // drops of it, falling up as often as down
            double f = (t * 0.3 + hash(m.seed, i)) % 1;
            bit(to, v(0.24 * (hash(m.seed, i + 9) - 0.5), 0.12 + 0.12 * f, -0.10 - 0.25 * f).add(m.flow.scale(0.3 * f)), px * (0.9 - 0.5 * f), i, oil(c, t, 80 + i, 1 - f));
        }
    }

    /** Black, with the rainbow of oil along its edges, sliding with time and place. */
    private static Skin oil(Tint c, double t, int seed, double fade) {
        return (face, x, y, w, h) -> {
            boolean rim = w > 1 && (x == 0 || x == w - 1) && (y + seed) % 3 != 0 || h > 2 && y == 0;
            int shine = mix(rainbow(t * 0.06 + seed * 0.13 + y * 0.07 + face * 0.1), c.rim, 0.25);
            double n = hash(seed + face, y * 16 + x);
            return argb(0.92 * fade, mix(c.core, shine, rim ? 0.45 + 0.2 * n : 0.05 + 0.13 * n));
        };
    }

    private static int rainbow(double p) {
        int out = 0;
        for (int i = 0; i < 3; i++) {
            out = out << 8 | (int) (150 + 95 * Math.cos(2 * Math.PI * (p - i / 3.0)));
        }
        return out;
    }

    // ---------------------------------------------------------------- mistspren

    /** Light with no lamp: a ring of mist in slabs turning over the ground, and when it rests, flowers of light on thin stems. */
    static void bloom(Brush to, Moment m, Tint c) {
        double t = m.t;
        double px = 1 / 14.0;
        int[] tints = {0xFFFFFF, 0xBCD8FF, 0xFFDDB0, 0xDCC0FF, 0xB4FFE0};
        to.halo(v(0, 0.10, 0), 0.60, c.light, 0.30);
        to.halo(v(0, 0.45, 0), 0.42, c.light, 0.22);
        for (int i = 0; i < 9; i++) { // mist
            double a = i * 2 * Math.PI / 9 + t * 0.4;
            double r = 3.6 + 0.8 * Math.sin(t * 0.8 + i * 2);
            Joint slab = new Joint(v(Math.cos(a) * r * px, (0.4 + 0.9 * hash(5, i) + 0.25 * Math.sin(t + i)) * px, Math.sin(a) * r * px).add(m.flow.scale(0.15)),
                    v(-Math.sin(a) * px, 0, Math.cos(a) * px), v(0, px, 0), v(-Math.cos(a) * px, 0, -Math.sin(a) * px));
            Tint mist = new Tint(mix(c.core, tints[i % 5], 0.35), c.rim, c.light);
            box(to, slab, -1.5, 0, -1, 3, 1, 2, light(mist, 100 + i, 0.16, 0.25, 0.75));
        }
        double up = 0.4 + 0.6 * m.still;
        // where each stem stands, how tall, how big its flower
        double[][] stems = {{0, 0, 10, 2}, {-2.2, 1.2, 6.5, 1}, {2.3, 0.6, 7.5, 1}, {0.8, 2.4, 4.6, 1}, {-1.0, -2.2, 7.8, 1}, {1.8, -1.9, 5.4, 1}};
        for (int i = 0; i < stems.length; i++) {
            double[] s = stems[i];
            Tint tint = new Tint(mix(c.core, tints[i % 5], 0.65), mix(c.rim, tints[i % 5], 0.25), c.light);
            Joint stem = upright(s[0], 0.3, s[1], px).side(s[0] * 0.05 + 0.3 * m.flow.x).back(-s[1] * 0.05 - 0.3 * m.flow.z);
            int parts = 3;
            for (int k = 0; k < parts; k++) {
                double tall = s[2] * up / parts;
                int n = (int) Math.max(1, Math.round(tall));
                Joint thin = new Joint(stem.at(), stem.x().scale(0.55), stem.y().scale(tall / n), stem.z().scale(0.55));
                box(to, thin, -0.5, 0, -0.5, 1, n, 1, light(tint, 120 + i * 4 + k, 0.50, 0.5, 0.55 + 0.15 * k));
                stem = stem.move(0, tall, 0).side(0.10 * Math.sin(t * 0.9 + i * 1.7 - k)).back(0.10 * Math.sin(t * 0.7 + i - k));
            }
            // the flower: a heart and square petals, opening and closing
            int big = (int) s[3];
            double open = 0.75 + 0.35 * Math.sin(t * 0.9 + i * 1.3);
            for (int k = 0; k < 4; k++) {
                double a = k * Math.PI / 2 + i * 0.5 + t * 0.1;
                Vec3 x = stem.x().scale(Math.cos(a)).add(stem.z().scale(Math.sin(a)));
                Vec3 z = stem.z().scale(Math.cos(a)).subtract(stem.x().scale(Math.sin(a)));
                Joint petal = new Joint(stem.at(), x, stem.y(), z).move(0, 0.4, 0.4 * big).back(-open);
                box(to, petal, -big / 2.0, 0, -0.5, big, big + 1, 1, light(tint, 150 + i * 5 + k, 0.45, 0.85, 0.9));
            }
            box(to, stem, -big / 2.0, 0, -big / 2.0, big, big, big, light(new Tint(0xFFF4D8, 0xFFFFFF, c.light), 180 + i, 0.8, 0.8, 1));
            to.halo(stem.on(0, 1, 0), big == 2 ? 0.17 : 0.11, mix(tints[i % 5], c.light, 0.3), 0.5);
        }
        loose(to, m, upright(0, 0, 1, px), v(0, 1, 0).add(m.flow).normalize(), c);
    }

    // ---------------------------------------------------------------- Reachers

    /** A little comet: a bright cube of a heart turning in a clear one, tails of flame blown out behind, motes circling it. */
    static void comet(Brush to, Moment m, Tint c) {
        double t = m.t;
        double px = 1 / 13.5;
        double mood = 0.85 + 0.15 * Math.sin(t * 1.4 + Math.sin(t * 0.46) * 2);
        Vec3 at = v(0, 0.5, 0.05);
        Vec3 way = m.flow.scale(1.6).add(0, 0.75, -0.6).normalize();
        to.halo(at, 0.72 * mood, c.light, 0.40);
        to.halo(at, 0.30, c.light, 0.50 * mood);
        Joint tail = Joint.between(at, at.add(way.scale(px)), 1, px, v(0, 0.2, 1));
        double[][] tails = {{0, 0, 0, 0}, {-1.8, 0.4, -0.45, 1}, {1.8, 0.4, 0.45, 1}, {0, 1.9, 0, 1}, {-1.2, -1.6, -0.3, 2}, {1.2, -1.6, 0.3, 2}};
        Tint fire = new Tint(c.core, mix(c.rim, c.light, 0.35), c.light);
        for (int i = 0; i < tails.length; i++) {
            double[] l = tails[i];
            Joint root = tail.move(l[0], 2.4, l[1]).side(l[2]).back(-l[1] * 0.18);
            int[][] parts = l[3] == 0 ? new int[][] {{3, 2}, {2, 2}, {2, 2}, {1, 2}, {1, 1}} : l[3] == 1 ? SprenBlocks.THICK_LOCK : SprenBlocks.THIN_LOCK;
            lock(to, root, parts, t * 3.4 + i * 1.7, 0.16, 0.74, false, 200 + i, fire);
        }
        Joint shell = upright(0, 0, 0, px).back(0.35 * Math.sin(t * 0.8)).side(0.35 * Math.cos(t * 0.7));
        shell = new Joint(at, shell.x(), shell.y(), shell.z());
        Joint heart = shell.back(t * 0.9).side(t * 0.7);
        box(to, heart, -1.5, -1.5, -1.5, 3, 3, 3, (f, x, y, w, h) -> argb(1, mix(0xFFFFFF, c.rim, (x == 1 && y == 1 ? 0 : 0.55) * (f % 2 == 0 ? 0.6 : 1))));
        to.halo(at, 0.22, 0xFFFFFF, 0.6 * mood);
        Skin glass = light(c, 210, 0.22, 0.95, 1);
        box(to, shell, -2.5, -2.5, -2.5, 5, 5, 5, glass);
        for (int i = 0; i < 3; i++) { // motes going round, each with two smaller after it
            for (int k = 0; k < 3; k++) {
                double a = t * (1.5 + 0.35 * i) + i * 2.1 - k * 0.30;
                Vec3 flat = v(Math.cos(a) * 0.33, 0, Math.sin(a) * 0.33);
                double lean = 0.5 + i * 0.9;
                bit(to, at.add(flat.x, flat.z * Math.sin(lean), flat.z * Math.cos(lean)), px * (1 - 0.28 * k), a, light(c, 220 + i, 0.8, 1, 1 - 0.3 * k));
            }
        }
    }

    // ---------------------------------------------------------------- peakspren

    /** An ember that wears stones: a low, heavy block of fire with two hot eyes, broken rock hanging round it like a hunched back, two great fists. */
    static void ember(Brush to, Moment m, Tint c) {
        double t = m.t;
        double px = 1 / 14.0;
        double back = SoftShapes.clamp(-m.flow.z);
        double breath = 0.5 + 0.5 * Math.sin(t * 1.3);
        Joint heart = upright(0, 4.6 + 0.2 * breath, 0, px).back(-0.06 - 0.12 * back);
        to.halo(heart.at(), 0.55, c.light, 0.36 + 0.10 * breath);
        Tint fire = new Tint(c.light, c.rim, c.light);
        // the stones first, or the fire would not cover those behind it: over its brow, back and shoulders, apart from it
        // and each other as it breathes
        double apart = 0.25 * breath;
        int[][] stones = {{-3, 3, -3, 6, 1, 5}, {-3, -1, -4, 6, 4, 2}, {-5, 0, -2, 2, 3, 4}, {3, 0, -2, 2, 3, 4}, {-2, -4, 2, 4, 2, 1}, {-2, 4, -3, 3, 1, 3}};
        double[][] off = {{0, 0.1, 0.1}, {0, 0, -0.4}, {-0.2, 0.2, 0}, {0.2, 0.2, 0}, {0, 0.1, 0.4}, {0, 0.2, 0}};
        for (int i = 0; i < stones.length; i++) {
            int[] b = stones[i];
            Joint j = heart.move(off[i][0] * (1 + 3 * apart), off[i][1] * (1 + 3 * apart), off[i][2] * (1 + 3 * apart));
            solid(to, j, b[0], b[1], b[2], b[3], b[4], b[5], rock(c, 270 + i));
        }
        Vec3[] fists = new Vec3[2];
        for (int s = -1; s <= 1; s += 2) {
            double swing = Math.sin(m.step) * 1.6 * m.stride * s;
            fists[(s + 1) / 2] = v(s * 5.0 * px, (2.6 + 0.3 * Math.sin(t * 1.1 + s)) * px, (1.4 + swing) * px);
            solid(to, new Joint(fists[(s + 1) / 2], heart.x(), heart.y(), heart.z()).side(s * 0.12), -1.5, -2.2, -1.5, 3, 3, 3, rock(c, 300 + s));
        }
        for (int i = 0; i < 5; i++) { // chips going slowly round
            double a = i * 1.26 + t * 0.4;
            Joint chip = new Joint(v(Math.cos(a) * 0.40, 0.25 + 0.42 * hash(6, i) + 0.02 * Math.sin(t + i), Math.sin(a) * 0.40), v(px * 0.8, 0, 0), v(0, px * 0.8, 0), v(0, 0, px * 0.8)).side(a);
            solid(to, chip, -0.5, -0.5, -0.5, 1, 1, 1, rock(c, 310 + i));
        }
        for (int s = -1; s <= 1; s += 2) {
            box(to, Joint.between(heart.on(s * 4, 0.5, 0), fists[(s + 1) / 2], 3, px, v(0, 0, 1)), -0.5, 0, -0.5, 1, 3, 1, light(fire, 290 + s, 0.75, 0.8, 1));
        }
        double[][] flames = {{0, 2.5, -0.5, 0, 0.10, 0}, {-1.8, 2.3, 0, -0.3, 0.05, 1}, {1.8, 2.3, 0, 0.3, 0.12, 1}, {0.4, 2.0, -2, 0.1, 0.5, 1}};
        for (int i = 0; i < flames.length; i++) {
            double[] l = flames[i];
            double beat = t * 3.2 + i * 1.7;
            lock(to, heart.move(l[0], l[1], l[2]).side(l[3] + 0.06 * Math.sin(beat * 0.7)).back(l[4] + 0.4 * back), l[5] == 0
                    ? new int[][] {{3, 2}, {2, 2}, {2, 1}, {1, 2}} : SprenBlocks.THICK_LOCK, beat, 0.14 + 0.12 * back, 0.82, false, 240 + i, fire);
        }
        double[][] legs = {{-1.6, 1.0}, {1.6, 1.0}, {-1.5, -1.5}, {1.5, -1.5}};
        for (int i = 0; i < legs.length; i++) { // short legs of fire
            double beat = m.step + (i == 0 || i == 3 ? 0 : Math.PI);
            Vec3 foot = v(legs[i][0] * 1.2 * px, 0.2 * px + Math.max(0, Math.cos(beat)) * px * m.stride, (legs[i][1] + Math.sin(beat) * m.stride) * px);
            box(to, Joint.between(foot, heart.on(legs[i][0], -2, legs[i][1]), 3, px, v(0, 0, 1)), -0.5, 0, -0.5, 1, 3, 1, light(fire, 250 + i, 0.72, 0.8, 1));
        }
        Skin glow = light(fire, 260, 0.62, 0.70, 1);
        int hot = argb(1, mix(c.rim, 0xFFFFFF, 0.75));
        int dark = argb(0.95, mix(c.light, 0x240A04, 0.75));
        box(to, heart, -2.5, -2.5, -2, 5, 5, 4, (f, x, y, w, h) -> f == 0 && y == 1 && x != 2 ? x == 0 || x == 4 ? dark : hot
                : f == 0 && y == 3 && x > 0 && x < 4 ? dark : glow.at(f, x, y, w, h));
        loose(to, m, heart, v(0, 1, -0.1).add(m.flow).normalize(), fire);
    }

    /** Stone in pixels, a hot crack here and there. */
    private static Skin rock(Tint c, int seed) {
        return (face, x, y, w, h) -> {
            double n = hash(seed + face * 7, y * 16 + x);
            boolean crack = w > 2 && h > 1 && n > 0.93;
            return 0xFF000000 | (crack ? mix(c.light, c.rim, 0.3) : scale(c.core, (n < 0.2 ? 0.95 : 1.25) + 0.45 * n + (y == 0 ? 0.25 : 0)));
        };
    }

    // ---------------------------------------------------------------- highspren

    /** A tear in the air with the night behind it: a tall stepped slit full of stars, its lips bright, blocks of smoke curling off them. */
    static void rift(Brush to, Moment m, Tint c) {
        double t = m.t;
        double px = 1 / 16.0;
        // it always turns its opening to whoever looks
        Vec3 view = v(to.eye().x, 0, to.eye().z);
        view = view.lengthSqr() < 1e-6 ? v(0, 0, 1) : view.normalize();
        Vec3 side = SoftShapes.UP.cross(view);
        to.halo(v(0, 0.5, 0).subtract(view.scale(0.05)), 0.60, c.light, 0.34);
        int[] wide = {1, 2, 3, 4, 5, 6, 7, 7, 7, 6, 5, 4, 3, 2, 1};
        double[] middle = new double[wide.length];
        for (int k = 0; k < wide.length; k++) {
            double f = k / (double) (wide.length - 1);
            // whole pixels, so the slit is stepped like everything else here
            middle[k] = Math.round((0.9 * Math.sin(f * 5.5 + t * 0.7) + 0.4 * Math.sin(f * 11 - t * 0.9)) * 2) / 2.0;
        }
        Joint foot = new Joint(v(0, 0.5 * px, 0), side.scale(px), v(0, px, 0), view.scale(px));
        double[][] smoke = {{3, -1}, {5, 1}, {7, -1}, {9, 1}, {11, -1}, {13, 1}};
        Tint wisp = new Tint(mix(c.core, c.light, 0.75), mix(c.light, c.rim, 0.45), c.light);
        for (int i = 0; i < smoke.length; i++) {
            int k = (int) smoke[i][0];
            double s = smoke[i][1];
            double beat = t * 2.2 + i * 1.9;
            Joint root = foot.move(middle[k] + s * wide[k] * 0.5, k + 0.5, -0.5).side(s * (0.75 - 0.03 * k) + 0.1 * Math.sin(beat * 0.6)).back(0.15);
            lock(to, root, i % 3 == 0 ? SprenBlocks.THICK_LOCK : SprenBlocks.THIN_LOCK, beat, 0.2, 0.60, false, 320 + i, wisp);
        }
        for (int k = 0; k < wide.length; k++) {
            int row = k;
            Vec3 lag = m.flow.scale(0.22 * k * k / (double) (wide.length * wide.length));
            Joint j = new Joint(foot.on(middle[k], k, 0).add(lag), foot.x(), foot.y(), foot.z());
            box(to, j, -wide[k] / 2.0, 0, -0.5, wide[k], 1, 1, (f, x, y, w, h) -> {
                int star = row * 8 + x;
                if (f != 0 || w == 1 || x == 0 || x == w - 1) {
                    return argb(0.92, mix(c.light, c.rim, 0.35 + 0.5 * hash(331, star + f * 200) + 0.15 * Math.sin(t * 2 + row)));
                }
                double twinkle = 0.65 + 0.35 * Math.sin(t * 2.5 + star * 1.9);
                int night = mix(c.core, 0x2A2466, 0.7 * hash(333, star));
                return argb(0.98, hash(332, star) < 0.22 ? mix(night, hash(334, star) < 0.3 ? 0xFFD8A8 : 0xDCE8FF, twinkle) : night);
            });
        }
        loose(to, m, foot.move(0, 5, 3), v(0, 1, 0).add(m.flow).normalize(), wisp);
    }

    static int scale(int rgb, double by) {
        int out = 0;
        for (int s = 16; s >= 0; s -= 8) {
            out |= (int) Math.min(255, (rgb >> s & 255) * by) << s;
        }
        return out;
    }
}
