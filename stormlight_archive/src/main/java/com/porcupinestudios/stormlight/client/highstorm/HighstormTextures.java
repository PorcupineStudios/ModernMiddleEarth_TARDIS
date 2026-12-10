package com.porcupinestudios.stormlight.client.highstorm;

import com.mojang.blaze3d.platform.NativeImage;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * The highstorm's textures, painted once from a fixed seed when first needed. Hard edges on purpose: every puff is a
 * ball of cloud with a one-pixel edge, so the wall reads as solid, sculpted cloud at any distance (soft gradients looked
 * blurry, and shader packs dither soft alpha into stripes). Each repeats along u, so the wall tiles without a seam.
 *
 * <ul>
 * <li>{@code mass}: towering storm cloud. A ragged skyline of heads; balls of cloud boiling out of each other, drawn
 * as one lit surface with creases where they meet, the lower ones nearer; near black below.
 * <li>{@code foot}: the wall's foot, a curtain of water, spray and debris: dark, streaked with leaning rain, a torn
 * edge of spray on top.
 * <li>{@code white}: a white pixel for lightning.
 * </ul>
 */
public final class HighstormTextures {
    public static ResourceLocation mass;
    public static ResourceLocation foot;
    public static ResourceLocation white;
    /** The same shapes in plain white, to lay the haze of distance over them. */
    public static ResourceLocation massMask;
    public static ResourceLocation footMask;

    private HighstormTextures() {}

    public static void ensure() {
        if (mass != null) {
            return;
        }
        Canvas m = mass(1024, 512, 7L);
        Canvas f = foot(512, 256, 11L);
        mass = upload("highstorm_mass", image(m.w, m.h, m.argb(false)));
        massMask = upload("highstorm_mass_mask", image(m.w, m.h, m.argb(true)));
        foot = upload("highstorm_foot", image(f.w, f.h, f.argb(false)));
        footMask = upload("highstorm_foot_mask", image(f.w, f.h, f.argb(true)));
        NativeImage w = new NativeImage(4, 4, false);
        w.fillRect(0, 0, 4, 4, 0xFFFFFFFF);
        white = upload("highstorm_white", w);
    }

