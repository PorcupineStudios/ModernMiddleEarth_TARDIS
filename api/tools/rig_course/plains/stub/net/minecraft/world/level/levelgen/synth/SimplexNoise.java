package net.minecraft.world.level.levelgen.synth;
import net.minecraft.util.RandomSource;
/** Offline stand-in for Minecraft's SimplexNoise: Gustavson's simplex noise, permutation shuffled from the seed. */
public class SimplexNoise {
    static final int[][] G = {{1,1,0},{-1,1,0},{1,-1,0},{-1,-1,0},{1,0,1},{-1,0,1},{1,0,-1},{-1,0,-1},{0,1,1},{0,-1,1},{0,1,-1},{0,-1,-1},{1,1,0},{0,-1,1},{-1,1,0},{0,-1,-1}};
    static final double S3 = Math.sqrt(3), F2 = 0.5 * (S3 - 1), G2 = (3 - S3) / 6;
    final int[] p = new int[512];
    public final double xo, yo, zo;
    public SimplexNoise(RandomSource r) {
        xo = r.nextDouble() * 256; yo = r.nextDouble() * 256; zo = r.nextDouble() * 256;
        for (int i = 0; i < 256; i++) p[i] = i;
        for (int k = 0; k < 256; k++) { int l = r.nextInt(256 - k); int t = p[k]; p[k] = p[l + k]; p[l + k] = t; }
    }
    int p(int i) { return p[i & 255]; }
    static double dot(int[] g, double x, double y, double z) { return g[0] * x + g[1] * y + g[2] * z; }
    double corner(int gi, double x, double y, double z, double off) {
        double t = off - x * x - y * y - z * z;
        if (t < 0) return 0;
        t *= t; return t * t * dot(G[gi], x, y, z);
    }
    public double getValue(double x, double y) {
        double s = (x + y) * F2; int i = (int) Math.floor(x + s), j = (int) Math.floor(y + s);
        double t = (i + j) * G2, x0 = x - (i - t), y0 = y - (j - t);
        int i1, j1; if (x0 > y0) { i1 = 1; j1 = 0; } else { i1 = 0; j1 = 1; }
        double x1 = x0 - i1 + G2, y1 = y0 - j1 + G2, x2 = x0 - 1 + 2 * G2, y2 = y0 - 1 + 2 * G2;
        int ii = i & 255, jj = j & 255;
        int g0 = p(ii + p(jj)) % 12, g1 = p(ii + i1 + p(jj + j1)) % 12, g2 = p(ii + 1 + p(jj + 1)) % 12;
        return 70 * (corner(g0, x0, y0, 0, 0.5) + corner(g1, x1, y1, 0, 0.5) + corner(g2, x2, y2, 0, 0.5));
    }
    public double getValue(double x, double y, double z) {
        double s = (x + y + z) / 3.0; int i = (int) Math.floor(x + s), j = (int) Math.floor(y + s), k = (int) Math.floor(z + s);
        double t = (i + j + k) / 6.0, x0 = x - (i - t), y0 = y - (j - t), z0 = z - (k - t);
        int i1, j1, k1, i2, j2, k2;
        if (x0 >= y0) { if (y0 >= z0) { i1=1;j1=0;k1=0;i2=1;j2=1;k2=0; } else if (x0 >= z0) { i1=1;j1=0;k1=0;i2=1;j2=0;k2=1; } else { i1=0;j1=0;k1=1;i2=1;j2=0;k2=1; } }
        else { if (y0 < z0) { i1=0;j1=0;k1=1;i2=0;j2=1;k2=1; } else if (x0 < z0) { i1=0;j1=1;k1=0;i2=0;j2=1;k2=1; } else { i1=0;j1=1;k1=0;i2=1;j2=1;k2=0; } }
        double x1 = x0 - i1 + 1/6.0, y1 = y0 - j1 + 1/6.0, z1 = z0 - k1 + 1/6.0;
        double x2 = x0 - i2 + 1/3.0, y2 = y0 - j2 + 1/3.0, z2 = z0 - k2 + 1/3.0;
        double x3 = x0 - 0.5, y3 = y0 - 0.5, z3 = z0 - 0.5;
        int ii = i & 255, jj = j & 255, kk = k & 255;
        int g0 = p(ii + p(jj + p(kk))) % 12, g1 = p(ii + i1 + p(jj + j1 + p(kk + k1))) % 12;
        int g2 = p(ii + i2 + p(jj + j2 + p(kk + k2))) % 12, g3 = p(ii + 1 + p(jj + 1 + p(kk + 1))) % 12;
        return 32 * (corner(g0, x0, y0, z0, 0.6) + corner(g1, x1, y1, z1, 0.6) + corner(g2, x2, y2, z2, 0.6) + corner(g3, x3, y3, z3, 0.6));
    }
}
