package com.porcupinestudios.lotrport.client.vfx;

import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * The cloud shader's 3D noise (lotr/docs/weather.md "No dithering"): 64^3 texels, tiling every way, made once off the
 * render thread. r puffs (Perlin-Worley: cumulus heaps), g smooth fbm, b billows (Worley octaves), a fine fbm. 2D noise
 * slid along with height made every billow a column, and columns seen in perspective drew radial streaks overhead.
 * Bound by hand to a texture unit vanilla's shaders don't use (vanilla binds only 2D textures).
 */
final class CloudNoise3d {
    static final int SIZE = 64;
    /** The texture unit it sits on. */
    static final int UNIT = 12;
    private static int id = -1;

    private CloudNoise3d() {}

    /** RGBA bytes, x fastest, then y, then z (z is height in the shader). */
    static byte[] make() {
        int n = SIZE * SIZE * SIZE;
        float[][] ch = new float[4][n];
        for (int z = 0; z < SIZE; z++) {
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    double u = (x + 0.5) / SIZE;
                    double v = (y + 0.5) / SIZE;
                    double w = (z + 0.5) / SIZE;
                    int i = (z * SIZE + y) * SIZE + x;
                    double fbm = fbm(u, v, w, 4, 4);
                    double worley4 = 1 - worley(u, v, w, 4, 11);
                    ch[0][i] = (float) (worley4 * 0.6 + fbm * 0.55);
                    ch[1][i] = (float) fbm;
                    ch[2][i] = (float) ((1 - worley(u, v, w, 8, 23)) * 0.625 + (1 - worley(u, v, w, 16, 37)) * 0.375);
                    ch[3][i] = (float) fbm(u, v, w, 16, 3);
                }
            }
        }
        byte[] out = new byte[n * 4];
        for (int c = 0; c < 4; c++) {
            // stretch each channel to fill 0..1 (1st to 99th percentile), as the 2D noise's channels do
            float[] sorted = ch[c].clone();
            java.util.Arrays.sort(sorted);
            float lo = sorted[n / 100];
            float hi = sorted[n - 1 - n / 100];
            for (int i = 0; i < n; i++) {
                out[i * 4 + c] = (byte) Math.clamp(Math.round((ch[c][i] - lo) / (hi - lo) * 255), 0, 255);
            }
        }
        return out;
    }

    /** Uploads the texture (render thread) with mipmaps. */
    static void upload(byte[] rgba) {
        id = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, id);
        ByteBuffer buf = MemoryUtil.memAlloc(rgba.length);
        buf.put(rgba).flip();
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, SIZE, SIZE, SIZE, 0, GL11.GL_RGBA,
                GL11.GL_UNSIGNED_BYTE, buf);
        MemoryUtil.memFree(buf);
        GL30.glGenerateMipmap(GL12.GL_TEXTURE_3D);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int wrap : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) {
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, wrap, GL11.GL_REPEAT);
        }
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
    }

    static boolean ready() {
        return id >= 0;
    }

    /** Binds it on {@link #UNIT} and points the program's {@code Noise3} at it; the active unit goes back to 0. */
    static void bind(int program) {
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, id);
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prev = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL20.glUseProgram(program);
        GL20.glUniform1i(GL20.glGetUniformLocation(program, "Noise3"), UNIT);
        GL20.glUseProgram(prev);
    }

    /** Unbinds it again so nothing else finds a 3D texture on that unit. */
    static void unbind() {
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        com.mojang.blaze3d.platform.GlStateManager._activeTexture(GL13.GL_TEXTURE0);
    }

    // --- tiling noise ---

    private static int hash(int x, int y, int z, int seed) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        return h ^ (h >>> 16);
    }

    /** Perlin gradient noise tiling with period p, about 0..1. */
    static double perlin(double x, double y, double z, int p, int seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int z0 = (int) Math.floor(z);
        double fx = x - x0;
        double fy = y - y0;
        double fz = z - z0;
        double sum = 0;
        double[] wx = {1 - fade(fx), fade(fx)};
        double[] wy = {1 - fade(fy), fade(fy)};
        double[] wz = {1 - fade(fz), fade(fz)};
        for (int dz = 0; dz < 2; dz++) {
            for (int dy = 0; dy < 2; dy++) {
                for (int dx = 0; dx < 2; dx++) {
                    int h = hash(Math.floorMod(x0 + dx, p), Math.floorMod(y0 + dy, p), Math.floorMod(z0 + dz, p), seed);
                    double gx = ((h & 0xFF) / 127.5) - 1;
                    double gy = (((h >>> 8) & 0xFF) / 127.5) - 1;
                    double gz = (((h >>> 16) & 0xFF) / 127.5) - 1;
                    double dot = gx * (fx - dx) + gy * (fy - dy) + gz * (fz - dz);
                    sum += wx[dx] * wy[dy] * wz[dz] * dot;
                }
            }
        }
        return 0.5 + sum * 0.9;
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6 - 15) + 10);
    }

    /** fbm of Perlin octaves from period p (u, v, w in 0..1 over the tile). */
    static double fbm(double u, double v, double w, int p, int octaves) {
        double sum = 0;
        double amp = 0.5;
        double norm = 0;
        for (int o = 0; o < octaves; o++) {
            int per = p << o;
            sum += amp * perlin(u * per, v * per, w * per, per, 7 + o);
            norm += amp;
            amp *= 0.5;
        }
        return sum / norm;
    }

    /** Distance to the nearest of one jittered point per cell (cells: period p), 0..~1. */
    static double worley(double u, double v, double w, int p, int seed) {
        double x = u * p;
        double y = v * p;
        double z = w * p;
        int cx = (int) Math.floor(x);
        int cy = (int) Math.floor(y);
        int cz = (int) Math.floor(z);
        double best = 9;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int gx = cx + dx;
                    int gy = cy + dy;
                    int gz = cz + dz;
                    int h = hash(Math.floorMod(gx, p), Math.floorMod(gy, p), Math.floorMod(gz, p), seed);
                    double px = gx + (h & 0xFF) / 255.0;
                    double py = gy + ((h >>> 8) & 0xFF) / 255.0;
                    double pz = gz + ((h >>> 16) & 0xFF) / 255.0;
                    double d = (px - x) * (px - x) + (py - y) * (py - y) + (pz - z) * (pz - z);
                    best = Math.min(best, d);
                }
            }
        }
        return Math.min(1, Math.sqrt(best));
    }
}