    private static NativeImage image(int w, int h, int[] argb) {
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = argb[y * w + x];
                // NativeImage is ABGR; the picture is grey, so only alpha and luminance matter
                img.setPixelRGBA(x, y, p);
            }
        }
        return img;
    }

    private static ResourceLocation upload(String name, NativeImage img) {
        DynamicTexture t = new DynamicTexture(img);
        t.setFilter(true, false); // linear: crisp edges without the stair-steps of nearest
        return Minecraft.getInstance().getTextureManager().register(StormlightArchive.MOD_ID + "_" + name, t);
    }

    // --- painting ---

    /** A canvas of luminance and alpha, painted back to front. */
    static final class Canvas {
        final int w;
        final int h;
        final float[] lum;
        final float[] alpha;

        Canvas(int w, int h) {
            this.w = w;
            this.h = h;
            lum = new float[w * h];
            alpha = new float[w * h];
        }

        void over(int x, int y, double l, double a) {
            x = Math.floorMod(x, w);
            if (y < 0 || y >= h || a <= 0) {
                return;
            }
            int i = y * w + x;
            lum[i] = (float) (lum[i] + (l - lum[i]) * a);
            alpha[i] = (float) Math.max(alpha[i], a);
        }

        /** ARGB pixels, row by row from the top; {@code mask}: white, only the alpha kept. */
        int[] argb(boolean mask) {
            int[] out = new int[w * h];
            for (int i = 0; i < out.length; i++) {
                int l = mask ? 255 : (int) Math.clamp(lum[i] * 255, 0, 255);
                int a = (int) Math.clamp(alpha[i] * 255, 0, 255);
                out[i] = a << 24 | l << 16 | l << 8 | l;
            }
            return out;
        }
    }

    private static final double LX = -0.3;
    private static final double LY = 0.85;
    private static final double LZ = 0.45;
    /** Lobes are wider than tall: a storm's billows spread into shelves. */
    private static final double STRETCH = 1.4;

    /**
     * Balls of cloud in depth, drawn as one surface: each pixel shows the nearest ball's face, so lobes run into each
     * other with a crease where they meet instead of stacking like stones. {x, y (pixels, y down), z (toward the
     * viewer), r, light}.
     */
    private static void surface(Canvas c, List<double[]> balls, double[] skyline, long seed) {
        int n = c.w * c.h;
        float[] z = new float[n];
        float[] nx = new float[n];
        float[] ny = new float[n];
        float[] nz = new float[n];
        float[] light = new float[n];
        float[] cover = new float[n];
        java.util.Arrays.fill(z, Float.NEGATIVE_INFINITY);
        for (double[] b : balls) {
            double r = b[3];
            int ry = (int) Math.ceil(r) + 1;
            int rx = (int) Math.ceil(r * STRETCH) + 1;
            for (int y = (int) b[1] - ry; y <= b[1] + ry; y++) {
                if (y < 0 || y >= c.h) {
                    continue;
                }
                for (int xx = (int) b[0] - rx; xx <= b[0] + rx; xx++) {
                    double dx = (xx + 0.5 - b[0]) / (r * STRETCH);
                    double dy = (b[1] - (y + 0.5)) / r;
                    double d2 = dx * dx + dy * dy;
                    double d = Math.sqrt(d2);
                    if (d >= 1 + 1 / r) {
                        continue;
                    }
                    double h = Math.sqrt(Math.max(0, 1 - Math.min(1, d2)));
                    double zz = b[2] + r * h;
                    int i = y * c.w + Math.floorMod(xx, c.w);
                    cover[i] = (float) Math.max(cover[i], Math.clamp((1 - d) * r + 0.5, 0, 1));
                    if (zz > z[i]) {
                        z[i] = (float) zz;
                        nx[i] = (float) dx;
                        ny[i] = (float) dy;
                        nz[i] = (float) (h * 1.1);
                        light[i] = (float) b[4];
                    }
                }
            }
        }
        double ln = Math.sqrt(LX * LX + LY * LY + LZ * LZ);
        for (int y = 0; y < c.h; y++) {
            double v = 1 - (y + 0.5) / c.h;
            for (int x = 0; x < c.w; x++) {
                int i = y * c.w + x;
                if (cover[i] <= 0) {
                    continue;
                }
                double nl = Math.sqrt(nx[i] * nx[i] + ny[i] * ny[i] + nz[i] * nz[i]) + 1e-9;
                double lam = Math.max(0, (nx[i] * LX + ny[i] * LY + nz[i] * LZ) / (ln * nl));
                double top = skyline[x];
                double height = 0.22 + 0.78 * Math.pow(Math.clamp(v / top, 0, 1), 1.7); // lower is in shadow
                double grain = 0.86 + 0.2 * noise(x / 16.0 + seed, y / 16.0, c.w / 16.0)
                        + 0.08 * noise(x / 4.0, y / 4.0 + seed, c.w / 4.0);
                double l = (0.07 + 0.8 * Math.pow(lam, 1.3)) * height * grain * light[i];
                // creases: where the face in front steps far forward of its neighbour above, a dark line
                if (y > 0 && z[i - c.w] != Float.NEGATIVE_INFINITY && z[i] - z[i - c.w] > 6) {
                    l *= 0.62;
                }
                c.over(x, y, l, cover[i]);
            }
        }
    }

    /** A ball and the smaller balls boiling out of its top, and theirs. */
    private static void billow(List<double[]> out, Random rnd, int w, double x, double y, double z, double r,
            double light, int depth) {
        out.add(new double[] { x, y, z, r, light });
        if (depth == 0 || r < 4) {
            return;
        }
        int n = 2 + rnd.nextInt(4);
        for (int i = 0; i < n; i++) {
            double ang = Math.PI / 2 + (rnd.nextDouble() * 2 - 1) * 1.3; // mostly up and out
            double cr = r * (0.35 + 0.25 * rnd.nextDouble());
            double dist = r * (0.75 + 0.2 * rnd.nextDouble()) - cr * 0.35;
            billow(out, rnd, w, x + Math.cos(ang) * dist * STRETCH, y - Math.sin(ang) * dist,
                    z + cr * 0.2 * rnd.nextGaussian(), cr, light * (0.95 + 0.1 * Math.sin(ang)), depth - 1);
        }
    }

    static Canvas mass(int w, int h, long seed) {
        Canvas c = new Canvas(w, h);
        Random rnd = new Random(seed);
        // the skyline of heads: tall towers and saddles between them, repeating every tile
        double[] sky = new double[w];
        for (int x = 0; x < w; x++) {
            double u = (double) x / w;
            sky[x] = 0.64 + 0.24 * pnoise(u * 2, 2, seed) + 0.09 * pnoise(u * 5, 5, seed + 1)
                    + 0.03 * pnoise(u * 13, 13, seed + 2);
        }
        // the body below: near black at the foot
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double v = 1 - (y + 0.5) / h;
                if (v < sky[x] - 0.2) {
                    double l = 0.04 + 0.09 * Math.pow(v / (sky[x] - 0.2), 1.4)
                            * (0.8 + 0.4 * noise(x / 8.0, y / 8.0, w / 8.0));
                    c.over(x, y, l, 1);
                }
            }
        }
        List<double[]> balls = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            double u = rnd.nextDouble();
            double top = sky[(int) (u * w)];
            double t = Math.pow(rnd.nextDouble(), 0.4); // most near the skyline
            double r = h * (0.05 + 0.08 * rnd.nextDouble()) * (0.6 + 0.6 * t);
            double v = Math.min(0.05 + (top - 0.05) * t, top - r / h * 0.85);
            // lower masses stand nearer the viewer, in front of the heads above them
            double z = (1 - v) * h * 0.7 + rnd.nextGaussian() * h * 0.05;
            billow(balls, rnd, w, u * w, (1 - v) * h, z, r, 1, r > h * 0.08 ? 2 : 1);
        }
        surface(c, balls, sky, seed);
        return c;
    }
    static Canvas foot(int w, int h, long seed) {
        Canvas c = new Canvas(w, h);
        Random rnd = new Random(seed);
        double[] edge = new double[w];
        for (int x = 0; x < w; x++) {
            double u = (double) x / w;
            edge[x] = 0.72 + 0.12 * pnoise(u * 5, 5, seed) + 0.07 * pnoise(u * 14, 14, seed + 3);
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double v = 1 - (y + 0.5) / h;
                if (v >= edge[x]) {
                    continue;
                }
                // rain leaning with the wind, in sheets; darker water and stone low down
                double u = (double) x / w + v * 0.18;
                double streak = pnoise(u * 90, 90, seed + 5) * 0.6 + pnoise(u * 37, 37, seed + 6) * 0.4;
                double sheet = 0.5 + 0.5 * pnoise(u * 6 + v * 2, 6, seed + 7);
                double l = 0.05 + 0.13 * Math.pow(v / edge[x], 1.3) + 0.22 * Math.pow(Math.max(0, streak), 2.2) * sheet;
                double edgeA = Math.clamp((edge[x] - v) * h + 0.5, 0, 1);
                c.over(x, y, l, edgeA * (0.9 + 0.08 * sheet));
            }
        }
        // a torn crest of spray and cloud boiling off the top
        List<double[]> balls = new ArrayList<>();
        double[] crest = new double[w];
        for (int x = 0; x < w; x++) {
            crest[x] = edge[x] + 0.12;
        }
        for (int i = 0; i < 70; i++) {
            double u = rnd.nextDouble();
            double top = edge[(int) (u * w)];
            double r = h * (0.04 + 0.06 * rnd.nextDouble());
            double v = top - r / h * (0.1 + 0.6 * rnd.nextDouble());
            billow(balls, rnd, w, u * w, (1 - v) * h, rnd.nextGaussian() * h * 0.05, r, 0.7, 1);
        }
        surface(c, balls, crest, seed);
        return c;
    }

    // --- noise that repeats ---

    /** 1D value noise, -1..1, repeating every {@code period} units of x. */
    private static double pnoise(double x, int period, long seed) {
        int i = (int) Math.floor(x);
        double t = x - i;
        t = t * t * (3 - 2 * t);
        double a = hash(Math.floorMod(i, period), 0, seed);
        double b = hash(Math.floorMod(i + 1, period), 0, seed);
        return (a + (b - a) * t) * 2 - 1;
    }

    /** 2D value noise, 0..1, repeating every {@code period} units of x. */
    private static double noise(double x, double y, double period) {
        int p = Math.max(1, (int) Math.round(period));
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double tx = x - xi;
        double ty = y - yi;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        double a = hash(Math.floorMod(xi, p), yi, 0);
        double b = hash(Math.floorMod(xi + 1, p), yi, 0);
        double c = hash(Math.floorMod(xi, p), yi + 1, 0);
        double d = hash(Math.floorMod(xi + 1, p), yi + 1, 0);
        double top = a + (b - a) * tx;
        double bottom = c + (d - c) * tx;
        return top + (bottom - top) * ty;
    }

    private static double hash(int x, int y, long seed) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ seed * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
