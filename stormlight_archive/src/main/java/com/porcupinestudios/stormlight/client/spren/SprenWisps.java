package com.porcupinestudios.stormlight.client.spren;

import static com.porcupinestudios.stormlight.client.spren.SoftShapes.UP;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.argb;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.ball;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.curve;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.flame;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.lick;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.mix;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.patch;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.sparks;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.square;
import static com.porcupinestudios.stormlight.client.spren.SoftShapes.tube;
import static com.porcupinestudios.stormlight.client.spren.SprenShapes.hash;

import com.porcupinestudios.stormlight.client.spren.SoftShapes.Glow;
import net.minecraft.world.phys.Vec3;

/**
 * The small, wisp-like forms people see in Roshar, as figures of light (docs/plans/roshar-spren.md). Each stands on the
 * origin, faces +z and is about one unit tall; {@link SprenLooks} says which kind wears which, how big and in what
 * colours. No game classes but {@link Vec3}, so {@code SprenWispsTest} can draw them.
 */
final class SprenWisps {
    /**
     * The moment a figure is drawn in.
     *
     * @param t seconds, for everything that moves by itself
     * @param flow the way the air streams past it, in its own space: nothing at rest, about 1 at full speed
     * @param step where it is in its stride, in radians, and {@code stride} how long that is (0 standing)
     * @param still 0 on the move, 1 at rest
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

    // ---------------------------------------------------------------- honorspren

    /**
     * A wisp of clear light: a big head with a face, hair that is a flame blown back, a slip of a body that runs out in
     * a curled tail, and small flames coming loose behind it.
     */
    static void wisp(Brush to, Moment m, Tint c) {
        double t = m.t;
        double bob = Math.sin(t * 1.7) * 0.012;
        Vec3 blown = m.flow;
        Glow skin = new Glow(c.core, 0.50, c.rim, 1.0, 1.7);
        Glow body = new Glow(c.core, 0.34, c.rim, 0.95, 1.5);
        Glow hair = new Glow(mix(c.core, c.rim, 0.25), 0.40, c.rim, 1.0, 1.4);
        to.halo(v(0, 0.55, -0.04), 0.62, c.light, 0.34);
        to.halo(v(0, 0.62, 0), 0.34, c.light, 0.30);

        // the body: shoulders, a narrow waist, a tail that curls and streams
        Vec3 tip = v(Math.sin(t * 1.3) * 0.05, 0.02, -0.16).add(blown.scale(0.20));
        Vec3[] spine = curve(5, v(0, 0.51 + bob, -0.01), v(0, 0.39 + bob, 0.0), v(0, 0.26, -0.03).add(blown.scale(0.04)),
                v(Math.sin(t * 1.3 + 1) * 0.02, 0.13, -0.04).add(blown.scale(0.10)), tip, tip.add(0.02, 0.05, -0.07).add(blown.scale(0.08)));
        tube(to, spine, 0.085, f -> f < 0.12 ? 0.35 + 5 * f : (1 - f) * (0.92 + 0.25 * Math.sin(f * 7)) + 0.10 * (1 - f), 10, body,
                f -> 1 - 0.45 * f);
        SoftShapes.outline(to, spine, 0.085, f -> f < 0.12 ? 0.35 + 5 * f : (1 - f) * (0.92 + 0.25 * Math.sin(f * 7)) + 0.10 * (1 - f), 0.008, c.rim, f -> 1 - 0.4 * f);
        for (int s = -1; s <= 1; s += 2) { // folds of its dress, each a flame hanging down
            flame(to, lick(v(s * 0.045, 0.33 + bob, -0.01), v(s * 0.55, -1, 0.05), v(s * 0.15, -0.9, -0.5).add(blown.scale(0.8)), 0.30, 0.22,
                    t, 0.3 + s * 0.2, 7), 0.045, 7, body);
        }
        for (int s = -1; s <= 1; s += 2) { // thin arms, hands before it
            double lift = Math.sin(t * 1.1 + s) * 0.015;
            tube(to, curve(4, v(s * 0.075, 0.44 + bob, 0), v(s * 0.125, 0.355 + lift, 0.035), v(s * 0.07, 0.325 + lift, 0.115)), 0.023,
                    f -> 1 - 0.55 * f, 6, body, f -> 0.95);
        }

        // the head: a drop of light, drawn out behind into the first and biggest lock
        Vec3 head = v(0, 0.655 + bob, 0.015);
        double r = 0.150;
        Vec3 back = v(0, 0.30, -1).add(blown.scale(1.3));
        SoftShapes.Profile lock = f -> Math.pow(1 - f, 0.75) * (0.80 + 0.55 * Math.sin(Math.PI * Math.min(1, f * 2.2)) * (1 - f));
        double[][] locks = { // where on the head (across, up, along), how long, how thick, which way it goes (across, up)
                {0, 0.10, -0.40, 0.44, 0.120, 0, 0.35}, {0, 0.62, -0.30, 0.42, 0.080, 0, 0.75}, {-0.50, 0.30, -0.42, 0.34, 0.072, -0.22, 0.20},
                {0.50, 0.30, -0.42, 0.36, 0.072, 0.22, 0.28}, {-0.35, -0.42, -0.45, 0.25, 0.052, -0.20, -0.25}, {0.35, -0.42, -0.45, 0.27, 0.052, 0.20, -0.18},
                {0.12, 0.74, 0.12, 0.27, 0.055, 0.15, 1.15}};
        for (int i = 0; i < locks.length; i++) {
            double[] l = locks[i];
            Vec3 out = v(l[0], l[1], l[2]);
            Vec3 way = back.add(l[5], l[6] - 0.3, 0);
            Vec3[] line = lick(head.add(out.scale(r)), out.normalize().add(0, 0.15, -0.5), way, l[3] * (1 + 0.25 * blown.length()), 0.50, t * 0.8, i * 0.61, 14);
            // what of it lies behind the head does not show through the face
            double hidden = 0.45 * SoftShapes.clamp(-1.5 * out.normalize().dot(to.eye().subtract(head).normalize()));
            tube(to, line, l[4], lock, 9, hair, f -> SoftShapes.clamp((f - hidden) * 5) * (1 - 0.6 * f));
            SoftShapes.outline(to, line, l[4], lock, 0.0075, c.rim, f -> SoftShapes.clamp((f - 0.10 - hidden) * 5) * (1 - 0.35 * f));
        }
        Vec3 hx = v(r * 0.97, 0, 0);
        Vec3 hy = v(0, r * 0.96, 0.012);
        Vec3 hz = v(0, -0.012, r * 1.02);
        ball(to, head, hx, hy, hz, 18, 12, skin);
        SoftShapes.rim(to, head, hx, hy, hz, 0.0085, c.rim, q -> 1.25 + 1.8 * q.z - 0.9 * Math.max(0, q.y)); // open at the back, where the hair is
        // a fringe, parted, lying down over the brow to each side
        for (int s = -1; s <= 1; s += 2) {
            Vec3[] fringe = curve(5, head.add(0.03, r * 0.99, 0.045), head.add(0.03 + s * 0.070, r * 0.80, 0.115), head.add(0.015 + s * 0.135, r * 0.32, 0.105),
                    head.add(s * 0.178, -0.02 + 0.01 * Math.sin(t * 2 + s), 0.045));
            tube(to, fringe, 0.030, f -> Math.sin(Math.PI * (0.18 + 0.82 * f)), 7, hair, f -> 0.8);
            SoftShapes.outline(to, fringe, 0.030, f -> Math.sin(Math.PI * (0.18 + 0.82 * f)), 0.0055, c.rim, f -> 0.75);
        }
        face(to, head, r, c, t);
        sparks(to, head.add(0, 0.12, -0.34).add(blown.scale(0.2)), back.add(0, 0.25, 0).normalize(), 0.40, 0.10, 0.026, 6, t, m.seed, hair);
    }

