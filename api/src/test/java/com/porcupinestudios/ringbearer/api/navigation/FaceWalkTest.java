package com.porcupinestudios.ringbearer.api.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class FaceWalkTest {
    private static final Vec3 EAST = new Vec3(1, 0, 0);

    @Test
    void upAWallOverItsTopAndDownTheFarSide() {
        // a floor whose top is at y 0, and a wall two high and one thick at x 3
        FaceWalk.Solid world = (x, y, z) -> y < 0 || x == 3 && y < 2;
        var s = new FaceWalk.Spot(new Vec3(1.5, 0, 0.5), Direction.UP, EAST);
        s = FaceWalk.go(world, s, 1);
        assertEquals(Direction.UP, s.face());
        s = FaceWalk.go(world, s, 1);
        assertEquals(Direction.WEST, s.face());
        near(new Vec3(3, 0.5, 0.5), s.at());
        near(new Vec3(0, 1, 0), s.heading());
        s = FaceWalk.go(world, s, 2);
        assertEquals(Direction.UP, s.face());
        near(new Vec3(3.5, 2, 0.5), s.at());
        near(EAST, s.heading());
        s = FaceWalk.go(world, s, 1);
        assertEquals(Direction.EAST, s.face());
        near(new Vec3(4, 1.5, 0.5), s.at());
        s = FaceWalk.go(world, s, 2.5);
        near(new Vec3(5, 0, 0.5), s.at());
        near(EAST, s.heading());
    }

    @Test
    void neverLeavesTheRock() {
        Random random = new Random(5);
        for (int run = 0; run < 200; run++) {
            long seed = random.nextLong();
            FaceWalk.Solid world = (x, y, z) -> y < -3 || y < 4 && new Random(seed ^ x * 73856093L ^ y * 19349663L ^ z * 83492791L).nextInt(100) < 35;
            FaceWalk.Spot s = FaceWalk.nearest(world, new Vec3(0.4, 0.3, 0.6), 1.9, Direction.UP);
            if (s == null) {
                continue;
            }
            for (int i = 0; i < 300; i++) {
                double a = random.nextDouble() * 6.3;
                Vec3 way = FaceWalk.along(new Vec3(Math.cos(a), random.nextDouble() * 2 - 1, Math.sin(a)), s.face());
                double far = random.nextDouble() * 0.7;
                FaceWalk.Spot to = FaceWalk.go(world, new FaceWalk.Spot(s.at(), s.face(), way == null ? s.heading() : way), far);
                assertTrue(FaceWalk.holds(world, to.at(), to.face()), "off the rock at " + to + " from " + s);
                assertEquals(0, to.heading().dot(to.out()), 1e-6);
                assertEquals(1, to.heading().length(), 1e-6);
                assertTrue(to.at().distanceTo(s.at()) <= far + 1e-3, "it jumped");
                s = to;
            }
        }
    }

    @Test
    void theNearestFaceIsTheOneItWasOn() {
        FaceWalk.Solid world = (x, y, z) -> y < 0;
        var s = FaceWalk.nearest(world, new Vec3(0.2, 0.3, 0.7), 0.75, Direction.UP);
        assertEquals(Direction.UP, s.face());
        near(new Vec3(0.2, 0, 0.7), s.at());
        assertNull(FaceWalk.nearest(world, new Vec3(0.2, 1.3, 0.7), 0.75, Direction.UP));
        // in the corner of a floor and a wall, either would do: it stays
        FaceWalk.Solid corner = (x, y, z) -> y < 0 || x > 0;
        assertEquals(Direction.WEST, FaceWalk.nearest(corner, new Vec3(0.98, 0.02, 0.5), 0.75, Direction.WEST).face());
        assertEquals(Direction.UP, FaceWalk.nearest(corner, new Vec3(0.98, 0.02, 0.5), 0.75, Direction.UP).face());
    }

    private static void near(Vec3 want, Vec3 got) {
        assertTrue(want.distanceTo(got) < 1e-3, "at " + got + ", not " + want);
    }
}
