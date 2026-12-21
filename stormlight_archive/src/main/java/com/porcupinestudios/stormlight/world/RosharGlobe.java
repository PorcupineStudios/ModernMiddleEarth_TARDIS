package com.porcupinestudios.stormlight.world;

import org.jetbrains.annotations.Nullable;

/**
 * Where Roshar's globe lies in the world: a {@link CubeSphere} unfolded as a cross. Faces 3, 0, 1 and 2 run west to
 * east round the equator in one row, which repeats every circumference in x (the old seam move still wraps it); the
 * north pole's face lies directly north of face 0 and the south pole's directly south of it. Every face is
 * {@link #faceSize()} blocks square ({@code circumference / 4}); a block is {@code 1 / radius} of a radian of face angle,
 * so on the equatorial row world x is exactly longitude (as on the old flat map) and only z is new.
 *
 * <p>Where faces meet in the cross (along the row, and face 0 with both poles' faces) the ground runs straight on. The
 * rest of the cube's edges meet nothing in the world: past them each face's plane carries on ({@link #owner}: the
 * nearest face's), so the land looks right from a distance, and a player who steps more than {@link #SEAM_MARGIN}
 * blocks past such an edge is moved onto the face the ground there really belongs to ({@link #seamMove}), turned so
 * they keep the same heading over the ground. Kholinar is world 0, 0.
 *
 * <p>The map pixel of a world column ({@link #mapAt}) is the bundled map's (latitude and longitude, equidistant: see
 * {@code tools/roshar_globe_gen.py} {@code geo_px}).
 */
public final class RosharGlobe {
    /** How far past a face's edge (blocks) a player goes before being moved onto the face beyond. */
    public static final double SEAM_MARGIN = 1.0;
    /** How far past its edges (radians of face angle) a face's plane is read for terrain before the far side. */
    public static final double EXTEND = 1.2;

    private final CubeSphere cube;
    private final int circumference;
    private final double radius;
    private final double face;
    private final double seamX;
    private final int mapWidth;
    private final int mapHeight;
    private final double[] cx = new double[CubeSphere.FACES];
    private final double[] cz = new double[CubeSphere.FACES];

    /**
     * @param phiDeg longitude of face 0's centre (the face both poles' faces join)
     * @param mapWidth, mapHeight the bundled map's size in pixels (360 degrees by 180)
     * @param kholinarX, kholinarZ Kholinar's map pixel, which becomes world 0, 0
     */
    public RosharGlobe(double phiDeg, int circumference, int mapWidth, int mapHeight, double kholinarX,
            double kholinarZ) {
        this.cube = new CubeSphere(Math.toRadians(phiDeg));
        this.circumference = circumference;
        this.radius = circumference / (2 * Math.PI);
        this.face = circumference / 4.0;
        this.mapWidth = mapWidth;
        this.mapHeight = mapHeight;
        double[] k = CubeSphere.fromLonLat(lonOfMap(kholinarX), latOfMap(kholinarZ));
        int[] order = {0, 1, 2, -1}; // face k's place in the row, from face 0 eastwards (face 3 is west of 0)
        int kf = cube.face(k);
        if (kf >= 4) {
            throw new IllegalArgumentException("Kholinar must lie on an equatorial face; move cube.face0_lon_deg");
        }
        double[] ab = cube.angles(kf, k);
        // Kholinar is world 0, 0: face 0's middle is where that puts it
        double x0 = -ab[0] * radius - order[kf] * face;
        double z0 = -ab[1] * radius;
        for (int f = 0; f < 4; f++) {
            cx[f] = x0 + order[f] * face;
            cz[f] = z0;
        }
        cx[CubeSphere.NORTH] = x0;
        cz[CubeSphere.NORTH] = z0 - face;
        cx[CubeSphere.SOUTH] = x0;
        cz[CubeSphere.SOUTH] = z0 + face;
        // the seam: map x 0 (180 degrees from Kholinar's longitude), in open sea; lon is linear in x along the row
        this.seamX = -kholinarX / mapWidth * circumference;
    }

    public CubeSphere cube() {
        return cube;
    }

    public int circumference() {
        return circumference;
    }

    /** Blocks per radian on the planet. */
    public double radius() {
        return radius;
    }

    /** Blocks along a face's edge. */
    public double faceSize() {
        return face;
    }

    /**
     * World x of the seam (map x 0, in open sea on the far side from Kholinar): the world repeats every circumference
     * in x, and the first copy, where {@link #block} puts things, runs east from here.
     */
    public double seamX() {
        return seamX;
    }

    /** The middle of face {@code f} in the world ({x, z}). */
    public double[] centre(int f) {
        return new double[] {cx[f], cz[f]};
    }

    /** x relative to a face's centre, taken across the row's repeats to the nearest copy. */
    private double dx(int f, double x) {
        double d = x - cx[f];
        return d - circumference * Math.floor(d / circumference + 0.5);
    }

