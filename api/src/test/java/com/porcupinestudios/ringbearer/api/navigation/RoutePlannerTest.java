package com.porcupinestudios.ringbearer.api.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Ability;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Kind;
import com.porcupinestudios.ringbearer.api.navigation.RoutePlanner.Route;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

/** The climbing planner on made-up terrain: it walks, climbs and goes down only where that is the better way. */
class RoutePlannerTest {
    /** A chasmfiend-sized climber: 3 wide, 3 tall, steps 2, drops 3, climbs 40. */
    static final Ability FIEND = new Ability(2.5, 3, 2, 3, 40, 8, 2.5, 1.5);

    /** Terrain from a height per column (solid from 0 up to it), plus extra solid blocks. */
    record Terrain(int[][] h, IntPredicate extra) implements RoutePlanner.Voxels {
        @Override
        public boolean solid(int x, int y, int z) {
            if (x < 0 || z < 0 || x >= h.length || z >= h[0].length) {
                return y < 0 ? true : y < 64; // a wall round the map
            }
            return y < h[x][z] || extra.test(x * 100000 + y * 100 + z) && y >= 0;
        }
    }

    static int[][] flat(int n, int height) {
        int[][] h = new int[n][n];
        for (int[] row : h) {
            java.util.Arrays.fill(row, height);
        }
        return h;
    }

    static Route plan(Terrain t, double sx, double sy, double sz, double gx, double gy, double gz) {
        return RoutePlanner.plan(t, FIEND, sx + 0.5, sy, sz + 0.5, gx + 0.5, gy, gz + 0.5, 2, 60, 40000);
    }

    @Test
    void walksOnFlatGround() {
        Terrain t = new Terrain(flat(40, 10), i -> false);
        Route r = plan(t, 5, 10, 5, 30, 10, 30);
        assertNotNull(r);
        assertTrue(r.reached());
        assertFalse(r.climbs());
    }

    @Test
    void climbsAWallItCannotGoRound() {
        int[][] h = flat(40, 10);
        for (int x = 0; x < 40; x++) {
            for (int z = 20; z < 40; z++) {
                h[x][z] = 30; // a plateau 20 up across the whole map
            }
        }
        Terrain t = new Terrain(h, i -> false);
        Route r = plan(t, 20, 10, 5, 20, 30, 32);
        assertTrue(r.reached(), r.toString());
        assertEquals(1, r.moves().stream().filter(m -> m.kind() == Kind.CLIMB_UP).count(), r.toString());
    }

    @Test
    void startsPressedToTheWallItClimbs() {
        int[][] h = flat(40, 10);
        for (int x = 0; x < 40; x++) {
            for (int z = 20; z < 40; z++) {
                h[x][z] = 30;
            }
        }
        Terrain t = new Terrain(h, i -> false);
        Route r = plan(t, 20, 10, 19, 20, 30, 32); // its middle in the last column before the face: too close to stand
        assertNotNull(r);
        assertTrue(r.reached(), r.toString());
        assertTrue(r.climbs(), r.toString());
    }

    @Test
    void walksRoundWhenARampIsNear() {
        int[][] h = flat(40, 10);
        for (int x = 0; x < 40; x++) {
            for (int z = 20; z < 40; z++) {
                h[x][z] = 14;
            }
        }
        for (int z = 14; z < 20; z++) { // a ramp up at x 30..35: 2 blocks a step... gentler: 1 every column
            for (int x = 30; x < 36; x++) {
                h[x][z] = 10 + (z - 14) * 4 / 6;
            }
        }
        Terrain t = new Terrain(h, i -> false);
        Route r = plan(t, 32, 10, 8, 32, 14, 30);
        assertTrue(r.reached(), r.toString());
        assertFalse(r.climbs(), r.toString());
    }

    @Test
    void goesDownIntoAChasmHeadFirst() {
        int[][] h = flat(40, 40);
        for (int x = 0; x < 40; x++) {
            for (int z = 15; z < 27; z++) {
                h[x][z] = 10; // a chasm 12 wide, 30 deep
            }
        }
        Terrain t = new Terrain(h, i -> false);
        Route r = plan(t, 20, 40, 5, 20, 10, 21);
        assertTrue(r.reached(), r.toString());
        assertEquals(1, r.moves().stream().filter(m -> m.kind() == Kind.CLIMB_DOWN).count(), r.toString());
    }

    @Test
    void anOverhangSendsItToAnotherPlace() {
        int[][] h = flat(40, 10);
        for (int x = 0; x < 40; x++) {
            for (int z = 20; z < 40; z++) {
                h[x][z] = 30;
            }
        }
        // a lip sticking out 6 blocks over the foot of the wall everywhere but x 30..34 (more than it leans out)
        IntPredicate lip = i -> {
            int x = i / 100000;
            int y = (i / 100) % 1000;
            int z = i % 100;
            return y >= 27 && y < 30 && z >= 14 && z < 20 && (x < 30 || x > 34);
        };
        Terrain t = new Terrain(h, lip);
        Route r = plan(t, 10, 10, 10, 10, 30, 32);
        assertTrue(r.reached(), r.toString());
        var up = r.moves().stream().filter(m -> m.kind() == Kind.CLIMB_UP).findFirst().orElseThrow();
        assertTrue(up.x() >= 30 && up.x() <= 34, "climbed under the overhang at x " + up.x());
    }

    @Test
    void anUnreachableGoalGivesTheNearestSpot() {
        int[][] h = flat(40, 10);
        for (int x = 0; x < 40; x++) {
            for (int z = 20; z < 40; z++) {
                h[x][z] = 60; // 50 up: more than it climbs
            }
        }
        Terrain t = new Terrain(h, i -> false);
        Route r = plan(t, 20, 10, 5, 20, 60, 30);
        assertFalse(r.reached());
        var last = r.moves().get(r.moves().size() - 1);
        assertTrue(last.z() >= 17, "got as near as the wall's foot, z " + last.z());
    }
}
