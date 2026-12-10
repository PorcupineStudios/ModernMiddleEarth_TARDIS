package com.porcupinestudios.ringbearer.api.weather;

import java.util.stream.IntStream;

/**
 * The large-scale wind over the terrain, made to conserve mass the way air does round mountains (docs/plans/weather.md,
 * step 2). Each cell gets a permeability {@code K = clamp(Fr, min, 1)} from the Froude number {@code Fr = U / (N h)} of
 * the wind against its relief {@code h} (raised to {@code block_exponent}: only the air above the dividing streamline
 * crosses): air too slow to climb a range (low Fr) goes round it, a strong wind spills over. The flow {@code F = K (U0 - grad p)} with {@code div F = 0} is solved for the pressure-like {@code p} by
 * red-black SOR, coarse to fine (grids 16 and 4 times coarser first, each starting the next, since a range hundreds of
 * cells long needs a pressure field as wide), so the wind blocked by a range turns along it and speeds up through
 * the gaps (the Gap of Rohan, the Anduin vale), as in a real blocked flow. The blocking reaches about a Rossby radius
 * ({@code rossby_km}) from the ranges, as the earth's turning limits it; further off the free wind blows. One solve for the surface and one for the
 * mid-level steering wind (which only the highest ranges turn), each solved once for eight directions when the
 * model is built and blended every step (the terrain doesn't change, so neither does its answer).
 */
public final class WindField {
    /** Directions solved once; any wind is blended from the two nearest. */
    static final int DIRECTIONS = 8;
    private static final double REFERENCE = 9;
    private final Terrain t;
    private final float[] u;
    private final float[] v;
    /** The flow for a 1 m/s base wind from each direction, per cell. */
    private final float[][] ru = new float[DIRECTIONS][];
    private final float[][] rv = new float[DIRECTIONS][];

    /**
     * Solves the terrain's response to a uniform wind from each of {@link #DIRECTIONS} directions (at a 9 m/s
     * reference, for the Froude numbers): {@code lift} metres taken off every relief (the mid level) and the base speed
     * times {@code speed}. Done once per terrain (Terrain.winds); each step only blends ({@link #apply}).
     */
    WindField(Terrain t, double lift, double speed, WeatherSettings s) {
        this.t = t;
        int n = t.nx * t.nz;
        u = new float[n];
        v = new float[n];
        float[] u0 = new float[n];
        float[] v0 = new float[n];
        for (int d = 0; d < DIRECTIONS; d++) {
            double a = 2 * Math.PI * d / DIRECTIONS;
            java.util.Arrays.fill(u0, (float) (REFERENCE * Math.cos(a)));
            java.util.Arrays.fill(v0, (float) (REFERENCE * Math.sin(a)));
            solve(u0, v0, lift, speed, s);
            ru[d] = new float[n];
            rv[d] = new float[n];
            for (int c = 0; c < n; c++) {
                ru[d][c] = (float) (u[c] / REFERENCE);
                rv[d][c] = (float) (v[c] / REFERENCE);
            }
        }
    }

    /**
     * The wind over the terrain for a base wind {@code bu, bv} (m/s per cell), into {@code outU, outV}: each cell's base
     * speed times the response to its direction, blended between the two nearest solved directions.
     */
    void apply(float[] bu, float[] bv, float[] outU, float[] outV) {
        IntStream.range(0, bu.length).parallel().forEach(c -> {
            double sp = Math.hypot(bu[c], bv[c]);
            if (sp < 1e-6) {
                outU[c] = 0;
                outV[c] = 0;
                return;
            }
            double a = Math.atan2(bv[c], bu[c]) / (2 * Math.PI) * DIRECTIONS;
            a = (a % DIRECTIONS + DIRECTIONS) % DIRECTIONS;
            int d0 = (int) a % DIRECTIONS;
            int d1 = (d0 + 1) % DIRECTIONS;
            double f = a - Math.floor(a);
            outU[c] = (float) (sp * (ru[d0][c] * (1 - f) + ru[d1][c] * f));
            outV[c] = (float) (sp * (rv[d0][c] * (1 - f) + rv[d1][c] * f));
        });
    }

