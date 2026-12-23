package com.porcupinestudios.stormlight.client.spren;

import net.minecraft.world.phys.Vec3;

/**
 * Round, see-through shapes for beings of light: tubes along a curve, balls, flames. They are clear in the middle and
 * bright at their edges, as a soap bubble or a flame is, which is what makes them look like light and not like a thing.
 * No game classes but {@link Vec3}.
 */
final class SoftShapes {
    static final Vec3 UP = new Vec3(0, 1, 0);

    /**
     * How a being of light is coloured.
     *
     * @param core its middle, seen straight through, and how solid that is (0 to 1)
     * @param rim its edges, and how solid those are
     * @param sharp how thin the bright edge is: 1 wide, 4 a line
     */
    record Glow(int core, double coreAlpha, int rim, double rimAlpha, double sharp) {
        int at(double edge, double fade) {
            double k = Math.pow(edge, sharp);
            return argb((coreAlpha + (rimAlpha - coreAlpha) * k) * fade, mix(core, rim, k));
        }

        Glow faded(double by) {
            return new Glow(core, coreAlpha * by, rim, rimAlpha * by, sharp);
        }
    }

    /** A width along a length: 0 at the root to 1 at the tip. */
    @FunctionalInterface
    interface Profile {
        double at(double f);
    }

    /** A flame: swells just past its root, then runs out to nothing. */
    static final Profile FLAME = f -> Math.pow(1 - f, 0.9) * (0.62 + 1.5 * f * Math.exp(-3.2 * f));
    /** A drop: round at the root, drawn out at the tip. */
    static final Profile DROP = f -> f < 0.22 ? Math.sqrt(1 - sq((0.22 - f) / 0.22)) : Math.pow((1 - f) / 0.78, 1.5);
    static final Profile LIMB = f -> 1 - 0.35 * f;

    private SoftShapes() {
    }

    static double sq(double v) {
        return v * v;
    }

    static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    static int argb(double alpha, int rgb) {
        return (int) (clamp(alpha) * 255) << 24 | rgb & 0xFFFFFF;
    }

    static int mix(int a, int b, double k) {
        double f = clamp(k);
        int out = 0;
        for (int s = 0; s <= 16; s += 8) {
            out |= (int) ((a >> s & 255) * (1 - f) + (b >> s & 255) * f) << s;
        }
        return out;
    }

    /** Any direction square to one. */
    static Vec3 square(Vec3 to) {
        Vec3 s = to.cross(Math.abs(to.y) > 0.9 * to.length() ? new Vec3(1, 0, 0) : UP);
        return s.normalize();
    }