    /** A young, quick face on a head of radius r: slanted eyes under heavy lids, blinking now and then, and a small mouth. */
    private static void face(Brush to, Vec3 head, double r, Tint c, double t) {
        double blink = t % 4.3;
        double open = blink < 0.16 ? Math.abs(blink - 0.08) / 0.08 : 1;
        int dark = mix(c.core, 0x04101E, 0.80);
        int white = mix(c.rim, 0xFFFFFF, 0.7);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 out = v(s * 0.40, -0.16, 0.90).normalize();
            if (out.dot(to.eye().subtract(head)) < 0) { // its face does not show through the back of its head
                continue;
            }
            Vec3 across = UP.cross(out).normalize().scale(s); // away from the nose
            Vec3 up = out.cross(across).scale(s < 0 ? -1 : 1);
            up = up.y < 0 ? up.scale(-1) : up;
            Vec3 lean = across.add(up.scale(0.22));
            Vec3 at = head.add(out.scale(r * 1.02));
            patch(to, at, lean.scale(0.034), up.scale(0.026 * open + 0.002), argb(0.92, white));
            patch(to, at.add(out.scale(0.003)).add(across.scale(-0.003)), across.scale(0.019), up.scale(0.025 * open + 0.001), argb(0.95, dark));
            if (open > 0.5) {
                patch(to, at.add(out.scale(0.006)).add(up.scale(0.009)).add(across.scale(-0.009 * s)), across.scale(0.006), up.scale(0.007), argb(1, 0xFFFFFF));
            }
            // the lid, and a brow above it
            Vec3 lid = at.add(out.scale(0.004)).add(up.scale(0.020 * open));
            tube(to, new Vec3[] {lid.add(lean.scale(-0.036)).add(up.scale(-0.008)), lid.add(up.scale(0.006)), lid.add(lean.scale(0.044)).add(up.scale(-0.003))}, 0.0055,
                    f -> 0.6 + 0.6 * f, 4, new Glow(dark, 0.9, dark, 0.9, 1), f -> 1);
            Vec3 brow = at.add(up.scale(0.046));
            tube(to, new Vec3[] {brow.add(across.scale(-0.022)).add(up.scale(-0.004)), brow.add(up.scale(0.004)), brow.add(across.scale(0.030)).add(up.scale(0.002))}, 0.004,
                    f -> 1 - 0.5 * f, 4, new Glow(white, 0.7, white, 0.7, 1), f -> 1);
        }
        if (to.eye().z < head.z) {
            return;
        }
        Vec3 lip = head.add(v(0, -0.56, 0.83).normalize().scale(r * 1.02));
        tube(to, new Vec3[] {lip.add(-0.020, 0.005, -0.002), lip, lip.add(0.022, 0.008, -0.002)}, 0.0042, f -> 1, 4, new Glow(dark, 0.8, dark, 0.8, 1), f -> 1);
    }

    // ---------------------------------------------------------------- the imp

    /**
     * The white imp: a great head with a flame for its back, round dark eyes and a wide grin of small teeth, hung low on
     * four thin limbs with long fingers, and a thin tail with a flame at its end.
     */
    static void imp(Brush to, Moment m, Tint c) {
        double t = m.t;
        Vec3 blown = m.flow;
        int shade = mix(c.core, c.light, 0.45);
        Glow flesh = new Glow(shade, 0.92, c.rim, 1.0, 0.8);
        Glow pale = new Glow(mix(c.core, 0xFFFFFF, 0.35), 0.96, c.rim, 1.0, 1.1);
        Glow fire = new Glow(mix(c.rim, c.light, 0.35), 0.34, c.rim, 0.92, 1.2);
        double bob = Math.sin(t * 2.1) * 0.012 + Math.abs(Math.sin(m.step)) * 0.02 * m.stride;
        double tilt = Math.sin(t * 0.7) * 0.16;
        Vec3 head = v(0, 0.40 + bob, 0.14);
        to.halo(head.add(0, 0.12, -0.12), 0.60, c.light, 0.42);
        to.halo(head, 0.30, c.light, 0.35);

        // the trunk, behind and below the head
        Vec3 chest = v(0, 0.36 + bob, -0.02);
        Vec3 rump = v(0, 0.31 + bob * 0.6, -0.19);
        tube(to, curve(4, head.add(0, -0.02, -0.08), chest, rump, rump.add(0, -0.01, -0.05)), 0.062, f -> 0.75 + 0.5 * Math.sin(f * 5) * (1 - f) - 0.55 * f * f,
                8, flesh, f -> 1);

        // four limbs, knees and elbows out, long fingers on the ground
        for (int i = 0; i < 4; i++) {
            int s = i % 2 == 0 ? -1 : 1;
            boolean front = i < 2;
            double swing = Math.sin(m.step + (i == 0 || i == 3 ? 0 : Math.PI));
            double lift = Math.max(0, Math.cos(m.step + (i == 0 || i == 3 ? 0 : Math.PI))) * 0.07 * m.stride;
            Vec3 hip = (front ? chest : rump).add(s * 0.045, -0.01, 0);
            Vec3 foot = v(s * (front ? 0.23 : 0.17), 0.055 + lift, (front ? 0.16 : -0.26) + swing * 0.09 * m.stride);
            Vec3 knee = hip.add(foot).scale(0.5).add(s * 0.10, 0.10 + lift * 0.6, front ? 0.03 : -0.07);
            tube(to, curve(5, hip, knee, foot), 0.021, f -> 1 - 0.42 * f + 0.35 * Math.exp(-90 * (f - 0.5) * (f - 0.5)), 6, flesh, f -> 1);
            for (int k = -1; k <= 1; k++) {
                Vec3 out = v(s * 0.35 + k * 0.62, 0, front ? 1 : 0.55).normalize();
                tube(to, curve(3, foot, foot.add(out.scale(0.045)).add(0, 0.012, 0), foot.add(out.scale(0.085)).add(0, -0.05 - lift * 0.3, 0)), 0.0125,
                        f -> 1.05 - 0.85 * f, 5, flesh, f -> 1);
            }
        }

        // the tail, up and over, and the flame on it
        double wag = Math.sin(t * 1.6) * 0.07;
        Vec3 end = v(wag * 1.6 - 0.08, 0.66, -0.46).add(blown.scale(0.10));
        tube(to, curve(6, rump, v(wag * 0.5, 0.24, -0.34), v(wag - 0.05, 0.40, -0.47), end), 0.017, f -> 1 - 0.45 * f, 6, flesh, f -> 1);
        Vec3 up = v(0.12, 1, -0.1).add(blown.scale(0.9));
        tube(to, lick(end.add(0, -0.02, 0), up, up, 0.24, 0.35, t, 0.4, 9), 0.042, SoftShapes.DROP, 8, pale, f -> 1 - 0.7 * f);
        to.halo(end.add(0, 0.03, 0), 0.15, c.light, 0.5);

        // the head, wider than it is high
        Vec3 x = v(Math.cos(tilt), Math.sin(tilt), 0);
        Vec3 z = v(0, -0.22, 1).normalize();
        Vec3 y = z.cross(x).normalize();
        double rx = 0.155;
        double ry = 0.118;
        double rz = 0.140;
        // its flame, behind and above, the longest in the middle
        double[][] tongues = {{0, 0.9, 0.44, 0.095}, {-0.35, 0.85, 0.46, 0.080}, {0.35, 0.85, 0.48, 0.080}, {-0.65, 0.65, 0.36, 0.065},
                {0.65, 0.65, 0.34, 0.065}, {-0.88, 0.30, 0.30, 0.042}, {0.88, 0.30, 0.31, 0.042}, {-0.18, 0.5, 0.52, 0.085}, {0.2, 0.45, 0.50, 0.085},
                {-0.98, -0.1, 0.24, 0.022}, {0.98, -0.1, 0.26, 0.022}};
        for (int i = 0; i < tongues.length; i++) {
            double[] l = tongues[i];
            Vec3 out = x.scale(l[0] * rx).add(y.scale(l[1] * ry)).add(z.scale(i == 7 || i == 8 ? -rz * 0.8 : -rz * 0.25));
            Vec3 rise = v(l[0] * -0.10 + 0.10, 1, -0.55).add(blown.scale(1.2));
            Vec3[] line = lick(head.add(out.scale(0.72)), out.normalize().add(0, 0.5, -0.4), rise, l[2] * (0.92 + 0.08 * Math.sin(t * 5 + i * 2)), 0.42,
                    t * 1.1, i * 0.47, 12);
            int warm = i % 3 == 2 ? mix(fire.core(), 0xB890F0, 0.5) : fire.core();
            tube(to, line, l[3], SoftShapes.FLAME, 9, new Glow(warm, 0.62, fire.rim(), 0.95, 1.1), f -> Math.pow(1 - f, 0.7));
        }
        // and one long curl off the top of it, whipping slowly
        Vec3 crown = head.add(0.01, ry * 0.8, -0.05);
        double whip = Math.sin(t * 1.2) * 0.05;
        Vec3[] curl = curve(7, crown, crown.add(0.03 + whip * 0.3, 0.22, -0.10), crown.add(0.12 + whip, 0.42, -0.20), crown.add(0.19 + whip * 1.4, 0.53, -0.24),
                crown.add(0.15 + whip * 1.8, 0.62, -0.22));
        for (int k = 0; k < curl.length; k++) {
            curl[k] = curl[k].add(blown.scale(0.45 * k / curl.length));
        }
        tube(to, curl, 0.072, f -> Math.pow(1 - f, 1.15) + 0.05 * (1 - f), 9, new Glow(fire.core(), 0.75, fire.rim(), 1, 1.1), f -> 1 - 0.35 * f);
        ball(to, head, x.scale(rx), y.scale(ry), z.scale(rz), 18, 10, pale);
        // eyes: a dark ring, a pale ring, a dark middle
        for (int s = -1; s <= 1; s += 2) {
            Vec3 n = x.scale(s * 0.62).add(y.scale(0.20)).add(z.scale(0.76)).normalize();
            if (n.dot(to.eye().subtract(head)) < -0.02) {
                continue;
            }
            Vec3 at = head.add(x.scale(n.dot(x) * rx)).add(y.scale(n.dot(y) * ry)).add(z.scale(n.dot(z) * rz));
            Vec3 a = y.cross(n).normalize();
            Vec3 b = n.cross(a);
            double[] sizes = {0.034, 0.026, 0.017, 0.006};
            int[] inks = {0x1E1A2C, 0x6E6C86, 0x08070E, 0xFFFFFF};
            for (int k = 0; k < 4; k++) {
                Vec3 off = k == 3 ? a.scale(-0.006).add(b.scale(0.008)) : Vec3.ZERO;
                patch(to, at.add(n.scale(0.005 + 0.003 * k)).add(off), a.scale(sizes[k]), b.scale(sizes[k]), argb(0.97, inks[k]));
            }
        }
        // the grin: a dark line round the front, turned up at the ends, with teeth
        int bits = 22;
        Vec3 lastTop = null;
        Vec3 lastLow = null;
        for (int k = 0; k <= bits; k++) {
            double f = k / (double) bits * 2 - 1;
            double a = f * 1.18;
            double lift = -0.42 + 0.30 * f * f;
            double gape = 0.17 * (1 - Math.pow(Math.abs(f), 3)) + 0.02;
            Vec3 top = onHead(head, x, y, z, rx, ry, rz, a, lift + gape * 0.5);
            Vec3 low = onHead(head, x, y, z, rx, ry, rz, a, lift - gape * 0.5);
            if (lastTop != null && top.subtract(head).dot(to.eye().subtract(top)) > 0) {
                to.soft(lastTop, top, low, lastLow, argb(0.97, 0x14101E));
                if (k > 2 && k < bits - 1) { // two small teeth, one up, one down
                    Vec3 lift3 = head.subtract(top).normalize().scale(-0.003);
                    Vec3 mid = top.add(low).scale(0.5).add(lift3);
                    to.soft(lastTop.add(lift3), top.add(lift3), mid, mid, argb(0.95, 0xF2F0FA));
                    Vec3 mid2 = lastTop.add(lastLow).scale(0.5).add(lift3);
                    to.soft(lastLow.add(lift3), low.add(lift3), mid2, mid2, argb(0.9, 0xD8D4EA));
                }
            }
            lastTop = top;
            lastLow = low;
        }
        sparks(to, head.add(-0.05, 0.34, -0.16), v(0, 1, -0.35).add(blown).normalize(), 0.42, 0.16, 0.020, 6, t, m.seed, pale);
    }

    private static Vec3 onHead(Vec3 head, Vec3 x, Vec3 y, Vec3 z, double rx, double ry, double rz, double around, double up) {
        double level = Math.sqrt(Math.max(0, 1 - up * up));
        double k = 1.035;
        return head.add(x.scale(Math.sin(around) * level * rx * k)).add(y.scale(up * ry * k)).add(z.scale(Math.cos(around) * level * rz * k));
    }

    // ---------------------------------------------------------------- inkspren

    /** A slip of living ink: the shape of someone in a long coat, black and see-through, oil's colours on its edges. */
    static void ink(Brush to, Moment m, Tint c) {
        double t = m.t;
        Vec3 blown = m.flow;
        Vec3 head = v(0, 0.80 + Math.sin(t * 1.4) * 0.008, 0.01);
        // the edge's colour slides with time and place, as on oil
        java.util.function.DoubleFunction<Glow> oil = p -> new Glow(c.core, 0.88, mix(rainbow(p + t * 0.06), c.rim, 0.25), 0.95, 2.2);
        tube(to, curve(5, v(0, 0.70, 0), v(0, 0.58, 0.005), v(0, 0.42, 0), v(0, 0.30, -0.01)), 0.088, f -> 0.45 + 1.6 * f * Math.exp(-3 * f) + 0.15 * f, 9,
                oil.apply(0.1), f -> 1);
        for (int i = 0; i < 9; i++) { // the coat: long tongues hanging down and trailing off as smoke
            double a = i * 2 * Math.PI / 9 + 0.35;
            Vec3 out = v(Math.sin(a), 0, Math.cos(a));
            Vec3 down = v(out.x * 0.32, -1, out.z * 0.32 - 0.12).add(blown.scale(0.9));
            flame(to, lick(v(out.x * 0.055, 0.50, out.z * 0.045), out.scale(0.35).add(0, -1, 0), down, 0.50 + 0.07 * hash(3, i), 0.13, t * 0.7, i * 0.7, 9),
                    0.056, 7, oil.apply(0.15 + i * 0.11));
        }
        for (int s = -1; s <= 1; s += 2) { // sharp shoulders, straight arms
            flame(to, lick(v(s * 0.05, 0.665, 0), v(s, 0.12, -0.1), v(s, 0.35, -0.35), 0.17, 0.02, t, 0.2, 5), 0.044, 6, oil.apply(0.3 + s * 0.1));
            double swing = Math.sin(m.step) * 0.06 * m.stride * s;
            tube(to, curve(4, v(s * 0.10, 0.655, 0), v(s * 0.135, 0.52, -0.015), v(s * 0.115, 0.385, 0.03 + swing)), 0.027, f -> 1 - 0.5 * f, 6,
                    oil.apply(0.55 + s * 0.1), f -> 1);
        }
        ball(to, head, v(0.075, 0, 0), v(0, 0.095, 0), v(0, 0, 0.08), 14, 9, oil.apply(0.6));
        for (int i = 0; i < 6; i++) { // hair like ink let into water
            double a = (i - 2.5) * 0.42;
            Vec3 out = v(Math.sin(a), 0.75, -0.4).normalize();
            flame(to, lick(head.add(out.scale(0.062)), out, v(Math.sin(a) * 0.4, 0.05, -1).add(blown.scale(1.2)), 0.24, 0.35, t * 0.8, i * 0.53, 8), 0.034, 7,
                    oil.apply(0.7 + i * 0.07));
        }
        for (int s = -1; s <= 1; s += 2) {
            Vec3 n = v(s * 0.40, 0.03, 0.90).normalize();
            Vec3 a = UP.cross(n).normalize();
            patch(to, head.add(n.x * 0.078, n.y * 0.098, n.z * 0.083), a.scale(0.018), UP.scale(0.009).add(a.scale(s * 0.004)), argb(0.95, 0xDCE4FF));
        }
        // the blade that hangs in the air beside it
        double hang = Math.sin(t * 1.2) * 0.012;
        Vec3 hilt = v(-0.235, 0.60 + hang, 0.0);
        tube(to, curve(3, hilt.add(0, 0.09, 0), hilt, hilt.add(0, -0.40, 0.02)), 0.014, f -> f < 0.2 ? 0.6 : 1.15 * (1 - f), 4, oil.apply(0.45), f -> 1);
        tube(to, new Vec3[] {hilt.add(-0.05, 0.015, 0), hilt.add(0.05, 0.015, 0)}, 0.009, f -> 1, 4, oil.apply(0.5), f -> 1);
        sparks(to, v(0, 0.16, -0.05), v(0, -0.25, -0.35).add(blown).normalize(), 0.22, 0.16, 0.018, 7, t * 0.8, m.seed, oil.apply(0.2));
    }

    private static int rainbow(double p) {
        int out = 0;
        for (int i = 0; i < 3; i++) {
            out = out << 8 | (int) (150 + 95 * Math.cos(2 * Math.PI * (p - i / 3.0)));
        }
        return out;
    }

    // ---------------------------------------------------------------- cultivationspren

    /** A shoot of green light that never stops growing: tendrils winding up round each other, leaves, flecks of crystal. */
    static void sprout(Brush to, Moment m, Tint c) {
        double t = m.t;
        Vec3 blown = m.flow;
        Glow stem = new Glow(c.core, 0.55, c.rim, 1.0, 1.5);
        Glow leaf = new Glow(mix(c.core, c.light, 0.4), 0.34, c.rim, 0.95, 1.3);
        Glow crystal = new Glow(0xBFEFE8, 0.55, 0xFFFFFF, 1.0, 1.1);
        to.halo(v(0, 0.45, 0), 0.52, c.light, 0.26);
        for (int s = 0; s < 4; s++) {
            Vec3[] cord = new Vec3[21];
            for (int k = 0; k < cord.length; k++) {
                double f = k / 20.0;
                double a = f * (7.2 - s * 0.5) + s * Math.PI / 2 + t * 0.35;
                double r = 0.155 * Math.sin(Math.PI * Math.pow(f, 0.75) * 0.93 + 0.2) * (1 + 0.07 * Math.sin(t * 1.3 + s * 2 + f * 5));
                double h = f * (0.70 - 0.05 * s);
                cord[k] = v(Math.cos(a) * r, 0.01 + h, Math.sin(a) * r).add(blown.scale(0.28 * f * f));
            }
            tube(to, cord, 0.026, f -> 1.05 - 0.8 * f, 7, stem, f -> 1);
            for (int k = 4 + s; k < 19; k += 4) {
                Vec3 out = v(cord[k].x, 0, cord[k].z);
                out = out.lengthSqr() < 1e-6 ? v(1, 0, 0) : out.normalize();
                double beat = 0.10 * Math.sin(t * 1.7 + k);
                leaf(to, cord[k], out.add(0, 0.75 + beat, 0), 0.15 * (1.1 - k / 26.0), leaf);
            }
            // each ends in a curl, like a fern's
            Vec3 at = cord[20];
            Vec3 out = v(Math.cos(s * 1.57 + t * 0.35), 0, Math.sin(s * 1.57 + t * 0.35));
            Vec3[] curl = new Vec3[14];
            for (int k = 0; k < curl.length; k++) {
                double f = k / 13.0;
                double a = f * 5.6;
                double r = 0.055 * (1 - 0.8 * f);
                curl[k] = at.add(out.scale(0.055 - Math.cos(a) * r)).add(0, Math.sin(a) * r, 0);
            }
            tube(to, curl, 0.010, f -> 1 - 0.5 * f, 6, stem, f -> 1);
        }
        for (int i = 0; i < 5; i++) { // crystals caught in it
            double a = i * 2.4 + t * 0.35;
            double y = 0.14 + 0.11 * i;
            gem(to, v(Math.cos(a) * 0.15, y, Math.sin(a) * 0.15).add(blown.scale(0.28 * y * y * 2)), 0.026 + 0.008 * hash(9, i), crystal);
        }
        // two crystal eyes, looking out of it
        for (int s = -1; s <= 1; s += 2) {
            Vec3 at = v(s * 0.058, 0.50, 0.150).add(blown.scale(0.10));
            to.halo(at, 0.07, 0xBFF0E8, 0.5);
            gem(to, at, 0.030, crystal);
        }
        sparks(to, v(0, 0.35, 0), v(0, 1, 0).add(blown).normalize(), 0.50, 0.24, 0.012, 8, t * 0.7, m.seed, leaf);
    }

    private static void leaf(Brush to, Vec3 root, Vec3 way, double length, Glow glow) {
        Vec3 w = way.normalize();
        Vec3 side = square(w);
        Vec3 out = w.cross(side);
        Vec3[] mid = new Vec3[6];
        for (int i = 0; i < 6; i++) {
            double f = i / 5.0;
            mid[i] = root.add(w.scale(length * f)).add(0, -0.35 * length * f * f, 0);
        }
        int rim = glow.at(1, 1);
        int core = glow.at(0, 1);
        for (int i = 0; i < 5; i++) {
            double a = 0.27 * length * Math.sin(Math.PI * Math.pow(i / 5.0, 0.8));
            double b = 0.27 * length * Math.sin(Math.PI * Math.pow((i + 1) / 5.0, 0.8));
            for (int s = -1; s <= 1; s += 2) {
                Vec3 fold = side.scale(s).add(out.scale(0.35));
                to.soft(mid[i], mid[i + 1], mid[i + 1].add(fold.scale(b)), mid[i].add(fold.scale(a)), core, core, rim, rim);
            }
        }
    }

    private static void gem(Brush to, Vec3 at, double r, Glow glow) {
        tube(to, new Vec3[] {at.add(0, -r * 1.5, 0), at.add(0, r * 0.3, 0), at.add(0, r * 1.7, 0)}, r, f -> f > 0.3 && f < 0.7 ? 1 : 0, 5, glow, f -> 1);
    }

    // ---------------------------------------------------------------- mistspren

    /** Light with no lamp: a ring of mist turning over the ground, and when it rests, stems of light opening like flowers. */
    static void bloom(Brush to, Moment m, Tint c) {
        double t = m.t;
        Vec3 blown = m.flow;
        int[] tints = {0xFFFFFF, 0xD2E6FF, 0xFFE9CC, 0xE6D4FF, 0xCFFFEC};
        to.halo(v(0, 0.10, 0), 0.60, c.light, 0.30);
        to.halo(v(0, 0.40, 0), 0.42, c.light, 0.20);
        for (int i = 0; i < 6; i++) { // mist
            double a0 = i * Math.PI / 3 + t * (0.45 + 0.05 * i);
            Vec3[] ring = new Vec3[14];
            for (int k = 0; k < ring.length; k++) {
                double f = k / 13.0;
                double a = a0 + f * 2.3;
                double r = 0.25 + 0.07 * Math.sin(t * 0.8 + i * 2 + f * 3);
                ring[k] = v(Math.cos(a) * r, 0.05 + 0.10 * f * hash(5, i) + 0.02 * Math.sin(t + i + f * 4), Math.sin(a) * r).add(blown.scale(0.35 * (1 - f)));
            }
            tube(to, ring, 0.042, f -> Math.sin(Math.PI * f), 7, new Glow(c.core, 0.10, mix(c.rim, tints[i % 5], 0.5), 0.34, 0.8), f -> 1);
        }
        double up = 0.35 + 0.65 * m.still;
        for (int i = 0; i < 7; i++) {
            double a = i * 2.4 + 0.3 * Math.sin(t * 0.3 + i);
            double r = i == 0 ? 0 : 0.05 + 0.017 * i;
            double h = up * (i == 0 ? 0.80 : 0.34 + 0.34 * hash(21, i));
            Vec3 foot = v(Math.cos(a) * r, 0.02, Math.sin(a) * r);
            Vec3 lean = v(Math.cos(a) * r * 2.0, 1, Math.sin(a) * r * 2.0).add(blown.scale(0.9));
            Vec3[] stem = lick(foot, UP, lean, h, 0.10, t * 0.5, i * 0.77, 8);
            int tint = tints[i % 5];
            Glow g = new Glow(mix(c.core, tint, 0.5), 0.35, mix(c.rim, tint, 0.6), 0.95, 1.3);
            tube(to, stem, 0.013, f -> 1 - 0.5 * f, 6, g, f -> 0.35 + 0.65 * f);
            // the flower: petals of clear light, opening and closing
            double open = 0.45 + 0.30 * Math.sin(t * 0.9 + i * 1.3);
            Vec3 top = stem[8];
            int petals = i == 0 ? 7 : 5;
            for (int k = 0; k < petals; k++) {
                double b = k * 2 * Math.PI / petals + i + t * 0.12;
                leaf(to, top, v(Math.cos(b) * open, 1 - open * 0.7, Math.sin(b) * open), (i == 0 ? 0.20 : 0.13) * up, g);
            }
            to.halo(top.add(0, 0.03, 0), i == 0 ? 0.13 : 0.08, mix(tint, c.light, 0.3), 0.55);
        }
        sparks(to, v(0, 0.2, 0), v(0, 1, 0).add(blown).normalize(), 0.62, 0.26, 0.011, 9, t * 0.55, m.seed, new Glow(0xFFFFFF, 0.8, c.rim, 1, 1));
    }

    // ---------------------------------------------------------------- Reachers

    /** A little comet: a bright heart in a skin of light, tails of flame blown out behind, motes circling it. */
    static void comet(Brush to, Moment m, Tint c) {
        double t = m.t;
        double mood = 0.85 + 0.15 * Math.sin(t * 1.4 + Math.sin(t * 0.46) * 2);
        Vec3 at = v(0, 0.5, 0);
        Vec3 way = m.flow.scale(1.6).add(0, 0.55, -0.55);
        to.halo(at, 0.72 * mood, c.light, 0.40);
        to.halo(at, 0.34, c.light, 0.55 * mood);
        Glow fire = new Glow(c.core, 0.30, c.rim, 0.95, 1.3);
        double run = 0.55 + 0.45 * Math.min(1, m.flow.length());
        for (int i = 0; i < 8; i++) {
            double a = i * 2 * Math.PI / 7 + t * 0.5;
            Vec3 side = square(way);
            Vec3 other = way.normalize().cross(side);
            Vec3 out = i == 7 ? Vec3.ZERO : side.scale(Math.cos(a)).add(other.scale(Math.sin(a)));
            flame(to, lick(at.add(out.scale(0.10)), out.add(way.scale(0.4)), way.subtract(out.scale(0.25)), run * (i == 7 ? 1.0 : 0.55 + 0.2 * hash(2, i)), 0.28, t * 1.3,
                    i * 0.51, 10), i == 7 ? 0.13 : 0.075, 8, fire);
        }
        Vec3 shell = v(0.150 + 0.008 * Math.sin(t * 2.3), 0, 0);
        ball(to, at, shell, v(0, 0.150, 0), v(0, 0, 0.150), 16, 10, new Glow(c.core, 0.22, c.rim, 0.85, 1.8));
        SoftShapes.rim(to, at, shell, v(0, 0.150, 0), v(0, 0, 0.150), 0.010, c.rim, q -> 0.8);
        ball(to, at, v(0.070, 0, 0), v(0, 0.070, 0), v(0, 0, 0.070), 12, 8, new Glow(0xFFFFFF, 1, mix(c.rim, 0xFFFFFF, 0.5), 0.6, 1));
        to.halo(at, 0.17, 0xFFFFFF, 0.8 * mood);
        for (int i = 0; i < 3; i++) { // motes going round, each with a thread of light behind it
            Vec3[] arc = new Vec3[9];
            for (int k = 0; k < arc.length; k++) {
                double a = t * (1.5 + 0.35 * i) + i * 2.1 - k * 0.13;
                Vec3 flat = v(Math.cos(a) * 0.31, 0, Math.sin(a) * 0.31);
                double lean = 0.5 + i * 0.9;
                arc[k] = at.add(flat.x, flat.z * Math.sin(lean), flat.z * Math.cos(lean));
            }
            tube(to, arc, 0.020, f -> Math.sqrt(Math.min(1, f * 5 + 0.02)) * Math.pow(1 - f, 1.2), 6, new Glow(0xFFFFFF, 0.9, c.rim, 1, 1), f -> 1 - f);
        }
        sparks(to, at.add(way.normalize().scale(0.25)), way.normalize(), 0.55, 0.12, 0.022, 6, t, m.seed, fire);
    }

    // ---------------------------------------------------------------- peakspren

    /** An ember that wears stones: a low, heavy flame with two hot eyes, and broken rock hanging round it in the shape of a hunched back. */
    static void ember(Brush to, Moment m, Tint c) {
        double t = m.t;
        Vec3 blown = m.flow;
        double breath = Math.sin(t * 1.3) * 0.5 + 0.5;
        Glow fire = new Glow(c.light, 0.50, c.rim, 0.95, 1.3);
        Vec3 heart = v(0, 0.33 + breath * 0.012, 0);
        to.halo(heart, 0.52, c.light, 0.34 + 0.10 * breath);
        ball(to, heart, v(0.150, 0, 0), v(0, 0.165, 0), v(0, 0, 0.145), 14, 10, fire);
        SoftShapes.rim(to, heart, v(0.150, 0, 0), v(0, 0.165, 0), v(0, 0, 0.145), 0.008, c.rim, q -> 0.7 - 0.8 * q.y);
        double[][] tongues = {{0, 0, 0.44, 0.120}, {-0.55, 0.1, 0.30, 0.075}, {0.55, -0.1, 0.32, 0.075}, {0.1, -0.7, 0.34, 0.080}, {-0.15, 0.6, 0.22, 0.060}};
        for (int i = 0; i < tongues.length; i++) {
            double[] l = tongues[i];
            Vec3 root = heart.add(l[0] * 0.13, 0.055, l[1] * 0.13);
            Vec3[] line = lick(root, v(l[0], 1, l[1]), v(-l[0] * 0.2, 1, -0.12 - l[1] * 0.2).add(blown.scale(1.1)), l[2], 0.42, t * 1.2, i * 0.57, 11);
            flame(to, line, l[3], 8, fire);
            SoftShapes.outline(to, line, l[3], SoftShapes.FLAME, 0.006, c.rim, f -> SoftShapes.clamp((f - 0.2) * 4) * 0.8 * (1 - f * 0.5));
        }
        for (int i = 0; i < 5; i++) { // what it stands on: thin roots of fire, feeling for the ground
            double a = i * 2 * Math.PI / 5 + 0.3;
            Vec3 out = v(Math.sin(a), 0, Math.cos(a));
            flame(to, lick(heart.add(out.scale(0.07)).add(0, -0.10, 0), out.scale(0.4).add(0, -1, 0), v(out.x * 0.3, -1, out.z * 0.3).add(blown), 0.21, 0.25, t, i * 0.4, 7), 0.045, 7, fire);
        }
        // the stones: a mantle over back and shoulders, two great fists, chips drifting under
        double[][] rocks = {{0, 0.50, -0.13, 0.115, 0.060, 0.080}, {-0.135, 0.455, -0.07, 0.085, 0.070, 0.085}, {0.135, 0.460, -0.07, 0.085, 0.075, 0.085},
                {-0.170, 0.330, -0.06, 0.055, 0.075, 0.070}, {0.172, 0.325, -0.06, 0.055, 0.075, 0.070}, {0, 0.350, -0.185, 0.095, 0.090, 0.045},
                {-0.09, 0.215, -0.12, 0.060, 0.050, 0.055}, {0.09, 0.210, -0.12, 0.060, 0.050, 0.055}, {0, 0.180, 0.125, 0.080, 0.048, 0.045}};
        for (int i = 0; i < rocks.length; i++) {
            double[] p = rocks[i];
            double apart = 1.05 + 0.07 * breath + 0.03 * Math.sin(t * 0.9 + i * 1.7);
            stone(to, v(p[0] * apart, heart.y + (p[1] - 0.33) * apart, p[2] * apart), p[3], p[4], p[5], 61 + i, c.core);
        }
        for (int s = -1; s <= 1; s += 2) {
            double swing = Math.sin(m.step) * 0.08 * m.stride * s;
            Vec3 fist = v(s * 0.245, 0.150 + 0.015 * Math.sin(t * 1.1 + s), 0.09 + swing);
            stone(to, fist, 0.078, 0.070, 0.078, 31 + s, c.core);
            tube(to, curve(5, heart.add(s * 0.11, 0.06, 0.01), v(s * 0.225, 0.33, 0.03 + swing * 0.5), fist), 0.030, f -> 0.9 - 0.5 * f, 6, fire, f -> 0.8);
            Vec3 at = heart.add(s * 0.052, 0.035, 0.136);
            to.halo(at, 0.050, c.rim, 0.8);
            patch(to, at, v(0.022, s * 0.007, 0), v(0, 0.013, 0), argb(1, mix(c.rim, 0xFFFFFF, 0.7)));
        }
        for (int i = 0; i < 6; i++) { // chips going slowly round
            double a = i * 1.05 + t * 0.4;
            double r = 0.25 + 0.05 * hash(4, i);
            stone(to, v(Math.cos(a) * r, 0.20 + 0.42 * hash(6, i) + 0.02 * Math.sin(t + i), Math.sin(a) * r), 0.022, 0.020, 0.022, 91 + i, c.core);
        }
        sparks(to, heart.add(0, 0.15, 0), v(0, 1, -0.1).add(blown).normalize(), 0.50, 0.18, 0.012, 9, t, m.seed, fire);
    }

    // ---------------------------------------------------------------- highspren

    /** A tear in the air with the night behind it: a tall slit full of stars, its lips curling like smoke. */
    static void rift(Brush to, Moment m, Tint c) {
        double t = m.t;
        Vec3 blown = m.flow;
        // it always turns its opening to whoever looks
        Vec3 view = v(to.eye().x, 0, to.eye().z);
        view = view.lengthSqr() < 1e-6 ? v(0, 0, 1) : view.normalize();
        Vec3 side = UP.cross(view);
        to.halo(v(0, 0.5, 0).subtract(view.scale(0.05)), 0.60, c.light, 0.34);
        int n = 26;
        Vec3[] left = new Vec3[n + 1];
        Vec3[] right = new Vec3[n + 1];
        Vec3[] mid = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            double f = i / (double) n;
            double w = 0.125 * Math.pow(Math.sin(Math.PI * f), 1.4) * (1 + 0.10 * Math.sin(t * 1.1 + f * 4));
            double lean = 0.035 * Math.sin(f * 5.5 + t * 0.7) + 0.022 * Math.sin(f * 13 - t * 0.9);
            mid[i] = v(0, 0.05 + 0.90 * f, 0).add(side.scale(lean)).add(blown.scale(0.22 * f * f));
            left[i] = mid[i].add(side.scale(-w * (1 + 0.16 * Math.sin(f * 17 + t))));
            right[i] = mid[i].add(side.scale(w * (1 + 0.16 * Math.sin(f * 14 - t * 1.2))));
        }
        int deep = argb(0.97, c.core);
        int lip = argb(0.92, mix(c.core, c.light, 0.45));
        for (int i = 0; i < n; i++) {
            to.soft(left[i], left[i + 1], mid[i + 1], mid[i], lip, lip, deep, deep);
            to.soft(mid[i], mid[i + 1], right[i + 1], right[i], deep, deep, lip, lip);
        }
        for (int i = 0; i < 34; i++) { // stars, fixed in the night behind and so sliding a little as you walk past
            double f = 0.08 + 0.84 * hash(77, i);
            int k = (int) (f * n);
            double drift = (hash(78, i) * 2 - 1 + Math.atan2(view.x, view.z) * 0.8) % 2;
            drift = drift > 1 ? drift - 2 : drift < -1 ? drift + 2 : drift;
            double half = right[k].subtract(mid[k]).length() * 0.88;
            double r = (0.0025 + 0.0055 * Math.pow(hash(79, i), 3)) * (0.75 + 0.25 * Math.sin(t * 3 + i * 1.9));
            Vec3 at = mid[k].add(side.scale(drift * half)).add(view.scale(0.004));
            int color = mix(0xFFFFFF, hash(80, i) < 0.3 ? 0xFFD8A8 : 0xA8C8FF, 0.6 * hash(81, i));
            to.soft(at.add(0, r * 2.4, 0), at.add(side.scale(r * 0.7)), at.add(0, -r * 2.4, 0), at.add(side.scale(-r * 0.7)), argb(0.95, color));
            to.soft(at.add(side.scale(r * 2.4)), at.add(0, r * 0.7, 0), at.add(side.scale(-r * 2.4)), at.add(0, -r * 0.7, 0), argb(0.95, color));
        }
        Glow edge = new Glow(c.light, 0.30, c.rim, 0.95, 1.2);
        for (Vec3[] line : new Vec3[][] {left, right}) {
            SoftShapes.outline(to, line, 0.0045, f -> 1, 0.012, c.rim, f -> 0.75 + 0.25 * Math.sin(f * 9 + t * 2));
        }
        for (int i = 0; i < 8; i++) { // wisps coming off the lips
            boolean l = i % 2 == 0;
            int k = 5 + i * 5 / 2;
            Vec3 root = (l ? left : right)[Math.min(n - 1, k)];
            Vec3 out = side.scale(l ? -1 : 1);
            Vec3 rise = v(0, 1, 0).add(out.scale(0.15)).add(blown.scale(1.3));
            Vec3[] line = lick(root, out.scale(0.35).add(0, 1, 0), rise, 0.24 + 0.12 * hash(12, i), 0.55, t * 0.8, i * 0.53, 9);
            flame(to, line, 0.040, 7, edge);
        }
        sparks(to, v(0, 0.55, 0), v(0, 1, 0).add(blown).normalize(), 0.45, 0.20, 0.010, 7, t * 0.7, m.seed, edge);
    }

    /** A rough stone: twenty flat faces, knocked about, each its own shade. */
    private static void stone(Brush to, Vec3 at, double rx, double ry, double rz, long seed, int rgb) {
        double g = (1 + Math.sqrt(5)) / 2;
        double[][] p = {{-1, g, 0}, {1, g, 0}, {-1, -g, 0}, {1, -g, 0}, {0, -1, g}, {0, 1, g}, {0, -1, -g}, {0, 1, -g}, {g, 0, -1}, {g, 0, 1}, {-g, 0, -1}, {-g, 0, 1}};
        int[][] f = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8}, {3, 9, 4}, {3, 4, 2},
                {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        Vec3[] q = new Vec3[12];
        for (int i = 0; i < 12; i++) {
            double k = (0.82 + 0.36 * hash(seed, i)) / 1.9;
            q[i] = at.add(p[i][0] * k * rx, p[i][1] * k * ry, p[i][2] * k * rz);
        }
        for (int i = 0; i < 20; i++) {
            Vec3 a = q[f[i][0]];
            Vec3 b = q[f[i][1]];
            Vec3 c = q[f[i][2]];
            Vec3 out = b.subtract(a).cross(c.subtract(a)).normalize();
            if (out.dot(a.subtract(at)) < 0) {
                out = out.scale(-1);
            }
            double shade = 0.80 + 0.36 * hash(seed, i + 40);
            to.lit(a, b, c, c, out, argb(1, scale(rgb, shade)));
        }
    }

    static int scale(int rgb, double by) {
        int out = 0;
        for (int s = 16; s >= 0; s -= 8) {
            out |= (int) Math.min(255, (rgb >> s & 255) * by) << s;
        }
        return out;
    }
}