    /** One grid level: size, permeability, base wind (already times speed), pressure. */
    private record Level(int nx, int nz, float[] k, float[] u0, float[] v0, float[] phi) {}

    /**
     * Solves for the given base wind (m/s per cell): {@code lift} metres taken off every relief (the mid level) and
     * the base speed multiplied by {@code speed}.
     */
    private void solve(float[] u0, float[] v0, double lift, double speed, WeatherSettings s) {
        int nx = t.nx;
        int nz = t.nz;
        int n = nx * nz;
        float[] k = new float[n];
        float[] su = new float[n];
        float[] sv = new float[n];
        for (int c = 0; c < n; c++) {
            su[c] = (float) (u0[c] * speed);
            sv[c] = (float) (v0[c] * speed);
            double U = Math.hypot(su[c], sv[c]);
            double h = Math.max(0, t.relief[c] - lift);
            double fr = h < 1 ? 1 : U / (s.brunt * h);
            // the share of the low air above the dividing streamline falls faster than Fr: Fr^block_exponent
            k[c] = (float) Math.clamp(Math.pow(Math.min(1, fr), s.blockExponent), s.minPermeability, 1);
        }
        Level fine = new Level(nx, nz, k, su, sv, new float[n]);
        Level mid = coarsen(fine, 4);
        Level coarse = coarsen(fine, 16);
        relax(coarse, 600);
        prolong(coarse, mid, 4);
        relax(mid, 300);
        prolong(mid, fine, 4);
        relax(fine, s.solveIterations);
        float[] phi = fine.phi;
        // the flow through each face, then each cell's wind as the mean of its two faces on each axis
        for (int j = 0; j < nz; j++) {
            for (int i = 0; i < nx; i++) {
                int c = j * nx + i;
                double east = i + 1 < nx ? kf(k, c, c + 1) * ((su[c] + su[c + 1]) / 2 - (phi[c + 1] - phi[c]))
                        : k[c] * (su[c] + phi[c]);
                double west = i > 0 ? kf(k, c - 1, c) * ((su[c - 1] + su[c]) / 2 - (phi[c] - phi[c - 1]))
                        : k[c] * (su[c] - phi[c]);
                double south = j + 1 < nz ? kf(k, c, c + nx) * ((sv[c] + sv[c + nx]) / 2 - (phi[c + nx] - phi[c]))
                        : k[c] * (sv[c] + phi[c]);
                double north = j > 0 ? kf(k, c - nx, c) * ((sv[c - nx] + sv[c]) / 2 - (phi[c] - phi[c - nx]))
                        : k[c] * (sv[c] - phi[c]);
                u[c] = (float) ((east + west) / 2);
                v[c] = (float) ((south + north) / 2);
            }
        }
        // rotation keeps a range's blocking within about the Rossby radius (N H / f): further off, the free wind
        float[] blocked = new float[n];
        for (int c = 0; c < n; c++) {
            blocked[c] = 1 - k[c];
        }
        int radius = Math.max(1, (int) Math.round(s.rossbyKm * 1000 / (t.cell * s.metresPerBlock) / 2));
        float[] near = t.blur(blocked, radius, 2);
        for (int c = 0; c < n; c++) {
            double w = Math.min(1, near[c] * 4);
            u[c] = (float) (su[c] + (u[c] - su[c]) * w);
            v[c] = (float) (sv[c] + (v[c] - sv[c]) * w);
        }
    }

    /** A grid {@code f} times coarser: mean permeability and wind. */
    private static Level coarsen(Level a, int f) {
        int nx = (a.nx + f - 1) / f;
        int nz = (a.nz + f - 1) / f;
        float[] k = new float[nx * nz];
        float[] u0 = new float[nx * nz];
        float[] v0 = new float[nx * nz];
        int[] count = new int[nx * nz];
        for (int j = 0; j < a.nz; j++) {
            for (int i = 0; i < a.nx; i++) {
                int c = (j / f) * nx + i / f;
                int s = j * a.nx + i;
                k[c] += a.k[s];
                u0[c] += a.u0[s];
                v0[c] += a.v0[s];
                count[c]++;
            }
        }
        for (int c = 0; c < k.length; c++) {
            k[c] /= count[c];
            u0[c] /= count[c];
            v0[c] /= count[c];
        }
        return new Level(nx, nz, k, u0, v0, new float[nx * nz]);
    }