    /** A smooth curve through a few points, {@code steps} pieces between each two. */
    static Vec3[] curve(int steps, Vec3... p) {
        Vec3[] out = new Vec3[(p.length - 1) * steps + 1];
        for (int i = 0; i < p.length - 1; i++) {
            Vec3 a = p[Math.max(0, i - 1)];
            Vec3 b = p[i];
            Vec3 c = p[i + 1];
            Vec3 d = p[Math.min(p.length - 1, i + 2)];
            for (int k = 0; k < steps; k++) {
                double t = k / (double) steps;
                double t2 = t * t;
                double t3 = t2 * t;
                out[i * steps + k] = b.scale(2).add(c.subtract(a).scale(t))
                        .add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(t2))
                        .add(b.scale(3).subtract(a).subtract(c.scale(3)).add(d).scale(t3)).scale(0.5);
            }
        }
        out[out.length - 1] = p[p.length - 1];
        return out;
    }

    /** A round tube along a line, its width by a profile; {@code fade} is how solid it is from root to tip. */
    static void tube(Brush to, Vec3[] line, double radius, Profile wide, int sides, Glow glow, Profile fade) {
        int n = line.length;
        Vec3 side = null;
        Vec3[] before = null;
        Vec3[] outBefore = null;
        int[] colorBefore = null;
        for (int i = 0; i < n; i++) {
            Vec3 along = line[Math.min(n - 1, i + 1)].subtract(line[Math.max(0, i - 1)]);
            along = along.lengthSqr() < 1e-12 ? UP : along.normalize();
            // carried along the line, so the tube does not twist
            side = side == null ? square(along) : side.subtract(along.scale(side.dot(along)));
            side = side.lengthSqr() < 1e-9 ? square(along) : side.normalize();
            Vec3 other = along.cross(side);
            double f = i / (double) (n - 1);
            double r = radius * Math.max(0, wide.at(f));
            Vec3 view = to.eye().subtract(line[i]).normalize();
            Vec3[] ring = new Vec3[sides];
            Vec3[] outs = new Vec3[sides];
            int[] colors = new int[sides];
            double solid = fade.at(f);
            // looked at along its length it would be all edge: count only what turns away sideways
            for (int s = 0; s < sides; s++) {
                double a = s * 2 * Math.PI / sides;
                Vec3 out = side.scale(Math.cos(a)).add(other.scale(Math.sin(a)));
                ring[s] = line[i].add(out.scale(r));
                outs[s] = out;
                colors[s] = glow.at(1 - Math.abs(out.dot(view)), solid);
            }
            if (before != null) {
                for (int s = 0; s < sides; s++) {
                    int q = (s + 1) % sides;
                    if (outBefore[s].add(outBefore[q]).add(outs[s]).add(outs[q]).dot(view) > -0.15) { // the near side only
                        to.soft(before[s], before[q], ring[q], ring[s], colorBefore[s], colorBefore[q], colors[q], colors[s]);
                    }
                }
            }
            before = ring;
            outBefore = outs;
            colorBefore = colors;
        }
    }

    /** A bright line round the outside of a tube as the eye sees it, soft on both sides: what makes a flame look drawn in light. */
    static void outline(Brush to, Vec3[] line, double radius, Profile wide, double thick, int rgb, Profile fade) {
        int n = line.length;
        Vec3[] was = null;
        double solid = 0;
        for (int i = 0; i < n; i++) {
            Vec3 along = line[Math.min(n - 1, i + 1)].subtract(line[Math.max(0, i - 1)]);
            Vec3 view = to.eye().subtract(line[i]).normalize();
            Vec3 over = along.cross(view);
            double length = along.length();
            // a tube seen end on has no sides
            double facing = length < 1e-9 ? 0 : over.length() / length;
            over = over.lengthSqr() < 1e-12 ? UP : over.normalize();
            double f = i / (double) (n - 1);
            double r = radius * Math.max(0, wide.at(f));
            double w = Math.min(thick, r * 0.9 + thick * 0.25);
            Vec3 near = line[i].add(view.scale(r * 0.25));
            Vec3[] now = new Vec3[6];
            for (int s = 0; s < 2; s++) {
                Vec3 way = over.scale(s == 0 ? 1 : -1);
                now[s * 3] = near.add(way.scale(Math.max(0, r - w * 1.6)));
                now[s * 3 + 1] = near.add(way.scale(r));
                now[s * 3 + 2] = near.add(way.scale(r + w));
            }
            double k = fade.at(f) * clamp(facing * 1.6 - 0.2);
            if (was != null) {
                int a = argb(solid, rgb);
                int b = argb(k, rgb);
                for (int s = 0; s < 6; s += 3) {
                    to.soft(was[s], was[s + 1], now[s + 1], now[s], argb(0, rgb), a, b, argb(0, rgb));
                    to.soft(was[s + 1], was[s + 2], now[s + 2], now[s + 1], a, argb(0, rgb), argb(0, rgb), b);
                }
            }
            was = now;
            solid = k;
        }
    }

    /** The same bright line round an egg; the part of it for which {@code where} is 0 is left open. */
    static void rim(Brush to, Vec3 at, Vec3 x, Vec3 y, Vec3 z, double thick, int rgb, java.util.function.ToDoubleFunction<Vec3> where) {
        Vec3 view = to.eye().subtract(at).normalize();
        // the outline is the circle square to the view, once the egg is squashed to a ball
        Vec3 flat = new Vec3(view.dot(x) / x.length(), view.dot(y) / y.length(), view.dot(z) / z.length());
        flat = new Vec3(flat.x / x.length(), flat.y / y.length(), flat.z / z.length()).normalize();
        Vec3 u = square(flat);
        Vec3 v = flat.cross(u);
        int n = 32;
        Vec3 last = null;
        Vec3 lastOut = null;
        double lastK = 0;
        for (int i = 0; i <= n; i++) {
            double a = i * 2 * Math.PI / n;
            Vec3 q = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
            Vec3 out = x.scale(q.x).add(y.scale(q.y)).add(z.scale(q.z));
            Vec3 p = at.add(out);
            Vec3 dir = out.normalize();
            double k = clamp(where.applyAsDouble(q));
            if (last != null) {
                int c0 = argb(lastK, rgb);
                int c1 = argb(k, rgb);
                int none = argb(0, rgb);
                to.soft(last.subtract(lastOut.scale(thick * 1.6)), last, p, p.subtract(dir.scale(thick * 1.6)), none, c0, c1, none);
                to.soft(last, last.add(lastOut.scale(thick)), p.add(dir.scale(thick)), p, c0, none, none, c1);
            }
            last = p;
            lastOut = dir;
            lastK = k;
        }
    }

    /** An egg of light: half sizes along its own axes. */
    static void ball(Brush to, Vec3 at, Vec3 x, Vec3 y, Vec3 z, int around, int up, Glow glow) {
        Vec3[][] p = new Vec3[up + 1][around + 1];
        int[][] c = new int[up + 1][around + 1];
        double[][] near = new double[up + 1][around + 1];
        double lx = 1 / x.lengthSqr();
        double ly = 1 / y.lengthSqr();
        double lz = 1 / z.lengthSqr();
        for (int j = 0; j <= up; j++) {
            double b = Math.PI * j / up - Math.PI / 2;
            for (int i = 0; i <= around; i++) {
                double a = 2 * Math.PI * i / around;
                double cx = Math.cos(b) * Math.cos(a);
                double cy = Math.sin(b);
                double cz = Math.cos(b) * Math.sin(a);
                p[j][i] = at.add(x.scale(cx)).add(y.scale(cy)).add(z.scale(cz));
                Vec3 out = x.scale(cx * lx).add(y.scale(cy * ly)).add(z.scale(cz * lz)).normalize();
                near[j][i] = out.dot(to.eye().subtract(p[j][i]).normalize());
                c[j][i] = glow.at(1 - Math.max(0, near[j][i]), 1);
            }
        }
        for (int j = 0; j < up; j++) {
            for (int i = 0; i < around; i++) {
                if (near[j][i] + near[j + 1][i] + near[j][i + 1] + near[j + 1][i + 1] > 0) {
                    to.soft(p[j][i], p[j][i + 1], p[j + 1][i + 1], p[j + 1][i], c[j][i], c[j][i + 1], c[j + 1][i + 1], c[j + 1][i]);
                }
            }
        }
    }

    /** A flat patch lying on something, as an eye does: half sizes along two directions. */
    static void patch(Brush to, Vec3 at, Vec3 x, Vec3 y, int color) {
        int n = 10;
        for (int i = 0; i < n; i += 2) {
            Vec3[] q = new Vec3[3];
            for (int k = 0; k < 3; k++) {
                double a = (i + k) * 2 * Math.PI / n;
                q[k] = at.add(x.scale(Math.cos(a))).add(y.scale(Math.sin(a)));
            }
            to.soft(at, q[0], q[1], q[2], color);
        }
    }

    /** The line of a tongue of flame: leaves its root one way, is carried another, and licks from side to side. */
    static Vec3[] lick(Vec3 root, Vec3 first, Vec3 then, double length, double wave, double t, double seed, int steps) {
        Vec3[] out = new Vec3[steps + 1];
        out[0] = root;
        Vec3 at = root;
        for (int i = 1; i <= steps; i++) {
            double f = i / (double) steps;
            Vec3 way = first.scale(1 - f).add(then.scale(f));
            way = way.lengthSqr() < 1e-9 ? UP : way.normalize();
            Vec3 side = square(way);
            Vec3 other = way.cross(side);
            double a = t * 3.1 - f * 5 + seed * 6.3;
            Vec3 sway = side.scale(Math.sin(a)).add(other.scale(Math.cos(a * 0.8 + seed * 4))).scale(wave * f);
            at = at.add(way.add(sway).normalize().scale(length / steps));
            out[i] = at;
        }
        return out;
    }

    static void flame(Brush to, Vec3[] line, double radius, int sides, Glow glow) {
        tube(to, line, radius, FLAME, sides, glow, f -> 1 - 0.55 * f * f);
    }

    /** Small flames that have come loose: each leaves a place, drifts the way the rest blow and goes out. */
    static void sparks(Brush to, Vec3 from, Vec3 way, double reach, double spread, double size, int count, double t, long seed,
            Glow glow) {
        Vec3 side = square(way);
        Vec3 other = way.normalize().cross(side);
        for (int i = 0; i < count; i++) {
            double f = t * (0.35 + 0.2 * SprenShapes.hash(seed, i)) + SprenShapes.hash(seed, i + 50);
            long turn = (long) Math.floor(f);
            f -= turn;
            double a = SprenShapes.hash(seed + turn, i + 100) * 2 * Math.PI;
            double off = spread * (0.35 + 0.65 * SprenShapes.hash(seed + turn, i + 150)) * (0.5 + f);
            Vec3 at = from.add(way.scale(reach * f)).add(side.scale(Math.cos(a) * off)).add(other.scale(Math.sin(a) * off));
            double life = Math.sin(Math.PI * Math.min(1, f * 1.02));
            double r = size * (0.5 + 0.5 * SprenShapes.hash(seed + turn, i + 200)) * life;
            if (r < size * 0.08) {
                continue;
            }
            tube(to, lick(at, way, way, r * 6, 0.5, t * 1.4, i * 0.37, 5), r, DROP, 6, glow.faded(life), g -> 1 - 0.5 * g);
        }
    }
}
