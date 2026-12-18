package com.porcupinestudios.ringbearer.api.rig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

/**
 * The gait cycle (Rosen), foot placement (Raibert) and second-order body spring (t3ssel8r) in {@link RigState}: pure
 * maths, no game. Built on a four-legged test body with four groups (a lateral-sequence walk, like the mûmak).
 */
class GaitTest {
    static final RigState.Ground FLAT = (x, z, top, bottom) -> 0 <= top && 0 >= bottom ? 0 : Double.NaN;

    /** Four legs, hips at y 12, a 6 px thigh and a 6 px shin straight down; groups LH 0, LF 1, RH 2, RF 3. */
    static RigDef quadruped(float duty) {
        return quadruped(duty, 0);
    }

    static RigDef quadruped(float duty, float climbTilt) {
        Map<String, RigDef.Bone> bones = new LinkedHashMap<>();
        List<RigDef.Leg> legs = new ArrayList<>();
        bones.put("body", new RigDef.Bone(Optional.empty(), List.of(0f, 12f, 0f), List.of(0f, 0f, 0f), List.of()));
        String[] names = { "lf", "rf", "lh", "rh" };
        int[] group = { 1, 3, 0, 2 };
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? 5 : -5;
            float z = i < 2 ? -10 : 10;
            bones.put(names[i], new RigDef.Bone(Optional.of("body"), List.of(x, 12f, z), List.of(0f, 0f, 0f), List.of()));
            bones.put(names[i] + "_lo", new RigDef.Bone(Optional.of(names[i]), List.of(x, 18f, z), List.of(0f, 0f, 0f),
                    List.of()));
            legs.add(new RigDef.Leg(names[i], names[i] + "_lo", List.of(x, 24f, z), group[i],
                    Optional.of(List.of(0f, 0f, -1f)), 1f, false, Optional.empty()));
        }
        RigDef.Gait d = RigDef.Gait.DEFAULT;
        RigDef.Gait gait = new RigDef.Gait(0.5f, 8, 0.15f, d.lead(), d.reachUp(), d.reachDown(), d.maxTilt(),
                d.bodySpring(), 0, 0, 1, 2, 0.3f, 0, climbTilt, new RigDef.Motion(duty, 0, d.motion().bodyDamping(), 0));
        return new RigDef(List.of(), List.of(64, 32), 1f, Optional.empty(), bones, Optional.of("body"), Optional.empty(),
                legs, gait, List.of(), List.of(), List.of(), Optional.empty(), Optional.empty(), Map.of(),
                Optional.empty());
    }

    @Test
    void groupsGetEvenPhasesAndDuty() {
        RigSkeleton sk = new RigSkeleton(quadruped(0.7f));
        assertEquals(4, sk.groupCount);
        assertEquals(0.7f, sk.duty, 1e-6);
        // LF group 1 -> 0.25, RF 3 -> 0.75, LH 0 -> 0, RH 2 -> 0.5
        assertEquals(0.25f, sk.legs[0].phase(), 1e-6);
        assertEquals(0.75f, sk.legs[1].phase(), 1e-6);
        assertEquals(0f, sk.legs[2].phase(), 1e-6);
        assertEquals(0.5f, sk.legs[3].phase(), 1e-6);
        // no duty given: from the groups and overlap (four groups, overlap 1: a quarter of the cycle each)
        assertEquals(0.75f, new RigSkeleton(quadruped(0)).duty, 1e-6);
    }

    /** Walks 400 ticks with the given speed per tick; returns the order legs lifted in and their landing counts. */
    private static List<Integer> walk(RigState state, java.util.function.IntToDoubleFunction speed, int[] lands,
            List<double[]> planted) {
        RigState.Body body = new RigState.Body();
        body.walk = 1;
        List<Integer> lifts = new ArrayList<>();
        boolean[] was = new boolean[state.legs.length];
        double[][] last = new double[state.legs.length][];
        for (int t = 0; t < 400; t++) {
            body.vz = speed.applyAsDouble(t);
            body.z += body.vz;
            body.age = t;
            state.tick(body, FLAT, (leg, x, y, z) -> lands[leg]++);
            for (int i = 0; i < state.legs.length; i++) {
                RigState.LegState l = state.legs[i];
                if (l.stepping && !was[i]) {
                    lifts.add(i);
                }
                if (!l.stepping && was[i] == false && last[i] != null && planted != null) {
                    planted.add(new double[] { l.foot.x - last[i][0], l.foot.z - last[i][1] });
                }
                was[i] = l.stepping;
                last[i] = l.stepping ? null : new double[] { l.foot.x, l.foot.z };
            }
        }
        return lifts;
    }

    @Test
    void legsLiftInTheirPhaseOrderAndFeetNeverSlide() {
        RigState state = new RigState(new RigSkeleton(quadruped(0.7f)));
        int[] lands = new int[4];
        List<double[]> slides = new ArrayList<>();
        List<Integer> lifts = walk(state, t -> 0.08, lands, slides);
        // lateral sequence: LH (2), LF (0), RH (3), RF (1), over and over
        int[] order = { 2, 0, 3, 1 };
        List<Integer> steady = lifts.subList(8, lifts.size());
        int start = -1;
        for (int k = 0; k < 4; k++) {
            if (order[k] == steady.get(0)) {
                start = k;
            }
        }
        for (int k = 0; k < steady.size(); k++) {
            assertEquals(order[(start + k) % 4], steady.get(k), "lift " + k + " in order: " + steady);
        }
        for (double[] d : slides) {
            assertEquals(0, Math.hypot(d[0], d[1]), 1e-9, "a planted foot stays put");
        }
        int min = Integer.MAX_VALUE;
        int max = 0;
        for (int n : lands) {
            min = Math.min(min, n);
            max = Math.max(max, n);
        }
        assertTrue(min > 5 && max - min <= 1, "every leg steps as often: " + java.util.Arrays.toString(lands));
    }

    /**
     * The client sees a remote mob move in hops (the server's position every few ticks, eased over three), so its speed
     * a tick jumps about. Stepping must not follow that noise: the same distance gives the same steps, in order.
     */
    @Test
    void unevenClientMotionStepsLikeEvenMotion() {
        int[] even = new int[4];
        walk(new RigState(new RigSkeleton(quadruped(0.7f))), t -> 0.08, even, null);
        int[] hops = new int[4];
        // 0.32 blocks every four ticks, eased over three of them, nothing on the fourth
        List<Integer> lifts = walk(new RigState(new RigSkeleton(quadruped(0.7f))),
                t -> t % 4 == 3 ? 0 : 0.32 / 3, hops, null);
        int a = java.util.Arrays.stream(even).sum();
        int b = java.util.Arrays.stream(hops).sum();
        assertTrue(Math.abs(a - b) <= 4, "as many steps: even " + a + ", hopping " + b);
        int[] order = { 2, 0, 3, 1 };
        List<Integer> steady = lifts.subList(8, lifts.size());
        int start = java.util.Arrays.stream(new int[] { 0, 1, 2, 3 }).filter(k -> order[k] == steady.get(0)).findFirst()
                .getAsInt();
        for (int k = 0; k < steady.size(); k++) {
            assertEquals(order[(start + k) % 4], steady.get(k), "still in order: " + steady);
        }
    }

    /** Raibert: at a steady walk the foot lands as far ahead of its rest spot as it lifts behind it. */
    @Test
    void stanceIsCentredOnTheRestSpot() {
        RigSkeleton sk = new RigSkeleton(quadruped(0.7f));
        RigState state = new RigState(sk);
        RigState.Body body = new RigState.Body();
        body.walk = 1;
        boolean[] was = new boolean[4];
        double landSum = 0;
        double liftSum = 0;
        int landN = 0;
        int liftN = 0;
        for (int t = 0; t < 400; t++) {
            body.vz = 0.08;
            body.z += body.vz;
            state.tick(body, FLAT, null);
            Matrix4d world = RigState.toWorld(body);
            for (int i = 0; i < 4; i++) {
                RigState.LegState l = state.legs[i];
                if (t > 100 && l.stepping != was[i]) {
                    Vector3d home = world.transformPosition(new Vector3d(sk.legs[i].home().x, 0, sk.legs[i].home().z));
                    double ahead = l.foot.z - home.z;
                    if (l.stepping) { // just lifted (the foot moved one tick of its swing)
                        liftSum += ahead;
                        liftN++;
                    } else {
                        landSum += ahead;
                        landN++;
                    }
                }
                was[i] = l.stepping;
            }
        }
        double land = landSum / landN;
        double lift = liftSum / liftN;
        assertTrue(land > 0.05 && lift < -0.05, "lands ahead (" + land + "), lifts behind (" + lift + ")");
        assertEquals(land, -lift, 0.4 * land, "about as far each way");
    }

    @Test
    void secondOrderSettlesOvershootsByDamping() {
        SecondOrder bouncy = new SecondOrder(2, 0.4f, 0);
        SecondOrder firm = new SecondOrder(2, 1, 0);
        float peakB = 0;
        float peakF = 0;
        for (int t = 0; t < 200; t++) {
            peakB = Math.max(peakB, bouncy.tick(t == 0 ? 0 : 1));
            peakF = Math.max(peakF, firm.tick(t == 0 ? 0 : 1));
        }
        assertTrue(peakB > 1.05f, "under-damped overshoots: " + peakB);
        assertTrue(peakF <= 1.0001f, "critically damped doesn't: " + peakF);
        assertEquals(1, bouncy.value(), 1e-3);
        assertEquals(1, firm.value(), 1e-3);
        // a huge step stays stable
        SecondOrder fast = new SecondOrder(30, 0.2f, 2);
        fast.reset(0);
        for (int t = 0; t < 50; t++) {
            assertTrue(Float.isFinite(fast.update(1, 0.5f)));
        }
    }

    /** A wall: the plane {@code x = at} (axis 0) or {@code z = at} (axis 2), solid beyond it. */
    static RigState.Ground wall(int axis, double at) {
        return new RigState.Ground() {
            @Override
            public double height(double x, double z, double top, double bottom) {
                return 0 <= top && 0 >= bottom ? 0 : Double.NaN;
            }

            @Override
            public double wall(double x, double y, double z, double dx, double dz, double max) {
                double p = axis == 0 ? x : z;
                double v = axis == 0 ? dx : dz;
                if (Math.abs(v) < 1e-6) {
                    return Double.NaN;
                }
                double d = (at - p) / v;
                return d >= 0 && d <= max ? d : Double.NaN;
            }
        };
    }

    /**
     * Upside down under a ceiling (rolled over, or pitched over its head), every foot holds the rock above its belly;
     * with no ceiling in reach the feet hang rather than dropping to the floor.
     */
    @Test
    void upsideDownTheFeetHoldTheCeiling() {
        RigState.Ground ceiling = (x, z, top, bottom) -> top >= 1.5 && bottom <= 3 ? Math.min(top, 3)
                : 0 <= top && 0 >= bottom ? 0 : Double.NaN;
        for (boolean rolled : new boolean[] {true, false}) {
            RigState state = new RigState(new RigSkeleton(quadruped(0.7f, 30)));
            RigState.Body body = new RigState.Body();
            if (rolled) {
                body.tiltRoll = (float) Math.PI;
            } else {
                body.tiltPitch = (float) Math.PI;
            }
            for (int t = 0; t < 5; t++) {
                state.tick(body, ceiling, null);
            }
            assertEquals(4, state.braced(), "all four feet on the ceiling (rolled " + rolled + ")");
            for (RigState.LegState l : state.legs) {
                assertEquals(1.5, l.foot.y, 0.3, "foot on the ceiling (rolled " + rolled + ")");
            }
        }
        RigState hang = new RigState(new RigSkeleton(quadruped(0.7f, 30)));
        RigState.Body body = new RigState.Body();
        body.tiltRoll = (float) Math.PI;
        RigState.Ground high = (x, z, top, bottom) -> 0 <= top && 0 >= bottom ? 0 : Double.NaN;
        for (int t = 0; t < 5; t++) {
            hang.tick(body, high, null);
        }
        for (RigState.LegState l : hang.legs) {
            assertTrue(l.foot.y > 0.75, "a foot hangs above the hips, not on the floor: " + l.foot.y);
        }
    }

    /** Rolled onto its side (a sideways crawl), every foot holds the wall under its belly. */
    @Test
    void crawlingSidewaysTheFeetHoldTheWallBelowTheBelly() {
        RigState state = new RigState(new RigSkeleton(quadruped(0.7f, 30)));
        RigState.Body body = new RigState.Body();
        body.y = 2;
        body.tiltRoll = (float) Math.toRadians(80); // +x side rolled over: the belly faces +x, where the wall is
        RigState.Ground g = wall(0, 1.2);
        for (int t = 0; t < 5; t++) {
            state.tick(body, g, null);
        }
        assertEquals(4, state.braced(), "all four feet on the wall");
        for (RigState.LegState l : state.legs) {
            assertEquals(1.2, l.foot.x, 1e-6, "a foot on the wall's face");
        }
        // the other way round: rolled the other way, a wall at -x
        RigState other = new RigState(new RigSkeleton(quadruped(0.7f, 30)));
        body.tiltRoll = (float) Math.toRadians(-80);
        for (int t = 0; t < 5; t++) {
            other.tick(body, wall(0, -1.2), null);
        }
        assertEquals(4, other.braced());
    }

    /** Pitched up (head first up a wall), the feet hold the wall ahead: in front, where it faces. */
    @Test
    void climbingHeadFirstTheFeetHoldTheWallAhead() {
        RigState state = new RigState(new RigSkeleton(quadruped(0.7f, 30)));
        RigState.Body body = new RigState.Body();
        body.y = 2;
        body.tiltPitch = (float) Math.toRadians(70);
        for (int t = 0; t < 5; t++) {
            state.tick(body, wall(2, 1.5), null);
        }
        assertTrue(state.braced() >= 2, "feet on the wall ahead: " + state.braced());
        for (RigState.LegState l : state.legs) {
            if (l.braced) {
                assertEquals(1.5, l.foot.z, 1e-6);
            }
        }
        // and leaning back at a wall behind it holds nothing
        RigState back = new RigState(new RigSkeleton(quadruped(0.7f, 30)));
        for (int t = 0; t < 5; t++) {
            back.tick(body, wall(2, -1.5), null);
        }
        assertEquals(0, back.braced(), "nothing ahead");
    }

    /**
     * Walking off a one-block drop and up a two-block step (the entity's height jumps in a tick, as Minecraft's step-up
     * does), the body eases down and up without bouncing: it never goes back the other way by more than a hair, and it
     * never sinks past where it settles. The bounce the video showed came from the body jumping with the entity and
     * then springing back toward the feet.
     */
    @Test
    void aLedgeMovesTheBodyWithoutABounce() {
        RigState state = new RigState(new RigSkeleton(quadruped(0.7f)));
        RigState.Body body = new RigState.Body();
        body.scale = 1;
        // ground 0 before z 6, -1 from 6 to 14, +1 from 14 on
        RigState.Ground g = (x, z, top, bottom) -> {
            double h = z < 6 ? 0 : z < 14 ? -1 : 1;
            return h <= top && h >= bottom ? h : Double.NaN;
        };
        double[] seen = new double[260];
        for (int t = 0; t < seen.length; t++) {
            if (t < 200) {
                body.z += 0.1;
                body.vz = 0.1;
            } else {
                body.vz = 0;
            }
            body.y = body.z < 6 ? 0 : body.z < 14 ? -1 : 1; // the entity snaps, as a step-up or a short fall does
            body.walk = t < 200 ? 1 : 0;
            body.age = t;
            state.tick(body, g, null);
            seen[t] = body.y + state.lift * body.scale;
        }
        // the drop: from where the entity drops until just before the step, the body only goes down
        int drop = 60; // z passes 6 at tick 59
        int step = 140;
        double lowest = Double.MAX_VALUE;
        for (int t = drop; t < step; t++) {
            assertTrue(seen[t] <= seen[t - 1] + 0.03, "after the drop the body went back up at tick " + t + ": "
                    + seen[t - 1] + " -> " + seen[t]);
            lowest = Math.min(lowest, seen[t]);
        }
        assertTrue(lowest >= seen[step - 1] - 0.05, "sank past where it settled: " + lowest + " vs " + seen[step - 1]);
        assertTrue(seen[drop] > -0.5, "the body didn't drop with the entity in one tick: " + seen[drop]);
        // the step up: only up, and no higher than where it settles
        double highest = -Double.MAX_VALUE;
        for (int t = step + 1; t < seen.length; t++) {
            assertTrue(seen[t] >= seen[t - 1] - 0.03, "after the step the body went back down at tick " + t + ": "
                    + seen[t - 1] + " -> " + seen[t]);
            highest = Math.max(highest, seen[t]);
        }
        assertTrue(highest <= seen[seen.length - 1] + 0.05, "rose past where it settled: " + highest);
        assertEquals(1, seen[seen.length - 1], 0.15, "settled on the step");
    }

    /** A severed leg never steps again: its stump stays tucked under its hip while the others carry the body on. */
    @Test
    void aLostLegStopsWalkingAndTucks() {
        RigSkeleton sk = new RigSkeleton(quadruped(0.7f));
        RigState state = new RigState(sk);
        state.setCut(sk.legs[0].lower(), true);
        assertTrue(state.legLost(0));
        assertTrue(!state.legLost(1));
        int[] lands = new int[4];
        walk(state, t -> 0.05, lands, new ArrayList<>());
        assertEquals(0, lands[0], "the lost leg lands no steps");
        for (int i = 1; i < 4; i++) {
            assertTrue(lands[i] > 5, "leg " + i + " walks on: " + lands[i]);
        }
        // tucked: above the ground, near its hip
        RigState.LegState l = state.legs[0];
        assertTrue(l.foot.y > 0.1, "the stump is off the ground: " + l.foot.y);
    }
}
