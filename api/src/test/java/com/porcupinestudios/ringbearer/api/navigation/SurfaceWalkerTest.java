package com.porcupinestudios.ringbearer.api.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/** The surface follower on made-up rock: it stays on it over walls, edges, ceilings and steps, without jolts. */
class SurfaceWalkerTest {
    static final double HEIGHT = 1.5;
    static final double REACH = 3;

    static SurfaceWalker on(RoutePlanner.Voxels v, double x, double z) {
        SurfaceWalker w = new SurfaceWalker(HEIGHT, REACH);
        w.place(new Vector3d(x, 10 + HEIGHT, z), new Vector3d(0, 1, 0), new Vector3d(0, 0, 1));
        w.settle(v);
        return w;
    }

    /** Runs it toward {@code toward} for {@code ticks}; fails on a jolt (its up turning more than 6 degrees a tick). */
    static void run(SurfaceWalker w, RoutePlanner.Voxels v, Vector3d toward, int ticks) {
        for (int t = 0; t < ticks; t++) {
            Vector3d before = new Vector3d(w.up);
            assertTrue(w.step(v, toward, 0.15), "it lost the rock at tick " + t + " at " + w.centre);
            double turn = Math.toDegrees(Math.acos(Math.min(1, before.dot(w.up))));
            assertTrue(turn <= 6, "a jolt of " + turn + " degrees at " + w.centre);
        }
    }

    @Test
    void walksAlongFlatGround() {
        RoutePlanner.Voxels v = (x, y, z) -> y < 10;
        SurfaceWalker w = on(v, 0.5, 0.5);
        run(w, v, new Vector3d(0, 0, 1), 60);
        assertEquals(10 + HEIGHT, w.centre.y, 0.1);
        assertEquals(0, w.pitch, 1);
        assertEquals(0, w.roll, 1);
        assertTrue(w.centre.z > 8, "it went on: " + w.centre);
    }

    @Test
    void goesUpAWallAndOverTheTop() {
        RoutePlanner.Voxels v = (x, y, z) -> y < 10 || z >= 10 && y < 30; // a wall at z 10, 20 high, a plateau on top
        SurfaceWalker w = on(v, 0.5, 0.5);
        Vector3d ahead = new Vector3d(0, 0, 1);
        int t = 0;
        boolean climbed = false;
        for (; t < 600 && !(w.centre.y > 30 && w.centre.z > 14); t++) {
            // where it heads: on, the way it faces along the rock (as a creature following a route does)
            run(w, v, new Vector3d(w.forward).add(ahead.mul(0)), 1);
            climbed |= Math.abs(w.pitch - 90) < 8 && w.up.z < -0.9;
        }
        assertTrue(climbed, "it went up the face, nose up and belly to it");
        assertTrue(w.centre.y > 30 && w.centre.z > 14, "on top: " + w.centre);
        assertEquals(30 + HEIGHT, w.centre.y, 0.3);
    }

    @Test
    void goesUpAWallOntoTheCeilingUpsideDown() {
        // a floor at 10, a wall at z 10 up to a roof under y 25 that runs on to z -20 (a cave's mouth from inside)
        RoutePlanner.Voxels v = (x, y, z) -> y < 10 || z >= 10 || y >= 25;
        SurfaceWalker w = on(v, 0.5, 0.5);
        boolean ceiling = false;
        for (int t = 0; t < 800 && !ceiling; t++) {
            run(w, v, new Vector3d(w.forward), 1);
            ceiling = w.up.y < -0.95 && w.centre.z < 6;
        }
        assertTrue(ceiling, "hanging under the roof: up " + w.up + " at " + w.centre);
        assertEquals(25 - HEIGHT, w.centre.y, 0.3);
        // and on along it, upside down
        double z = w.centre.z;
        run(w, v, new Vector3d(0, 0, -1), 40);
        assertTrue(w.centre.z < z - 4, "it went on along the roof");
        assertTrue(w.up.y < -0.95);
    }

    @Test
    void flowsOverLargeSteps() {
        // a staircase: two blocks up every two blocks on (45 degrees), from z 5
        RoutePlanner.Voxels v = (x, y, z) -> y < 10 || z >= 5 && y < 10 + 2 * ((z - 5) / 2 + 1);
        SurfaceWalker w = on(v, 0.5, 0.5);
        double most = 0;
        for (int t = 0; t < 200; t++) {
            run(w, v, new Vector3d(0, 1, 1), 1);
            if (w.centre.z > 12 && w.centre.z < 30) {
                most = Math.max(most, Math.abs(w.pitch - 45));
            }
        }
        assertTrue(w.centre.z > 18, "it went up the stairs: " + w.centre);
        assertTrue(most < 20, "it lies along the slope of the steps, not each step: off by up to " + most);
    }

    @Test
    void crawlsSidewaysAlongAWall() {
        RoutePlanner.Voxels v = (x, y, z) -> y < 10 || z >= 10;
        SurfaceWalker w = new SurfaceWalker(HEIGHT, REACH);
        w.place(new Vector3d(0.5, 16, 10 - HEIGHT), new Vector3d(0, 0, -1), new Vector3d(1, 0, 0));
        run(w, v, new Vector3d(1, 0, 0), 80);
        assertTrue(w.centre.x > 10, "it went along the wall: " + w.centre);
        assertEquals(10 - HEIGHT, w.centre.z, 0.2);
        assertEquals(16, w.centre.y, 0.5);
        assertTrue(Math.abs(Math.abs(w.roll) - 90) < 5, "on its side: roll " + w.roll);
    }
}
