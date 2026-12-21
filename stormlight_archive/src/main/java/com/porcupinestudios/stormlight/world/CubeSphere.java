package com.porcupinestudios.stormlight.world;

/**
 * A sphere on the six faces of a cube (a quad-sphere), equi-angular: a face coordinate is an angle {@code a, b} in
 * [-pi/4, pi/4] from the face's centre, and the point is {@code normalize(n + tan(a) e + tan(b) s)}, where {@code n} is
 * the face's normal, {@code e} its east axis (block +x) and {@code s} its south axis (block +z). Equal steps of angle
 * are near-equal distances on the sphere (at most about 1.4x apart), unlike a map in latitude and longitude, which
 * stretches without limit at the poles.
 *
 * <p>The cube stands on the planet's axis. Faces 0 to 3 go round the equator, face k's centre at longitude
 * {@code phi + k * 90 degrees}, each one's east edge meeting the next one's west edge. Face 4 is the north pole's and 5
 * the south pole's, both turned so their south (north) edge meets face 0's north (south) edge. Angles past +-pi/4 run
 * on into the neighbours (the face's plane extended), which is how terrain carries on past a face's edge.
 *
 * <p>Points are unit vectors {x, y, z}: y to the north pole, longitude 0 on +x, longitude 90 degrees on +z.
 */
public final class CubeSphere {
    public static final int FACES = 6;
    public static final int NORTH = 4;
    public static final int SOUTH = 5;
    /** Just under a right angle: how far a face's coordinates may be pushed past its edges. */
    public static final double MAX_ANGLE = Math.PI / 2 - 1e-3;

    private final double phi;
    private final double[][] n = new double[FACES][];
    private final double[][] e = new double[FACES][];
    private final double[][] s = new double[FACES][];

    /** @param phi longitude of face 0's centre, radians */
    public CubeSphere(double phi) {
        this.phi = phi;
        for (int k = 0; k < 4; k++) {
            double lam = phi + k * Math.PI / 2;
            n[k] = new double[] {Math.cos(lam), 0, Math.sin(lam)};
            e[k] = new double[] {-Math.sin(lam), 0, Math.cos(lam)};
            s[k] = new double[] {0, -1, 0};
        }
        n[NORTH] = new double[] {0, 1, 0};
        e[NORTH] = e[0];
        s[NORTH] = n[0];
        n[SOUTH] = new double[] {0, -1, 0};
        e[SOUTH] = e[0];
        s[SOUTH] = new double[] {-n[0][0], -n[0][1], -n[0][2]};
    }

    public double phi() {
        return phi;
    }

    /** The point at angles {@code a, b} on face {@code f} (past the edges too, up to {@link #MAX_ANGLE}). */
    public double[] point(int f, double a, double b) {
        double ta = Math.tan(clampAngle(a));
        double tb = Math.tan(clampAngle(b));
        double x = n[f][0] + ta * e[f][0] + tb * s[f][0];
        double y = n[f][1] + ta * e[f][1] + tb * s[f][1];
        double z = n[f][2] + ta * e[f][2] + tb * s[f][2];
        double len = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / len, y / len, z / len};
    }

    /** The face a point lies on: the one whose normal is nearest. */
    public int face(double[] p) {
        int best = 0;
        double bestDot = -2;
        for (int f = 0; f < FACES; f++) {
            double d = dot(p, n[f]);
            if (d > bestDot) {
                bestDot = d;
                best = f;
            }
        }
        return best;
    }

    /**
     * A point's angles {a, b} on face {@code f}, which need not be its own face (then they lie past the edges), or null
     * when the point is on the far half of the sphere from the face.
     */
    public double[] angles(int f, double[] p) {
        double d = dot(p, n[f]);
        if (d <= 1e-6) {
            return null;
        }
        return new double[] {Math.atan2(dot(p, e[f]), d), Math.atan2(dot(p, s[f]), d)};
    }

    public static double[] fromLonLat(double lon, double lat) {
        double c = Math.cos(lat);
        return new double[] {c * Math.cos(lon), Math.sin(lat), c * Math.sin(lon)};
    }

    /** {lon in (-pi, pi], lat in [-pi/2, pi/2]}. */
    public static double[] lonLat(double[] p) {
        return new double[] {Math.atan2(p[2], p[0]), Math.asin(Math.max(-1, Math.min(1, p[1])))};
    }

    private static double clampAngle(double a) {
        return Math.max(-MAX_ANGLE, Math.min(MAX_ANGLE, a));
    }

    private static double dot(double[] a, double[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }
}