    /** Starts the finer grid's pressure from the coarser one's (in cell units, so times {@code f}). */
    private static void prolong(Level coarse, Level fine, int f) {
        for (int j = 0; j < fine.nz; j++) {
            double cz = (j + 0.5) / f - 0.5;
            int b = (int) Math.floor(cz);
            double tz = cz - b;
            for (int i = 0; i < fine.nx; i++) {
                double cx = (i + 0.5) / f - 0.5;
                int a = (int) Math.floor(cx);
                double tx = cx - a;
                double p = at(coarse, a, b) + (at(coarse, a + 1, b) - at(coarse, a, b)) * tx;
                double q = at(coarse, a, b + 1) + (at(coarse, a + 1, b + 1) - at(coarse, a, b + 1)) * tx;
                fine.phi[j * fine.nx + i] = (float) (f * (p + (q - p) * tz));
            }
        }
    }

    private static float at(Level l, int i, int j) {
        return l.phi[Math.clamp(j, 0, l.nz - 1) * l.nx + Math.clamp(i, 0, l.nx - 1)];
    }

    /** Red-black SOR on {@code sum Kf (p_nb - p) = div(K U0)}, the edges open (p = 0 outside). */
    private static void relax(Level l, int iterations) {
        int nx = l.nx;
        int nz = l.nz;
        float[] k = l.k;
        float[] phi = l.phi;
        float[] d = new float[nx * nz];
        for (int j = 0; j < nz; j++) {
            for (int i = 0; i < nx; i++) {
                int c = j * nx + i;
                d[c] = (float) (face(k, l.u0, c, i + 1 < nx ? c + 1 : -1) - face(k, l.u0, c, i > 0 ? c - 1 : -1)
                        + face(k, l.v0, c, j + 1 < nz ? c + nx : -1) - face(k, l.v0, c, j > 0 ? c - nx : -1));
            }
        }
        double omega = 1.85;
        for (int it = 0; it < iterations; it++) {
            for (int colour = 0; colour < 2; colour++) {
                final int col = colour;
                IntStream.range(0, nz).parallel().forEach(j -> {
                    for (int i = (j + col) & 1; i < nx; i += 2) {
                        int c = j * nx + i;
                        double sum = 0;
                        double w = 0;
                        if (i + 1 < nx) {
                            double kf = kf(k, c, c + 1);
                            sum += kf * phi[c + 1];
                            w += kf;
                        } else {
                            w += k[c];
                        }
                        if (i > 0) {
                            double kf = kf(k, c, c - 1);
                            sum += kf * phi[c - 1];
                            w += kf;
                        } else {
                            w += k[c];
                        }
                        if (j + 1 < nz) {
                            double kf = kf(k, c, c + nx);
                            sum += kf * phi[c + nx];
                            w += kf;
                        } else {
                            w += k[c];
                        }
                        if (j > 0) {
                            double kf = kf(k, c, c - nx);
                            sum += kf * phi[c - nx];
                            w += kf;
                        } else {
                            w += k[c];
                        }
                        double target = (sum - d[c]) / w;
                        phi[c] += (float) (omega * (target - phi[c]));
                    }
                });
            }
        }
    }

    private static double kf(float[] k, int a, int b) {
        return 2 * k[a] * k[b] / (k[a] + k[b]);
    }

    /** K U0 through the face between cell a and its neighbour b (b = -1: the open edge, a's own value). */
    private static double face(float[] k, float[] u0, int a, int b) {
        if (b < 0) {
            return k[a] * u0[a];
        }
        return kf(k, a, b) * (u0[a] + u0[b]) / 2;
    }
}
