package com.porcupinestudios.stormlight.client.spren;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draws what a {@link Brush} is given into a picture, blended the way the game's render types do, so figures can be looked at in a test. */
final class Sketch implements Brush {
    private record Quad(Vec3[] p, int[] c, double far) {
    }

    private record Halo(Vec3 at, double size, int rgb, double bright) {
    }

    private final Vec3 eye;
    private final List<Quad> soft = new ArrayList<>();
    private final List<Quad> hard = new ArrayList<>();
    private final List<Halo> halos = new ArrayList<>();
    double x0 = 1e9;
    double y0 = 1e9;
    double z0 = 1e9;
    double x1 = -1e9;
    double y1 = -1e9;
    double z1 = -1e9;
    boolean broken;

    Sketch(Vec3 eye) {
        this.eye = eye;
    }

    int quads() {
        return soft.size() + hard.size();
    }

    AABB box() {
        return new AABB(x0, y0, z0, x1, y1, z1);
    }

    private Quad quad(Vec3[] p, int... c) {
        Vec3 mid = Vec3.ZERO;
        for (Vec3 v : p) {
            broken |= !Double.isFinite(v.x + v.y + v.z);
            x0 = Math.min(x0, v.x);
            y0 = Math.min(y0, v.y);
            z0 = Math.min(z0, v.z);
            x1 = Math.max(x1, v.x);
            y1 = Math.max(y1, v.y);
            z1 = Math.max(z1, v.z);
            mid = mid.add(v.scale(0.25));
        }
        return new Quad(p, c, mid.distanceToSqr(eye));
    }

    @Override
    public Vec3 eye() {
        return eye;
    }

    @Override
    public void soft(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
        soft.add(quad(new Vec3[] {a, b, c, d}, ca, cb, cc, cd));
    }

    @Override
    public void lit(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 out, int color) {
        double l = Math.min(1, 0.4 + 0.6 * Math.max(0, out.dot(new Vec3(0.16, 0.81, -0.57))) + 0.6 * Math.max(0, out.dot(new Vec3(-0.16, 0.81, 0.57))));
        int k = 0xFF000000 | SprenWisps.scale(color & 0xFFFFFF, l);
        hard.add(quad(new Vec3[] {a, b, c, d}, k, k, k, k));
    }

    @Override
    public void halo(Vec3 at, double size, int rgb, double bright) {
        halos.add(new Halo(at, size, rgb, bright));
    }

    /** Paints it into a square of a picture, looking at {@code at}; {@code span} is how much of the world fits. */
    void paint(BufferedImage to, int px, int py, int size, Vec3 at, double span) {
        Vec3 look = at.subtract(eye).normalize();
        Vec3 right = look.cross(SoftShapes.UP).normalize();
        Vec3 up = right.cross(look);
        double far = at.distanceTo(eye);
        double[] depth = new double[size * size];
        java.util.Arrays.fill(depth, 1e9);
        View v = new View(to, px, py, size, eye, look, right, up, size / span * far, depth);
        hard.forEach(q -> v.quad(q, true));
        for (Halo h : halos) {
            double z = h.at.subtract(eye).dot(look);
            double[] c = v.place(h.at);
            double r = h.size * v.scale / z;
            for (int y = (int) Math.max(0, c[1] - r); y < Math.min(size, c[1] + r); y++) {
                for (int x = (int) Math.max(0, c[0] - r); x < Math.min(size, c[0] + r); x++) {
                    double d = Math.hypot(x - c[0], y - c[1]) / r;
                    if (d < 1 && depth[y * size + x] > z) {
                        v.add(x, y, h.rgb, h.bright * (1 - d) * (1 - d));
                    }
                }
            }
        }
        soft.sort(Comparator.comparingDouble(q -> -q.far));
        soft.forEach(q -> v.quad(q, false));
    }

    private record View(BufferedImage to, int px, int py, int size, Vec3 eye, Vec3 look, Vec3 right, Vec3 up, double scale, double[] depth) {
        double[] place(Vec3 p) {
            Vec3 d = p.subtract(eye);
            double z = d.dot(look);
            return new double[] {size / 2.0 + d.dot(right) * scale / z, size / 2.0 - d.dot(up) * scale / z, z};
        }

        void quad(Quad q, boolean hard) {
            tri(q, 0, 1, 2, hard);
            tri(q, 2, 3, 0, hard);
        }

        void tri(Quad q, int i, int j, int k, boolean hard) {
            double[] a = place(q.p[i]);
            double[] b = place(q.p[j]);
            double[] c = place(q.p[k]);
            double area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
            if (Math.abs(area) < 1e-9) {
                return;
            }
            int top = (int) Math.max(0, Math.floor(Math.min(a[1], Math.min(b[1], c[1]))));
            int low = (int) Math.min(size - 1, Math.ceil(Math.max(a[1], Math.max(b[1], c[1]))));
            int left = (int) Math.max(0, Math.floor(Math.min(a[0], Math.min(b[0], c[0]))));
            int end = (int) Math.min(size - 1, Math.ceil(Math.max(a[0], Math.max(b[0], c[0]))));
            for (int y = top; y <= low; y++) {
                for (int x = left; x <= end; x++) {
                    double u = x + 0.5 - 1e-4;
                    double w = y + 0.5 - 1e-4;
                    double fb = ((u - a[0]) * (c[1] - a[1]) - (w - a[1]) * (c[0] - a[0])) / area;
                    double fc = ((b[0] - a[0]) * (w - a[1]) - (b[1] - a[1]) * (u - a[0])) / area;
                    double fa = 1 - fb - fc;
                    if (fa < 0 || fb < 0 || fc < 0) {
                        continue;
                    }
                    double z = fa * a[2] + fb * b[2] + fc * c[2];
                    if (z >= depth[y * size + x]) {
                        continue;
                    }
                    int[] v = new int[4];
                    for (int s = 0; s < 4; s++) {
                        v[s] = (int) (fa * (q.c[i] >>> s * 8 & 255) + fb * (q.c[j] >>> s * 8 & 255) + fc * (q.c[k] >>> s * 8 & 255));
                    }
                    if (hard) {
                        depth[y * size + x] = z;
                    }
                    int old = to.getRGB(px + x, py + y);
                    to.setRGB(px + x, py + y, SoftShapes.mix(old, v[2] << 16 | v[1] << 8 | v[0], v[3] / 255.0));
                }
            }
        }

        void add(int x, int y, int rgb, double by) {
            int old = to.getRGB(px + x, py + y);
            int out = 0;
            for (int s = 0; s <= 16; s += 8) {
                out |= (int) Math.min(255, (old >> s & 255) + (rgb >> s & 255) * by) << s;
            }
            to.setRGB(px + x, py + y, out);
        }
    }
}
