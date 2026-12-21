package com.porcupinestudios.stormlight.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Roshar's cube-sphere: faces that touch in the world show the same ground on both sides of their shared edge, every
 * point of the planet has one place in the world and comes back from it, and the seam moves land a player on the same
 * ground, heading the same way over it.
 */
final class CubeSphereTest {
    // the numbers of the bundled map: 4096 x 2337 pixels, 64 blocks a pixel, Kholinar's pixel
    private static final RosharGlobe G = new RosharGlobe(-12, 262144, 4096, 2337, 2519.2, 1447.0);

    private static double dist(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    @Test
    void kholinarIsTheOrigin() {
        double[] m = G.mapAt(0, 0);
        assertEquals(2519.2, m[0], 1e-6);
        assertEquals(1447.0, m[1], 1e-6);
        assertEquals(1, G.owner(0, 0)); // Kholinar is on face 1, east of the face both poles join
    }

    @Test
    void facesThatTouchInTheWorldMatchAlongTheirEdge() {
        double half = G.faceSize() / 2;
        double r = G.radius();
        // one block either side of each edge that runs straight on: the two points are a block apart on the planet
        for (double t = -0.99; t <= 0.99; t += 0.01) {
            double[] c0 = G.centre(0);
            double[][] pairs = {
                    {c0[0] + half - 0.5, c0[1] + t * half, c0[0] + half + 0.5, c0[1] + t * half}, // 0 | 1
                    {c0[0] - half - 0.5, c0[1] + t * half, c0[0] - half + 0.5, c0[1] + t * half}, // 3 | 0
                    {c0[0] + t * half, c0[1] - half - 0.5, c0[0] + t * half, c0[1] - half + 0.5}, // north | 0
                    {c0[0] + t * half, c0[1] + half - 0.5, c0[0] + t * half, c0[1] + half + 0.5}, // 0 | south
                    {c0[0] - 3 * half - 0.5, c0[1] + t * half, c0[0] - 3 * half + 0.5, c0[1] + t * half}, // 2 | 3 (wrap)
            };
            for (double[] q : pairs) {
                double d = dist(G.point(q[0], q[1]), G.point(q[2], q[3])) * r;
                assertTrue(d < 1.5, "edge jump " + d + " blocks at " + q[0] + ", " + q[1]);
            }
        }
    }

    @Test
    void everyPointHasOnePlaceAndComesBack() {
        Random random = new Random(7);
        for (int i = 0; i < 20000; i++) {
            double[] p = CubeSphere.fromLonLat((random.nextDouble() * 2 - 1) * Math.PI,
                    Math.asin(random.nextDouble() * 2 - 1));
            double[] b = G.block(p);
            assertTrue(G.outside(G.owner(b[0], b[1]), b[0], b[1]) <= 1e-6, "not on a face");
            assertTrue(dist(G.point(b[0], b[1]), p) * G.radius() < 0.01, "round trip");
        }
    }

    @Test
    void seamMovesKeepTheGroundAndTheHeading() {
        Random random = new Random(11);
        int moved = 0;
        double worst = 0;
        double half = G.faceSize() / 2;
        for (int i = 0; i < 20000; i++) {
            // a column a little past the edge of some face
            int f = random.nextInt(6);
            double[] c = G.centre(f);
            double u = (random.nextDouble() * 2 - 1) * half;
            double past = half + RosharGlobe.SEAM_MARGIN + random.nextDouble() * 20;
            double x, z;
            switch (random.nextInt(4)) {
                case 0 -> { x = c[0] + past; z = c[1] + u; }
                case 1 -> { x = c[0] - past; z = c[1] + u; }
                case 2 -> { x = c[0] + u; z = c[1] + past; }
                default -> { x = c[0] + u; z = c[1] - past; }
            }
            double[] m = G.seamMove(x, z);
            if (m == null) {
                // only where the edge runs straight on: there the column is on another face already
                assertTrue(G.outside(G.owner(x, z), x, z) <= RosharGlobe.SEAM_MARGIN, "stuck past an edge");
                continue;
            }
            moved++;
            assertTrue(dist(G.point(x, z), G.point(m[0], m[1])) * G.radius() < 0.5, "moved onto other ground");
            assertTrue(G.outside(G.owner(m[0], m[1]), m[0], m[1]) <= 0, "landed off a face");
            assertNull(G.seamMove(m[0], m[1]), "moved back at once");
            // a step east before the move is a step along the turned heading after it
            double step = 4;
            double[] ahead = G.point(x + step, z);
            double t = Math.toRadians(m[2]);
            double[] after = G.point(m[0] + step * Math.cos(t), m[1] + step * Math.sin(t));
            if (G.owner(x + step, z) != G.owner(x, z)) {
                continue; // the step crosses where two faces' carried-on planes meet (near a corner): no one ground
            }
            worst = Math.max(worst, dist(ahead, after) * G.radius() / step);
            assertTrue(dist(ahead, after) * G.radius() < step * 0.35, "heading off by " + dist(ahead, after) * G.radius() + " at " + x + ", " + z + " owner " + G.owner(x, z) + " to " + m[0] + ", " + m[1] + " turn " + m[2] + " ahead owner " + G.owner(x + step, z));
        }
        assertTrue(moved > 5000, "moved " + moved);
        System.out.println("seam moves: " + moved + ", worst heading drift " + worst);
    }

    /** tools/export_mod_data.py places cities with its own copy of the projection (cube_block): the same numbers. */
    @Test
    void theExportPlacesAsTheGameDoes() {
        double[][] cases = {{1747.4, 1690.5, -49395.2, 10950.317}, {1969.5, 1678.2, -35180.8, 9681.532},
                {2224.3, 1796.8, -22661.348, 18711.628}, {1500, 1455, -65228.8, 428.564}};
        for (double[] c : cases) {
            double[] b = G.blockOfMap(c[0], c[1]);
            assertEquals(c[2], b[0], 0.01);
            assertEquals(c[3], b[1], 0.01);
        }
    }

    @Test
    void polesAreOnTheirFaces() {
        double[] n = G.blockOfLonLat(0, Math.PI / 2);
        double[] s = G.blockOfLonLat(0, -Math.PI / 2);
        assertNotNull(n);
        assertEquals(CubeSphere.NORTH, G.owner(n[0], n[1]));
        assertEquals(CubeSphere.SOUTH, G.owner(s[0], s[1]));
    }
}