    /** How far (blocks, the larger axis) a column lies outside face {@code f}'s square; 0 or less inside it. */
    public double outside(int f, double x, double z) {
        return Math.max(Math.abs(dx(f, x)), Math.abs(z - cz[f])) - face / 2;
    }

    /** The face whose ground a column shows: the one it lies on, else the nearest (its plane carried on). */
    public int owner(double x, double z) {
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int f = 0; f < CubeSphere.FACES; f++) {
            double d = outside(f, x, z);
            if (d <= 0) {
                return f;
            }
            if (d < bestD) {
                bestD = d;
                best = f;
            }
        }
        return best;
    }

    /** Face angles {a, b} of a column on face {@code f} (past its edges where the column is off it). */
    public double[] angles(int f, double x, double z) {
        return new double[] {dx(f, x) / radius, (z - cz[f]) / radius};
    }

    /** The point on the planet (unit vector, {@link CubeSphere}) a column shows. */
    public double[] point(double x, double z) {
        int f = owner(x, z);
        return cube.point(f, Math.max(-EXTEND, Math.min(EXTEND, dx(f, x) / radius)),
                Math.max(-EXTEND, Math.min(EXTEND, (z - cz[f]) / radius)));
    }

    /** {longitude, latitude} in radians of a column. */
    public double[] lonLat(double x, double z) {
        return CubeSphere.lonLat(point(x, z));
    }

    /** The bundled map's pixel {x in [0, width), z} of a column. */
    public double[] mapAt(double x, double z) {
        double[] ll = lonLat(x, z);
        return new double[] {mapXOfLon(ll[0]), mapZOfLat(ll[1])};
    }

    /** World {x, z} of a point on the planet, on its own face (the first copy east of the {@link #seamX}). */
    public double[] block(double[] p) {
        int f = cube.face(p);
        double[] ab = cube.angles(f, p);
        double x = cx[f] + ab[0] * radius;
        return new double[] {seamX + wrap(x - seamX, circumference), cz[f] + ab[1] * radius};
    }

    /** World {x, z} of a longitude and latitude (radians). */
    public double[] blockOfLonLat(double lon, double lat) {
        return block(CubeSphere.fromLonLat(lon, lat));
    }

    /** World {x, z} of a map pixel. */
    public double[] blockOfMap(double mx, double mz) {
        return blockOfLonLat(lonOfMap(mx), latOfMap(mz));
    }

    /** World {x, z} of a point on face {@code f}'s plane, even past its edges (null on the far half of the planet). */
    @Nullable
    public double[] blockOnFace(int f, double[] p) {
        double[] ab = cube.angles(f, p);
        if (ab == null || Math.abs(ab[0]) > EXTEND || Math.abs(ab[1]) > EXTEND) {
            return null;
        }
        return new double[] {cx[f] + ab[0] * radius, cz[f] + ab[1] * radius};
    }

    public double lonOfMap(double mx) {
        return (mx / mapWidth - 0.5) * 2 * Math.PI;
    }

    public double latOfMap(double mz) {
        return (0.5 - mz / mapHeight) * Math.PI;
    }

    public double mapXOfLon(double lon) {
        return wrap((lon / (2 * Math.PI) + 0.5) * mapWidth, mapWidth);
    }

    public double mapZOfLat(double lat) {
        return (0.5 - lat / Math.PI) * mapHeight;
    }

    /**
     * Where a player at a column goes over a seam: {x, z, yaw turn in degrees} on the face the ground really belongs
     * to, or null where they stay (on a face, past an edge that runs straight on in the world, or less than
     * {@link #SEAM_MARGIN} past one that doesn't). The turn keeps their heading over the ground.
     */
    @Nullable
    public double[] seamMove(double x, double z) {
        int f = owner(x, z);
        if (outside(f, x, z) <= SEAM_MARGIN) {
            return null;
        }
        double[] p = point(x, z);
        int g = cube.face(p);
        if (g == f) {
            return null;
        }
        double[] to = blockOnFace(g, p);
        if (to == null) {
            return null;
        }
        // keep x near where the player is (the row repeats): move to the copy nearest
        to[0] = x + dxBetween(x, to[0]);
        // the heading over the ground: a step east on f, carried to g
        double[] ahead = blockOnFace(g, cube.point(f, dx(f, x) / radius + 1 / radius, (z - cz[f]) / radius));
        double turn = 0;
        if (ahead != null) {
            double ax = dxBetween(to[0], ahead[0]);
            double az = ahead[1] - to[1];
            turn = Math.toDegrees(Math.atan2(az, ax));
        }
        return new double[] {to[0], to[1], turn};
    }

    private static double wrap(double v, double period) {
        double r = v % period;
        return r < 0 ? r + period : r;
    }

    private double dxBetween(double from, double to) {
        double d = to - from;
        return d - circumference * Math.floor(d / circumference + 0.5);
    }
}
