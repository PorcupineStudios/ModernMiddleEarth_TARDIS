package com.porcupinestudios.ringbearer.api.rig;

import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * One creature's moving rig: where each foot stands, which feet are mid-step, and the body's height and tilt. Ticked
 * on both sides from the same inputs (server: hitboxes and stomps; client: drawing), so both agree closely without
 * syncing feet. Pure maths over a {@link Ground} query, no game classes; unit-tested.
 */
public final class RigState {
    /** Ground height under a column: the top of the highest solid surface between {@code top} and {@code bottom}. */
    public interface Ground {
        /** NaN when there is no ground in that span. */
        double height(double x, double z, double top, double bottom);

        /**
         * How far from (x, y, z) along the level direction (dx, dz) the first solid block face is, up to {@code max};
         * NaN when there is none. Used by braced legs (a chasmfiend's legs up on the chasm walls).
         */
        default double wall(double x, double y, double z, double dx, double dz, double max) {
            return Double.NaN;
        }

        /**
         * How far from (x, y, z) along any direction (dx, dy, dz) the first solid block is, up to {@code max}; NaN when
         * there is none. Feet on a ceiling, a slope or a wall at any angle cast this way. By default a level ray asks
         * {@link #wall} and any other steps along it, asking {@link #height} for one block at a time.
         */
        /**
         * Whether the point is inside something solid. Feet found inside the rock (a cliff right ahead, a rough wall)
         * are moved out onto its face with this. By default nothing is (a ground that only knows surfaces).
         */
        default boolean solid(double x, double y, double z) {
            return false;
        }

        default double ray(double x, double y, double z, double dx, double dy, double dz, double max) {
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-9) {
                return Double.NaN;
            }
            dx /= len;
            dy /= len;
            dz /= len;
            if (Math.abs(dy) < 1e-3) {
                return wall(x, y, z, dx, dz, max);
            }
            for (double d = 0.25; d <= max; d += 0.25) {
                double py = y + dy * d;
                if (!Double.isNaN(height(x + dx * d, z + dz * d, py, py))) {
                    return Math.max(0, d - 0.2);
                }
            }
            return Double.NaN;
        }
    }

    /** Footfalls (sounds, dust, shake, stomp damage). */
    public interface Footfall {
        void landed(int leg, double x, double y, double z);
    }

    /** What the rig needs from its entity each tick (and each frame, with positions interpolated). */
    public static final class Body {
        public double x;
        public double y;
        public double z;
        /** Extra body pitch and roll from the mob ({@link RigHost#rigTilt}), radians. */
        public float tiltPitch;
        public float tiltRoll;
        /** Body yaw, Minecraft degrees. */
        public float yaw;
        /** Movement this tick, blocks. */
        public double vx;
        public double vz;
        public float scale = 1;
        /** 0 standing still, 1 walking at full stride. */
        public float walk;
        /** Head turn against the body, degrees. */
        public float headYaw;
        public float headPitch;
        public float age;
        /** How far into hiding (0 up, 1 crouched into its rock pose), eased. */
        public float hide;
        /** Off the ground (flying, falling, swimming): feet hang instead of stepping. */
        public boolean airborne;
        /** In the air by its own leap ({@link RigHost#rigLeaping}): the feet let go at once, tucked while it rises. */
        public boolean leap;
        /** How far into sitting on its seat, 0 standing to 1 seated, linear (the pose eases it). */
        public float sit;
        /** The action playing ({@code RigSkeleton.actions} index, -1 none) and how far into it, ticks. */
        public int action = -1;
        public float actionTime;
        /** The bone recoiling from a hit (-1 none) and ticks since the hit. */
        public int flinchBone = -1;
        public float flinchTime;
    }

    public final class LegState {
        public final Vector3d foot = new Vector3d();
        final Vector3d from = new Vector3d();
        final Vector3d to = new Vector3d();
        /** Where the foot was last tick: frames are drawn between that and now. */
        final Vector3d prev = new Vector3d();
        /** Which way the foot lifts off its hold as it swings: up off the ground, out from a wall. */
        final Vector3d lift = new Vector3d(0, 1, 0);
        /** Extra height of this swing (blocks): a step from one surface to another arcs out over the edge between. */
        double over;
        public boolean stepping;
        /** Where the foot goes while seated (on the floor in front of the seat); valid while {@code seated}. */
        public final Vector3d seat = new Vector3d();
        public boolean seated;
        /** Planted on a wall to the side instead of the ground (a braced leg). */
        public boolean braced;
        float t;
        float dt;
        boolean placed;
        int cycle;
        /** The share of its arc this step lifts (lowered where the arc would fold the leg against its hip). */
        double arcK = 1;
        /** How far this step's landing was moved off its target to a hold the leg can reach without going through rock. */
        final Vector3d shift = new Vector3d();
        /** The face the moved hold was found on faces this way; {@code shift} runs across it. */
        final Vector3d shiftN = new Vector3d(0, 1, 0);
        /** How far off the face the moved hold is looked for again as its target moves. */
        double shiftRise;
        /** Ticks before a leg that found no clear hold looks again (it stays where it is, bracing, meanwhile). */
        int retry;
    }

    public final RigSkeleton skeleton;
    public final LegState[] legs;
    /** Per leg this tick: which way a step from its hold lifts off. */
    private final Vector3d[] liftOff;
    public float lift;
    public float prevLift;
    public float pitch;
    public float prevPitch;
    public float roll;
    public float prevRoll;
    /** Per chain, per bone: yaw bend (radians), this tick and the last. */
    public final float[][] chainYaw;
    public final float[][] prevChainYaw;
    /** Per chain, per bone: pitch bend from the body's bounce (radians), this tick and the last. */
    public final float[][] chainPitch;
    public final float[][] prevChainPitch;
    /** Per chain, per bone: pitch bend that keeps the chain off the ground and out of walls (radians, chain {@code clear}). */
    public final float[][] chainClear;
    /** How fast each chain bend is changing, radians a tick. */
    private final float[][] chainClearV;
    private final float[][] chainClearYawV;
    public final float[][] prevChainClear;
    /** The same, side to side (a tail turning past a chasm wall). */
    public final float[][] chainClearYaw;
    public final float[][] prevChainClearYaw;
    /** Spring speeds (radians a tick), for chains with wobble or bounce. */
    private final float[][] chainYawV;
    private final float[][] chainPitchV;
    private double lastY = Double.NaN;
    private double lastX = Double.NaN;
    private double lastY2 = Double.NaN;
    private double lastZ = Double.NaN;
    /** The entity's height last tick, so a sudden step up or down moves the body smoothly (see settleBody). */
    private double settleY = Double.NaN;
    private double lastVy;
    public float walk;
    public float prevWalk;
    private float lastYaw = Float.NaN;
    /** How far a heavy footfall has pushed the body down (blocks at scale 1), springing back over a few ticks. */
    private float thump;
    private int lastGroup = -1;
    private int stillTicks;
    /** Ticks in the air this fall (0 on the ground), the entity's height last tick of it, and its fastest drop (blocks a tick). */
    private int airTicks;
    private double fallY = Double.NaN;
    private double fallSpeed;
    /** How far this fall has dropped so far (blocks), and whether the feet have let go (a fall past the legs' reach). */
    private double fallen;
    private boolean hung;
    /** The gait cycle: whole turns since it started; each leg lifts as it passes the leg's phase. */
    public double phase;
    private float gaitYaw = Float.NaN;
    /** The body's motion, smoothed so the feet don't step on the client's uneven position updates. */
    private final SecondOrder velX = new SecondOrder(2.5f, 1f, 0f);
    private final SecondOrder velZ = new SecondOrder(2.5f, 1f, 0f);
    private final SecondOrder velY = new SecondOrder(2.5f, 1f, 0f);
    private double gaitY = Double.NaN;
    private final SecondOrder turnRate = new SecondOrder(2.5f, 1f, 0f);
    /** The body's height and tilt following the feet (second-order dynamics, {@link SecondOrder}). */
    private final SecondOrder liftSpring;
    private final SecondOrder pitchSpring;
    private final SecondOrder rollSpring;

    /**
     * Per bone: cut off, with all that hangs from it (a severed limb): not drawn, no hitbox. A leg with a cut bone no
     * longer walks: its stump is held tucked under the hip and the other legs carry the body. Set by the driver.
     */
    public final boolean[] cut;

    /** How many more legs are lost on its left (+x) than on its right: the side that lost more sags. */
    private int lossImbalance() {
        int n = 0;
        for (int i = 0; i < legs.length; i++) {
            if (legLost(i)) {
                n += skeleton.legs[i].home().x > 0 ? 1 : -1;
            }
        }
        return n;
    }

    /** The most {@link #shiftX} changes a tick (rig blocks). */
    private static final float LOSS_EASE = 0.02f;

    /**
     * Where leg {@code i}'s rest spot moves with legs lost beside it (rig x, z added): toward each lost leg next to it on
     * its side, {@code loss_spread} of the way, so the legs left share the gap's load.
     */
    private Vector3d lossReach(int i, float spread) {
        Vector3d d = new Vector3d();
        if (spread <= 0 || legLost(i)) {
            return d;
        }
        RigSkeleton.Leg me = skeleton.legs[i];
        float side = Math.signum(me.home().x);
        for (int j = 0; j < legs.length; j++) {
            if (j == i || !legLost(j) || Math.signum(skeleton.legs[j].home().x) != side) {
                continue;
            }
            // only its neighbours: no leg of its side stands between them
            float zj = skeleton.legs[j].home().z;
            boolean between = false;
            for (int k = 0; k < legs.length && !between; k++) {
                float zk = skeleton.legs[k].home().z;
                between = k != i && k != j && !legLost(k) && Math.signum(skeleton.legs[k].home().x) == side
                        && (zk - me.home().z) * (zk - zj) < 0;
            }
            if (!between) {
                d.add(0, 0, (zj - me.home().z) * spread);
            }
        }
        return d;
    }

    /** Whether leg {@code i} has lost its upper or lower bone. */
    public boolean legLost(int i) {
        RigSkeleton.Leg leg = skeleton.legs[i];
        return cut[leg.upper()] || cut[leg.lower()];
    }

    /** Cuts bone {@code b} and every bone below it, or mends them. */
    public void setCut(int b, boolean off) {
        cut[b] = off;
        for (int c = 0; c < skeleton.count; c++) {
            for (int p = skeleton.parent[c]; p >= 0; p = skeleton.parent[p]) {
                if (p == b) {
                    cut[c] = off;
                    break;
                }
            }
        }
    }

    public RigState(RigSkeleton skeleton) {
        this.skeleton = skeleton;
        cut = new boolean[skeleton.count];
        RigDef.Gait g = skeleton.def.gait();
        RigDef.Motion m = g.motion();
        float f = m.bodyFrequency() > 0 ? m.bodyFrequency() : Math.max(0.3f, g.bodySpring() * 6);
        liftSpring = new SecondOrder(f, m.bodyDamping(), m.bodyResponse());
        pitchSpring = new SecondOrder(f, m.bodyDamping(), m.bodyResponse());
        rollSpring = new SecondOrder(f, m.bodyDamping(), m.bodyResponse());
        legs = new LegState[skeleton.legs.length];
        liftOff = new Vector3d[legs.length];
        for (int i = 0; i < legs.length; i++) {
            legs[i] = new LegState();
            liftOff[i] = new Vector3d(0, 1, 0);
        }
        int nc = skeleton.chains.length;
        chainYaw = new float[nc][];
        prevChainYaw = new float[nc][];
        chainPitch = new float[nc][];
        prevChainPitch = new float[nc][];
        chainYawV = new float[nc][];
        chainPitchV = new float[nc][];
        chainClear = new float[nc][];
        prevChainClear = new float[nc][];
        chainClearYaw = new float[nc][];
        prevChainClearYaw = new float[nc][];
        chainClearV = new float[nc][];
        chainClearYawV = new float[nc][];
        for (int i = 0; i < nc; i++) {
            int n = skeleton.chains[i].bones().length;
            chainYaw[i] = new float[n];
            prevChainYaw[i] = new float[n];
            chainPitch[i] = new float[n];
            prevChainPitch[i] = new float[n];
            chainYawV[i] = new float[n];
            chainPitchV[i] = new float[n];
            chainClear[i] = new float[n];
            prevChainClear[i] = new float[n];
            chainClearYaw[i] = new float[n];
            prevChainClearYaw[i] = new float[n];
            chainClearV[i] = new float[n];
            chainClearYawV[i] = new float[n];
        }
    }

    /** Rig space to world: translate to the entity, turn to its yaw, scale. */
    public static Matrix4d toWorld(Body b) {
        return new Matrix4d().translation(b.x, b.y, b.z).rotateY(Math.toRadians(-b.yaw)).scale(b.scale);
    }

    public void tick(Body body, Ground ground, Footfall footfall) {
        RigDef.Gait g = skeleton.def.gait();
        float s = body.scale;
        prevLift = lift;
        prevPitch = pitch;
        prevRoll = roll;
        prevWalk = walk;
        prevShiftX = shiftX;
        prevSurge = surge;
        // legs lost: the weight goes over the side that still has them, eased (a cut leg doesn't move it at once)
        float lean = -lossImbalance() * g.motion().lossShift();
        shiftX += clamp(lean - shiftX, LOSS_EASE);
        for (LegState l : legs) {
            l.prev.set(l.foot);
        }
        for (int c = 0; c < chainYaw.length; c++) {
            System.arraycopy(chainYaw[c], 0, prevChainYaw[c], 0, chainYaw[c].length);
            System.arraycopy(chainPitch[c], 0, prevChainPitch[c], 0, chainPitch[c].length);
            System.arraycopy(chainClear[c], 0, prevChainClear[c], 0, chainClear[c].length);
            System.arraycopy(chainClearYaw[c], 0, prevChainClearYaw[c], 0, chainClearYaw[c].length);
        }
        walk += (body.walk - walk) * 0.3f;

        Matrix4d world = toWorld(body);
        // the body as drawn, tilted (on a wall, under a roof): where its hips really are
        Matrix4d bodyM = tilted(world, body, skeleton.tiltCentre);
        tickBody = bodyM;
        tickWorld = world;
        tickTiltPitch = body.tiltPitch;
        tickTiltRoll = body.tiltRoll;
        tickGround = ground;
        tickScale = s;
        double stepDist = g.stepDistance() * s;
        boolean climbing = g.climbTilt() > 0 && (Math.abs(body.tiltPitch) >= Math.toRadians(g.climbTilt())
                || Math.abs(body.tiltRoll) >= Math.toRadians(g.climbTilt()));
        this.climbing = climbing;
        Gait gait = gait(body, s, g, stepDist, climbing);
        // where each foot should land: its rest spot under the body as it will be half a stance from now, so the
        // stance is centred on the rest spot (Raibert's foot placement); standing still, the rest spot itself
        Matrix4d ahead = new Matrix4d().translation(body.x + gait.vx * gait.lead, body.y, body.z + gait.vz * gait.lead)
                .rotateY(Math.toRadians(-(body.yaw + gait.yawRate * gait.lead))).scale(s);
        Vector3d[] targets = new Vector3d[legs.length]; // where a new step would go (the wall if one is in reach)
        Vector3d[] floorTargets = new Vector3d[legs.length];
        boolean[] floorFound = new boolean[legs.length]; // ground within reach under its spot (not just the body's height)
        Vector3d[] held = new Vector3d[legs.length]; // where the foot's present hold wants it, or null (wall lost)
        boolean[] onWall = new boolean[legs.length];
        for (int i = 0; i < legs.length; i++) {
            RigSkeleton.Leg leg = skeleton.legs[i];
            // on a body that bends (a following chain carries the leg), the rest spot turns with its segment
            Vector3d reachOver = lossReach(i, g.motion().lossSpread());
            Vector3d rest = bend(i).transformPosition(new Vector3d(leg.home().x + reachOver.x, 0, leg.home().z + reachOver.z));
            // turned with the body's tilt and laid flat: a body pitched and rolled over (180 and 180 after going over
            // a roof's edge, which is upright but facing back along its yaw) had its feet's spots worked out unturned,
            // in front of it and on the wrong sides, and its legs reached across under it
            if (body.tiltPitch != 0 || body.tiltRoll != 0) {
                org.joml.Vector3f c = skeleton.tiltCentre;
                Vector3d t = new Matrix4d().rotateX(-body.tiltPitch).rotateZ(body.tiltRoll)
                        .transformDirection(new Vector3d(rest.x - c.x, 0, rest.z - c.z));
                rest.set(c.x + t.x, 0, c.z + t.z);
            }
            Vector3d home = ahead.transformPosition(rest);
            double top = body.y + (leg.hip().y + g.reachUp()) * s;
            double bottom = body.y - g.reachDown() * s;
            double h = open(ground, home.x, home.z, top, bottom); // falling too: feet reach for the ground below
            if (Double.isNaN(h) || solidAt(ground, home.x, h + 0.05, home.z)) {
                // its rest spot is inside the rock (a cliff right ahead, a boulder beside it): it is drawn back
                // toward the body until it lies on open ground, not planted inside the cliff
                Vector3d centre = new Vector3d(body.x, home.y, body.z);
                for (double k = 0.95; k > 0.15; k -= 0.05) {
                    Vector3d p = new Vector3d(centre).lerp(home, k);
                    double hp = open(ground, p.x, p.z, top, bottom);
                    if (!Double.isNaN(hp)) {
                        home.x = p.x;
                        home.z = p.z;
                        h = hp;
                        break;
                    }
                }
            }
            home.y = Double.isNaN(h) ? body.y : h;
            floorFound[i] = !Double.isNaN(h);
            {
                // never right under its own hip: a foot drawn in that close (a narrow chasm, a pulled-back spot)
                // folds the leg shut, and a folded leg's knee swings wildly with every small move of the foot
                Vector3d hipW = bodyM.transformPosition(new Vector3d(leg.hip()));
                double least = MIN_SPREAD * (leg.l1() + leg.l2()) * s;
                Vector3d flat = new Vector3d(home.x - hipW.x, 0, home.z - hipW.z);
                double drop = hipW.y - home.y;
                double needFlat = Math.sqrt(Math.max(0, least * least - drop * drop));
                if (flat.length() < needFlat) {
                    if (flat.lengthSquared() < 1e-8) {
                        flat = world.transformDirection(new Vector3d(Math.signum(leg.home().x), 0, 0));
                        flat.y = 0;
                    }
                    flat.normalize(needFlat);
                    double hx = hipW.x + flat.x;
                    double hz = hipW.z + flat.z;
                    double h2 = open(ground, hx, hz, top, bottom);
                    if (!Double.isNaN(h2)) {
                        home.set(hx, h2, hz);
                    }
                }
            }
            // A foot's hold (wall or ground) is kept while it is planted and while it swings: it only changes when a
            // new step starts. Before, the hold was re-chosen every tick, so a foot at the edge of its reach flicked
            // between the wall and the floor, jumping metres in a tick, mid-step or planted. A foot on the wall also
            // keeps it a little past the reach that found it (hysteresis), so an uneven wall doesn't shake it off.
            Vector3d wallFoot = null;
            Vector3d into = null; // which way the wall lies from the foot, level
            float keep = legs[i].braced ? 1.3f : 1f;
            if (climbing && !body.airborne && body.hide <= 0 && body.sit <= 0) {
                wallFoot = climb(world, body, leg, skeleton.tiltCentre, ground, g, s * keep);
                into = belly(world, body);
                if (wallFoot != null) { // along the rock, feet land ahead too
                    wallFoot.add(gait.vx * gait.lead, gait.vy * gait.lead, gait.vz * gait.lead);
                } else if (into.y > 0.3 || into.y > -0.5 && Math.cos(body.tiltRoll) < 0) {
                    // under a ceiling with no rock in reach: the foot hangs, reaching for it, rather than dropping
                    // to the floor far below; and so on a wall rolled over (round a roof's edge), where the floor
                    // under it is no hold for a foot on its upturned side
                    Matrix4d tilt = tilted(world, body, skeleton.tiltCentre);
                    wallFoot = tilt.transformPosition(new Vector3d(leg.home().x, leg.hip().y, leg.home().z))
                            .add(new Vector3d(into).mul(0.6 * (leg.l1() + leg.l2()) * s));
                }
            } else if (leg.brace() && g.brace() > 0 && !body.airborne && body.hide <= 0 && body.sit <= 0) {
                wallFoot = brace(world, body, leg, ground, g, s, keep);
                into = new Vector3d(Math.signum(leg.home().x), 0, 0);
            }
            Vector3d toHip = wallFoot == null ? null
                    : bodyM.transformPosition(new Vector3d(leg.hip())).sub(wallFoot);
            double len = toHip == null ? 0 : toHip.length();
            if (len > 1e-6) {
                toHip.div(len);
            }
            if (len > 1e-6 && solidAt(ground, wallFoot.x + toHip.x * 0.05, wallFoot.y + toHip.y * 0.05,
                    wallFoot.z + toHip.z * 0.05)) {
                // a hold found inside the rock (a braced foot raised after its cast, a rough face), not just on its
                // face: back along the way to its hip until it is on the rock's face, in the open
                {
                    for (double k = 0.1; k < len; k += 0.1) {
                        Vector3d p = new Vector3d(wallFoot).fma(k, toHip);
                        if (!solidAt(ground, p.x, p.y, p.z)) {
                            wallFoot = p.fma(-0.05, toHip);
                            break;
                        }
                    }
                }
            }
            onWall[i] = wallFoot != null;
            if (wallFoot != null) { // a wall foot lifts off away from the rock (and a little up), not up along it
                if (into.y == 0 && into.lengthSquared() > 0 && !climbing) { // a braced leg's side, rig space
                    world.transformDirection(into);
                    into.y = 0;
                }
                into.normalize();
                // never folded shut against its hip (a wall close beside it in a narrow chasm): the hold slides along
                // the rock's face, away from the hip, until the leg is at least MIN_SPREAD of its length long
                Vector3d hipW = bodyM.transformPosition(new Vector3d(leg.hip()));
                double least = MIN_SPREAD * (leg.l1() + leg.l2()) * s;
                Vector3d off = new Vector3d(wallFoot).sub(hipW);
                if (off.length() < least) {
                    double depth = off.dot(into);
                    Vector3d planar = new Vector3d(off).fma(-depth, into);
                    if (planar.lengthSquared() < 1e-6) {
                        planar.set(0, 1, 0).fma(-into.y, into);
                    }
                    if (planar.lengthSquared() > 1e-6) {
                        planar.normalize(Math.sqrt(Math.max(0, least * least - depth * depth)));
                        Vector3d from = new Vector3d(hipW).fma(depth, into).add(planar).fma(-0.6 * s, into);
                        if (!solidAt(ground, from.x, from.y, from.z)) {
                            double hit = ground.ray(from.x, from.y, from.z, into.x, into.y, into.z, 1.5 * s);
                            if (!Double.isNaN(hit)) {
                                wallFoot = from.fma(hit, into);
                                targets[i] = wallFoot;
                            }
                        }
                    }
                }
                liftOff[i].set(into).negate();
                if (Math.abs(into.y) < 0.5) {
                    liftOff[i].add(0, 0.35, 0);
                }
                liftOff[i].normalize();
            } else {
                liftOff[i].set(0, 1, 0);
            }
            targets[i] = wallFoot != null ? wallFoot : home;
            floorTargets[i] = home;
            if (legLost(i)) { // a stump: tucked under its hip, a third of the way to where its foot was
                Vector3d hip = world.transformPosition(new Vector3d(leg.hip()));
                Vector3d tuck = world.transformPosition(new Vector3d(leg.foot())).sub(hip).mul(0.35).add(hip);
                tuck.y = Math.max(tuck.y, hip.y - 0.3 * (leg.l1() + leg.l2()) * s);
                onWall[i] = false;
                targets[i] = tuck;
                floorTargets[i] = tuck;
            }
        }
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            if (!l.placed || body.airborne) {
                l.braced = onWall[i];
            }
            // the target of the hold it has now: a wall foot whose wall is gone keeps where it is until it steps
            held[i] = l.braced ? (onWall[i] ? targets[i] : null) : floorTargets[i];
        }

        // the body itself jumped (spawned, teleported, a big fall caught up): its feet go with it at once
        boolean jumped = Double.isNaN(lastX) || Math.abs(body.x - lastX) > stepDist * 6
                || Math.abs(body.y - lastY2) > stepDist * 6 || Math.abs(body.z - lastZ) > stepDist * 6;
        lastX = body.x;
        lastY2 = body.y;
        lastZ = body.z;
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            Vector3d t = targets[i];
            // (not on every fall: a short drop off a ledge kept snapping every foot to the body and back)
            boolean far = horizontal(l.foot, t) > stepDist * 6 || Math.abs(l.foot.y - t.y) > stepDist * 6;
            if (!l.placed || far && (jumped || body.airborne && g.motion().fallReach() <= 0)) {
                l.braced = onWall[i];
                l.foot.set(t);
                l.prev.set(t);
                l.stepping = false;
                l.placed = true;
                l.cycle = cycleOf(i);
            } else if (far && !l.stepping && !legLost(i)) {
                // the body only turned onto a wall or over an edge, and its hold is now far off: the foot steps
                // there, not teleports (it jumped metres in a tick, up the cliff and back, at every floor-to-wall
                // and wall-to-top change), a slower step the further it goes
                step(i, t, onWall[i], g.stepTicks() * Math.min(2.5, Math.max(1, l.foot.distance(t) / (stepDist * 4))), true);
            }
        }
        seatFeet(body, ground, world, s);

        // a planted foot whose wall is gone steps to its new hold now
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            if (!body.airborne && !l.stepping && held[i] == null && !legLost(i)) {
                step(i, targets[i], onWall[i], g.stepTicks(), true);
            }
        }
        // a planted leg the body has carried into the rock (its knee swung into a stone as the body went on) steps to
        // a hold it reaches clear of it, if there is one
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            if (l.retry > 0) {
                l.retry--;
            } else if (!body.airborne && !l.stepping && l.placed && !legLost(i) && blocked(i, l.foot) > 0) {
                step(i, targets[i], onWall[i], g.stepTicks(), false);
            }
        }

        // feet mid-step move on; landing ones plant
        int active = -1;
        float least = 1;
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            if (!l.stepping) {
                continue;
            }
            if (held[i] != null) {
                // the landing spot is fixed at lift-off and only nudged after: the ground or wall found under a
                // moving target changes in jumps (a block edge, a ledge), and following it at once made the foot
                // leap mid-swing (Sumo Digital's Spyder: traces that differ between frames flick the feet)
                Vector3d aim = new Vector3d(held[i]).add(l.shift);
                if (l.shift.lengthSquared() > 1e-8) {
                    Vector3d n = l.shiftN;
                    Vector3d p = new Vector3d(aim).fma(l.shiftRise, n);
                    if (!solidAt(ground, p.x, p.y, p.z)) {
                        double d = ground.ray(p.x, p.y, p.z, -n.x, -n.y, -n.z, 2 * l.shiftRise);
                        if (!Double.isNaN(d)) {
                            aim = p.fma(-d, n);
                        }
                    }
                }
                Vector3d want = aim.sub(l.to);
                // as fast as the body carries it (walking, turning), plus a little: only the jumps are held back
                double most = 0.12 * stepDist + Math.sqrt(gait.vx * gait.vx + gait.vy * gait.vy + gait.vz * gait.vz)
                        + Math.abs(Math.toRadians(gait.yawRate)) * skeleton.legReach * s;
                if (want.length() > most) {
                    want.normalize(most);
                }
                l.to.add(want);
            }
            l.t += l.dt;
            if (l.t >= 1) {
                l.stepping = false;
                l.foot.set(l.to);
                thump += g.heavy() * 0.05f; // weight: the body sinks a little onto a heavy foot
                if (footfall != null) {
                    footfall.landed(i, l.foot.x, l.foot.y, l.foot.z);
                }
            } else {
                Vector3d hipNow = bodyM.transformPosition(new Vector3d(skeleton.legs[i].hip()));
                double reachAll = (skeleton.legs[i].l1() + skeleton.legs[i].l2()) * s;
                if (l.t <= l.dt + 1e-6) { // the step's first tick: how high its arc may go, once for the whole step
                    // and how high it must go: a swing whose leg would pass through a stone on its way (its foot
                    // brushing a block's top, its knee through the next one) lifts higher, the least that clears it
                    double over0 = l.over;
                    int bestHit = Integer.MAX_VALUE;
                    double bestOver = over0;
                    double bestK = 1;
                    for (double lift : SWING_LIFTS) {
                        l.over = over0 + lift * reachAll;
                        l.arcK = 1;
                        for (float st = 0.1f; st < 0.95f; st += 0.1f) {
                            l.arcK = Math.min(l.arcK, arcRoom(l, st, g.stepHeight() * s + l.over, hipNow, MIN_SWING * reachAll));
                        }
                        int hit = 0;
                        float save = l.t;
                        for (float st : SWING_CHECKS) {
                            l.t = st;
                            hit += blocked(i, position(l, 0, g.stepHeight() * s + l.over));
                        }
                        l.t = save;
                        if (hit < bestHit) {
                            bestHit = hit;
                            bestOver = l.over;
                            bestK = l.arcK;
                        }
                        if (hit == 0) {
                            break;
                        }
                    }
                    // a higher swing in the same time whipped the foot and its knee: it takes longer, as a leg
                    // lifted over a stone does
                    if (bestOver > over0 + 1e-9) {
                        l.dt /= (float) (1 + SWING_SLOW * (bestOver - over0) / reachAll);
                    }
                    l.over = bestOver;
                    l.arcK = bestK;
                }
                l.foot.set(position(l, 0, g.stepHeight() * s + l.over));
                active = skeleton.legs[i].group();
                least = Math.min(least, l.t);
            }
        }

        // in the air no new steps start, but those under way go on (they froze before, and drawn frames, which ran
        // a tick ahead of the step, rocked the foot back and forth every tick of a fall)
        tuck(targets);
        if (body.airborne) {
            airTicks++;
            double drop = Double.isNaN(fallY) ? 0 : body.y - fallY;
            fallSpeed = Math.max(fallSpeed, -drop);
            fallY = body.y;
            fallen -= drop;
            // a drop the legs can step down (a ledge a little lower) is walked, not fallen: its feet let go only once
            // it has dropped further than they reach down
            hung |= body.leap || fallen > g.reachDown() * s;
            if (hung) {
                hang(body, world, g, floorTargets, floorFound, drop);
            }
            settleBody(body, world, g);
            standOff(body, ground, g);
            keepClear(body, ground);
            chains(body);
            follow(body);
            collide(body, ground);
            return;
        }
        if (airTicks > 0) {
            land(body, targets, onWall, g);
        }

        if (gait.moving) {
            // walking: one cycle for all legs, driven by the distance covered (Rosen, GDC 2014), so the feet never
            // slide and always lift in the same order; each leg lifts once a cycle, when the cycle passes its phase
            for (int i = 0; i < legs.length; i++) {
                LegState l = legs[i];
                int c = cycleOf(i);
                if (l.stepping || legLost(i)) {
                    l.cycle = c;
                    continue;
                }
                boolean due = c != l.cycle;
                boolean far = need(i, targets[i], stepDist) > 2.5; // knocked well out of place: catch up now
                if (due && !far && waitsForNeighbour(i, targets[i], stepDist, g.motion().neighbourWait())) {
                    continue; // its turn, but a neighbour is in the air: it lifts once that one is down
                }
                if (due || far) {
                    l.cycle = c;
                    if (need(i, targets[i], stepDist) > 0.08) {
                        // a step longer than the stride (catching up after a ledge, a turn, a new wall) takes longer
                        // in proportion, up to twice: in the usual swing time a foot crossing three strides leapt
                        double span = l.foot.distance(targets[i]) / Math.max(1e-3, gait.stride);
                        step(i, targets[i], onWall[i], gait.swingTicks * Math.max(1, Math.min(2, span)), false);
                    }
                }
            }
        } else if (active < 0 || least >= g.overlap()) {
            // standing: feet left out of place shuffle back, a group at a time, the one that lags most first
            double best = 0;
            int bestGroup = -1;
            for (int i = 0; i < legs.length; i++) {
                double need = need(i, targets[i], stepDist);
                int grp = skeleton.legs[i].group();
                if (grp == active || legLost(i)) {
                    continue;
                }
                double score = need + (grp == lastGroup ? -0.25 : 0);
                if (need > 1 && (bestGroup < 0 || score > best)) {
                    best = score;
                    bestGroup = grp;
                }
            }
            if (bestGroup >= 0) {
                lastGroup = bestGroup;
                for (int i = 0; i < legs.length; i++) {
                    if (skeleton.legs[i].group() == bestGroup && !legLost(i) && need(i, targets[i], stepDist) > 0.35) {
                        double d = horizontal(legs[i].foot, targets[i]);
                        step(i, targets[i], onWall[i], g.stepTicks() * Math.min(1.5, Math.max(0.5, d / stepDist)), false);
                    }
                }
            }
            for (int i = 0; i < legs.length; i++) {
                legs[i].cycle = cycleOf(i);
            }
        }
        tuck(targets);
        climbSurge(body, g);
        settleBody(body, world, g);
        standOff(body, ground, g);
        keepClear(body, ground);
        chains(body);
        follow(body);
        collide(body, ground);
    }

    /** The most a foot moves a tick toward where it hangs in a fall, a share of the way. */
    private static final double HANG_EASE = 0.2;
    /** Rising in a leap, how far its feet reach down, a share of {@code fall_reach}. */
    private static final float LEAP_TUCK = 0.45f;
    /** Landing steps take this share of a stand step's time: the legs are already reaching for the ground. */
    private static final double LAND_STEP = 0.6;

    /**
     * Falling ({@code fall_reach} over 0): the feet let go of where they stood and reach down under their hips, spread
     * a little, so the body meets the ground on its legs rather than with its feet still back on the ledge it left. A
     * foot whose ground comes up within that reach stops on it.
     */
    private void hang(Body body, Matrix4d world, RigDef.Gait g, Vector3d[] floor, boolean[] found, double drop) {
        float reach = g.motion().fallReach();
        if (reach <= 0) {
            return;
        }
        if (body.leap && drop > 0) {
            reach *= LEAP_TUCK; // rising in a leap, its legs drawn up under it; they reach down as it comes down
        }
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            if (legLost(i)) {
                continue;
            }
            l.stepping = false; // a step under way when it fell is given up: that foot reaches down with the rest
            RigSkeleton.Leg leg = skeleton.legs[i];
            Vector3d hang = world.transformPosition(new Vector3d(leg.home().x, leg.hip().y - reach * (leg.l1() + leg.l2()),
                    leg.home().z));
            if (floor[i] != null) { // over its spot as the ground search found it: drawn in from a cliff beside it
                hang.x = floor[i].x;
                hang.z = floor[i].z;
            }
            // ledges of a cliff it falls past too: its feet scrape down them rather than through them
            boolean under = found[i];
            if (under && hang.y < floor[i].y) {
                hang.y = floor[i].y; // the ground came up to meet it: the foot stands on it, not in it
            }
            l.prev.set(l.foot);
            l.foot.y += drop; // falling with the body, and easing to where it hangs from it
            l.foot.lerp(hang, HANG_EASE);
            if (under && l.foot.y < floor[i].y) {
                l.foot.y = floor[i].y;
            }
            l.braced = false;
        }
    }

    /**
     * The first tick back on the ground after a fall: every free foot steps at once to its spot (a short step, the
     * legs were reaching for it), and with {@code land_give} the body keeps some of its fall at the hips and springs
     * back up, the weight landing on bent legs.
     */
    private void land(Body body, Vector3d[] targets, boolean[] onWall, RigDef.Gait g) {
        double speed = fallSpeed;
        boolean fell = hung;
        airTicks = 0;
        fallSpeed = 0;
        fallen = 0;
        hung = false;
        fallY = Double.NaN;
        if (g.motion().fallReach() <= 0 || !fell) {
            return;
        }
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            if (!legLost(i) && !l.stepping) {
                step(i, targets[i], onWall[i], g.stepTicks() * LAND_STEP, true);
            }
        }
        float give = g.motion().landGive();
        if (give > 0 && body.scale > 0) {
            // blocks a tick to rig blocks a second (lift is in rig blocks), counted up to a block a tick
            liftSpring.kick((float) (-Math.min(speed, 1) * 20 * give / body.scale));
        }
    }

    /**
     * Climbing, the body's weight on its grips: while more of its feet than usual are off the rock it sags back down
     * its wall, and once they grip it pulls itself up past where it was and settles (a spring a little under critical
     * damping). On the ground or with {@code climb_surge} 0 it eases back to none.
     */
    private void climbSurge(Body body, RigDef.Gait g) {
        float amount = g.motion().climbSurge();
        float want = 0;
        if (climbing && amount > 0) {
            float air = 0;
            int n = 0;
            for (int i = 0; i < legs.length; i++) {
                if (legLost(i)) {
                    continue;
                }
                n++;
                if (legs[i].stepping) {
                    air += (float) Math.sin(Math.PI * Math.max(0, Math.min(1, legs[i].t)));
                }
            }
            float share = n == 0 ? 0 : air / n;
            airShare = Float.isNaN(airShare) ? share : airShare + (share - airShare) * SURGE_MEAN;
            // at most SURGE_MOST off the average: getting onto the wall, half its feet lift to find holds at once,
            // and the body sagged a block
            want = -amount * clamp(share - airShare, SURGE_MOST);
        } else {
            airShare = Float.NaN;
        }
        surge = surgeSpring.tick(want);
        surgeDir.set(0, 0, 1).rotateZ(body.tiltRoll).rotateX(-body.tiltPitch);
    }

    /** How fast the average share of legs in the air follows the share now, a tick. */
    private static final float SURGE_MEAN = 0.05f;
    /** The most the share of legs in the air counts above or below its average. */
    private static final float SURGE_MOST = 0.12f;

    /** Lost legs' stumps ease to their tucked spot and never step. */
    private void tuck(Vector3d[] targets) {
        for (int i = 0; i < legs.length; i++) {
            if (legLost(i)) {
                LegState l = legs[i];
                l.stepping = false;
                l.braced = false;
                l.prev.set(l.foot);
                l.foot.lerp(targets[i], 0.3);
            }
        }
    }

    /**
     * A braced leg's foot on the wall beside it, or null when no wall is in reach: from the hip straight out to its side
     * (the way its rest foot lies from the body's middle) up to {@code brace} blocks, planted {@code brace_rise} of that
     * distance above the hip, and as far along as its rest foot (plus the step's lead), so the leg spans the gap.
     */
    private static Vector3d brace(Matrix4d world, Body body, RigSkeleton.Leg leg, Ground ground, RigDef.Gait g, float s,
            float keep) {
        Vector3d hip = world.transformPosition(new Vector3d(leg.hip()));
        hip.add(body.vx * g.lead(), 0, body.vz * g.lead());
        double side = Math.signum(leg.home().x);
        if (side == 0) {
            return null;
        }
        Vector3d out = world.transformDirection(new Vector3d(side, 0, 0)).normalize();
        Vector3d along = world.transformPosition(new Vector3d(leg.hip().x, leg.hip().y, leg.home().z)).sub(
                world.transformPosition(new Vector3d(leg.hip())));
        hip.add(along);
        double d = ground.wall(hip.x, hip.y, hip.z, out.x, out.z, g.brace() * s * keep);
        if (Double.isNaN(d) || d < 0.3 * s) {
            return null;
        }
        return new Vector3d(hip.x + out.x * d, hip.y + d * g.braceRise(), hip.z + out.z * d);
    }

    /**
     * A leg's foot on the wall the body is climbing, or null when none is in reach. Which wall is from the body's tilt
     * ({@link RigHost#rigTilt}): pitched nose up it climbs head first and the wall is ahead; nose down it goes head first down a cliff and the wall is behind; rolled it crawls sideways and the wall is
     * where its belly faces: positive roll lifts its +x side over, so the belly faces +x (its left), negative faces -x. The hip is turned with the tilt, then
     * cast straight at the wall, up to its own height (and, sideways, across the body) plus the gait's {@code brace}
     * reach. The foot plants where its rest foot would lie along the body, so the legs keep their spread.
     */
    static Vector3d climb(Matrix4d world, Body body, RigSkeleton.Leg leg, org.joml.Vector3f c, Ground ground,
            RigDef.Gait g, float s) {
        Matrix4d up = tilted(world, body, c);
        RigDef.Motion m = g.motion();
        // cast from where the rest foot lies in the tilted body (out to the side as on the ground, at hip height
        // off the body's plane), not from the hip: a foot straight under the hip put the leg along its knee's pole
        // and the knee flipped from side to side (Spyder and PhilS94's spider anchor feet in the body's frame too)
        Vector3d hip = up.transformPosition(new Vector3d(leg.home().x * m.wallSplay(), leg.hip().y * m.wallHip(), c.z + (leg.home().z - c.z) * m.wallFan()));
        Vector3d dir = belly(world, body);
        boolean sideways = Math.abs(dir.x * world.m00() + dir.z * world.m02()) > 0.7 * Math.sqrt(world.m00() * world.m00() + world.m02() * world.m02());
        double reach = (Math.abs(leg.hip().y) + (sideways ? 2 * Math.abs(leg.home().x) : 0) + Math.max(g.brace(), 1)) * s;
        // where the cast starts is in the rock already (the body close to a rough wall, a boulder in the way): it
        // starts further back, from the open air, so the foot lands on the rock's face, not inside the rock
        double back = 0;
        while (back < reach && solidAt(ground, hip.x - dir.x * back, hip.y - dir.y * back, hip.z - dir.z * back)) {
            back += 0.25;
        }
        if (back >= reach) {
            return null;
        }
        double d = ground.ray(hip.x - dir.x * back, hip.y - dir.y * back, hip.z - dir.z * back, dir.x, dir.y, dir.z,
                reach + back);
        if (Double.isNaN(d)) {
            // past the rock's end (the top of a wall, a slab's edge): the foot reaches round the edge for the rock's
            // other face, cast back toward the body's middle from where the first cast ran out, as a limb pulls
            // itself up round a ledge (Spyder wraps a step onto both surfaces), instead of hanging in the air
            Vector3d end = new Vector3d(hip).fma(reach * WRAP_DEPTH, dir);
            Vector3d mid = up.transformPosition(new Vector3d(c.x, c.y, c.z));
            Vector3d along = up.transformDirection(new Vector3d(0, 0, 1)).normalize();
            double side = new Vector3d(end).sub(mid).dot(along);
            if (dir.y < -0.5 || Math.abs(side) < 1e-3 || solidAt(ground, end.x, end.y, end.z)) {
                // (standing on top, belly down, a foot past the edge steps down to the ground instead)
                return null;
            }
            Vector3d back2 = new Vector3d(along).mul(-Math.signum(side));
            // only a foot just past the edge reaches round it: from further out every foot found the same face at
            // the same place, and the legs bunched and crossed
            double w = ground.ray(end.x, end.y, end.z, back2.x, back2.y, back2.z,
                    Math.min(Math.abs(side), WRAP_REACH * (leg.l1() + leg.l2()) * s));
            if (Double.isNaN(w)) {
                return null;
            }
            return new Vector3d(end).fma(w, back2);
        }
        d -= back;
        return new Vector3d(hip.x + dir.x * d, hip.y + dir.y * d, hip.z + dir.z * d);
    }

    /** How deep past the hip (a share of its cast) a foot reaching round an edge looks for the rock's other face. */
    private static final double WRAP_DEPTH = 0.5;
    /** How far round an edge (a share of the leg's length) a foot reaches for the rock's other face. */
    private static final double WRAP_REACH = 0.6;

    /** Whether a point is inside a solid block ({@link Ground#solid}). */
    static boolean solidAt(Ground ground, double x, double y, double z) {
        return ground.solid(x, y, z);
    }

    /**
     * The highest ground in the span with open air on it: a surface under rock (inside a cliff, under an overhang) is
     * passed over for the next one down with air above it. NaN when there is none.
     */
    static double open(Ground ground, double x, double z, double top, double bottom) {
        double t = top;
        for (int n = 0; n < 8; n++) {
            double h = ground.height(x, z, t, bottom);
            if (Double.isNaN(h) || !solidAt(ground, x, h + 0.05, z)) {
                return h;
            }
            // buried: down through the rock to the next air, then the ground under that
            double y = h;
            while (y > bottom && solidAt(ground, x, y + 0.05, z)) {
                y -= 1;
            }
            if (y <= bottom) {
                return Double.NaN;
            }
            t = y;
        }
        return Double.NaN;
    }

    /** Rig space to world with the body's tilt, about the tilt centre {@code c}, as RigPose draws it. */
    static Matrix4d tilted(Matrix4d world, Body body, org.joml.Vector3f c) {
        return new Matrix4d(world).translate(c.x, c.y, c.z).rotateX(-body.tiltPitch).rotateZ(body.tiltRoll)
                .translate(-c.x, -c.y, -c.z);
    }

    /**
     * Which way its belly faces, world, unit: down on level ground, at the wall it climbs (ahead nose up, behind nose
     * down, to the side rolled), up hanging under a ceiling, and anything between on a slope or a twisted wall. Its
     * feet hold the rock that way.
     */
    static Vector3d belly(Matrix4d world, Body body) {
        Vector3d d = new Matrix4d(world).rotateX(-body.tiltPitch).rotateZ(body.tiltRoll)
                .transformDirection(new Vector3d(0, -1, 0));
        // within 30 degrees of a wall (pitched or rolled 60 or more) the cast stays level, as it always has: a body
        // rearing up a wall holds the wall, not the floor a little below its feet
        if (Math.abs(d.y) < 0.5) {
            d.y = 0;
        }
        return d.normalize();
    }

    /** Whether the body is pitched or rolled far enough that its legs hold the wall it climbs (the gait's climb_tilt). */
    private boolean climbing;

    /** How many legs are on the walls now. */
    public int braced() {
        int n = 0;
        for (LegState l : legs) {
            n += l.braced ? 1 : 0;
        }
        return n;
    }

    /**
     * While it sits (or gets up), where each foot rests: out and forward of where it stands by the seat's
     * {@code feet}, on the highest ground from a little over the seat down to {@code reach} under it.
     */
    private void seatFeet(Body body, Ground ground, Matrix4d world, float s) {
        boolean sitting = body.sit > 0 && skeleton.def.seat().isPresent();
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            l.seated = sitting;
            if (!sitting) {
                continue;
            }
            RigSkeleton.Leg leg = skeleton.legs[i];
            float out = Math.signum(leg.home().x) * skeleton.seatFeet.x;
            Vector3d p = world.transformPosition(new Vector3d(leg.home().x + out, 0, leg.home().z + skeleton.seatFeet.z));
            double h = ground.height(p.x, p.z, body.y + 0.25 * s, body.y - skeleton.seatReach * s);
            p.y = Double.isNaN(h) ? body.y : h;
            l.seat.set(p);
        }
    }

    /** How overdue a foot is for a step: distance to its spot over the step distance (lower bar while standing). */
    private double need(int i, Vector3d target, double stepDist) {
        LegState l = legs[i];
        if (l.stepping) {
            return 0;
        }
        double d = Math.max(horizontal(l.foot, target), Math.abs(l.foot.y - target.y) * 0.75);
        double bar = stillTicks > 10 ? stepDist * 0.25 : stepDist;
        return d / bar;
    }

    private Matrix4d tickBody;
    private Ground tickGround;
    private float tickScale = 1;
    private final Ik.Result probe = new Ik.Result();

    /**
     * How much of leg {@code i} would be inside the rock with its foot at {@code foot}: the leg solved as it is drawn
     * (two bones, the knee toward its pole) and points along it tested, about every half block, the thigh from a fifth
     * of the way out and the shin down to a third of a block (a scale) above the foot, which rests on the rock's face.
     * 0 is clear. A few dozen block lookups, so it is asked when a step is planned, not for every drawn frame.
     */
    public int blocked(int i, Vector3d foot) {
        RigSkeleton.Leg leg = skeleton.legs[i];
        float s = tickScale;
        Matrix4d m = drawnHip(i);
        Vector3d hipD = m.transformPosition(new Vector3d(leg.hip()));
        Vector3d poleD = m.transformDirection(new Vector3d(leg.pole()));
        Vector3f hip = new Vector3f((float) hipD.x, (float) hipD.y, (float) hipD.z);
        Vector3f target = new Vector3f((float) foot.x, (float) foot.y, (float) foot.z);
        Ik.solve(hip, target, leg.l1() * s, leg.l2() * s, new Vector3f((float) poleD.x, (float) poleD.y, (float) poleD.z),
                leg.hip(), leg.knee(), leg.foot(), leg.pole(), probe);
        int n = 0;
        Vector3f k = probe.knee;
        Vector3f f = probe.foot;
        int a = Math.max(2, (int) Math.ceil(leg.l1() * s / 0.5));
        for (int j = 1; j <= a; j++) {
            double t = 0.2 + 0.8 * j / a;
            if (solidAt(tickGround, hip.x + (k.x - hip.x) * t, hip.y + (k.y - hip.y) * t, hip.z + (k.z - hip.z) * t)) {
                n++;
            }
        }
        double shin = k.distance(f);
        double keep = shin < 1e-6 ? 0 : Math.max(0, 1 - 0.35 * s / shin);
        int b = Math.max(2, (int) Math.ceil(shin * keep / 0.5));
        for (int j = 1; j <= b; j++) {
            double t = keep * j / b;
            if (solidAt(tickGround, k.x + (f.x - k.x) * t, k.y + (f.y - k.y) * t, k.z + (f.z - k.z) * t)) {
                n++;
            }
        }
        return n;
    }

    private Matrix4d tickWorld;

    /**
     * Leg {@code i}'s hip frame as the pose will draw it: the body lifted, held off its wall, pitched and rolled on its
     * springs as well as tilted, and carried by the chain joint it hangs from. (The tilted body alone put a back leg's
     * hip a block or more from where it was drawn, over a bump or round a bend, and its leg was judged clear when not.)
     */
    private Matrix4d drawnHip(int i) {
        org.joml.Vector3f c = skeleton.tiltCentre;
        return new Matrix4d(tickWorld)
                .translate(standoffDir.x * standoff + shiftX + surgeDir.x * surge, lift + standoffDir.y * standoff
                        + surgeDir.y * surge, standoffDir.z * standoff + surgeDir.z * surge)
                .translate(c.x, c.y, c.z).rotateX(-pitch - tickTiltPitch).rotateZ(roll + tickTiltRoll)
                .translate(-c.x, -c.y, -c.z).mul(bend(i));
    }

    private float tickTiltPitch;
    private float tickTiltRoll;

    /** Rings of other holds tried round a blocked one, as shares of the leg's length, and how many spots on each. */
    private static final double[] HOLD_RINGS = {0.1, 0.2, 0.32, 0.45};
    private static final int HOLD_SPOTS = 8;
    /** Extra heights a swing may lift to (shares of the leg's length) to carry its leg over a stone in its way. */
    private static final double[] SWING_LIFTS = {0, 0.1, 0.2, 0.35};
    /** How much longer a swing lifted over a stone takes, per share of the leg's length it lifts. */
    private static final double SWING_SLOW = 3;
    /** Where along a swing its leg is checked for rock. */
    private static final float[] SWING_CHECKS = {0.25f, 0.5f, 0.75f};
    /** How near another foot (a share of the leg's length) a moved hold may be. */
    private static final double HOLD_APART = 0.2;
    /** Ticks a leg with no clear hold waits, bracing where it is, before it looks again. */
    private static final int HOLD_RETRY = 4;

    /**
     * Starts leg {@code i}'s step to {@code target}, or to the nearest hold round it that the leg reaches without going
     * through rock (its foot on the face of a stone it could not reach past, among single-block noise, put it through
     * the stone). With no clear hold in reach the foot stays where it is, if that is clear and in reach, bracing the body
     * as it goes on (a leg left behind on a climb pushes, it doesn't need a new hold yet), and looks again shortly;
     * otherwise it steps to the hold that goes least through the rock. {@code must}: the step can't wait (the old hold
     * is gone, or left far behind), so it never stays.
     */
    private void step(int i, Vector3d target, boolean wall, double ticks, boolean must) {
        LegState l = legs[i];
        if (!must && l.retry > 0) {
            return;
        }
        Vector3d to = target;
        if (tickBody != null && blocked(i, target) > 0) {
            RigSkeleton.Leg leg = skeleton.legs[i];
            double reach = (leg.l1() + leg.l2()) * tickScale;
            Vector3d hip = drawnHip(i).transformPosition(new Vector3d(leg.hip()));
            Vector3d n = wall ? new Vector3d(liftOff[i]) : new Vector3d(0, 1, 0);
            if (n.lengthSquared() < 1e-6) {
                n.set(0, 1, 0);
            }
            n.normalize();
            Vector3d u = new Vector3d(Math.abs(n.y) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(1, 0, 0));
            u.fma(-u.dot(n), n).normalize();
            Vector3d v = new Vector3d(n).cross(u);
            Vector3d best = null;
            int bestN = blocked(i, target);
            double bestD = 0;
            Vector3d clear = null;
            double clearRoom = 0;
            double rise = 0.5 * reach;
            for (double ring : HOLD_RINGS) {
                double r = ring * reach;
                for (int k = 0; k < HOLD_SPOTS; k++) {
                    double a = 2 * Math.PI * (k + (ring == HOLD_RINGS[1] || ring == HOLD_RINGS[3] ? 0.5 : 0)) / HOLD_SPOTS;
                    Vector3d p = new Vector3d(target).fma(r * Math.cos(a), u).fma(r * Math.sin(a), v).fma(rise, n);
                    if (solidAt(tickGround, p.x, p.y, p.z)) {
                        continue;
                    }
                    double d = tickGround.ray(p.x, p.y, p.z, -n.x, -n.y, -n.z, 2 * rise);
                    if (Double.isNaN(d)) {
                        continue;
                    }
                    Vector3d c = p.fma(-d, n);
                    if (c.distance(hip) > reach * 0.98) {
                        continue;
                    }
                    // never across under the body, nor onto another foot: a hold moved sideways put legs through
                    // each other
                    Vector3d sideW = tickBody.transformDirection(new Vector3d(1, 0, 0));
                    Vector3d mid = tickBody.transformPosition(new Vector3d(0, leg.hip().y, leg.hip().z));
                    if (new Vector3d(c).sub(mid).dot(sideW) * Math.signum(leg.home().x) < 0) {
                        continue;
                    }
                    double room = Double.MAX_VALUE;
                    for (int j = 0; j < legs.length; j++) {
                        if (j != i && !legLost(j)) {
                            room = Math.min(room, c.distance(legs[j].stepping ? legs[j].to : legs[j].foot));
                        }
                    }
                    if (room < HOLD_APART * reach) {
                        continue;
                    }
                    int b = blocked(i, c);
                    if (b == 0) {
                        if (room > clearRoom) {
                            clear = c;
                            clearRoom = room;
                        }
                    } else if (b < bestN) {
                        best = c;
                        bestN = b;
                    }
                }
                if (clear != null) {
                    break;
                }
            }
            if (clear != null) {
                to = clear;
            } else {
                l.retry = HOLD_RETRY;
                if (!must && l.placed && l.foot.distance(hip) < reach * 0.98 && blocked(i, l.foot) == 0) {
                    return; // stays, bracing
                }
                if (best != null) {
                    to = best;
                }
            }
        }
        l.braced = wall;
        l.shift.set(to).sub(target);
        if (to != target) {
            // only across the face: the target's height changes as it moves (a step, a stone), and the moved hold is
            // found on the rock again each tick from there, not kept a fixed height off it in the air
            Vector3d n = wall ? new Vector3d(liftOff[i]) : new Vector3d(0, 1, 0);
            if (n.lengthSquared() < 1e-6) {
                n.set(0, 1, 0);
            }
            n.normalize();
            l.shift.fma(-l.shift.dot(n), n);
            l.shiftN.set(n);
            l.shiftRise = 0.5 * (skeleton.legs[i].l1() + skeleton.legs[i].l2()) * tickScale;
        }
        start(l, to, ticks);
    }

    private void start(LegState l, Vector3d target, double ticks) {
        for (int i = 0; i < legs.length; i++) {
            if (legs[i] == l) {
                Vector3d next = l.braced ? new Vector3d(liftOff[i]) : new Vector3d(0, 1, 0);
                // from one surface to another (the floor to a wall, a wall to the top of it, round an edge): it lifts
                // away from both (their normals' middle) and higher the further it goes, so the foot's path bends
                // round the edge like a real limb reaching over it (Sumo Digital's Spyder warps each step onto both
                // surfaces), instead of cutting straight through the rock of the corner
                double turn = l.lift.dot(next);
                l.over = 0;
                if (l.placed && turn < 0.8) {
                    Vector3d mid = new Vector3d(l.lift).add(next);
                    if (mid.lengthSquared() > 1e-4) {
                        next = mid.normalize();
                    }
                    l.over = 0.35 * l.foot.distance(target) * Math.min(1, (0.8 - turn) / 0.8 + 0.25);
                }
                l.lift.set(next);
            }
        }
        l.from.set(l.foot);
        l.to.set(target);
        l.dt = (float) (1.0 / Math.max(2, ticks));
        l.t = 0;
        l.stepping = true;
    }

    /**
     * Whether leg {@code i} holds its step back because the leg in front of or behind it on the same side is in the air
     * (Cymaera's spider: a leg can't lift while its neighbour is lifted, so neighbouring feet never swing through each
     * other), unless it has fallen {@code most} steps behind (0: never waits).
     */
    private boolean waitsForNeighbour(int i, Vector3d target, double stepDist, float most) {
        if (most <= 0 || need(i, target, stepDist) > most) {
            return false;
        }
        if (neighbours == null) {
            neighbours = neighbours(skeleton.legs);
        }
        for (int j : neighbours[i]) {
            if (j >= 0 && legs[j].stepping && !legLost(j)) {
                return true;
            }
        }
        return false;
    }

    private int[][] neighbours;

    /** Per leg, the nearest leg in front of it and behind it on the same side (by rest spot), -1 where none. */
    static int[][] neighbours(RigSkeleton.Leg[] ls) {
        int[][] out = new int[ls.length][];
        for (int i = 0; i < ls.length; i++) {
            int ahead = -1;
            int behind = -1;
            float x = ls[i].home().x;
            float z = ls[i].home().z;
            for (int j = 0; j < ls.length; j++) {
                float xj = ls[j].home().x;
                if (j == i || Math.abs(x) < 0.01f || Math.abs(xj) < 0.01f || Math.signum(xj) != Math.signum(x)) {
                    continue;
                }
                float zj = ls[j].home().z;
                if (zj > z && (ahead < 0 || zj < ls[ahead].home().z)) {
                    ahead = j;
                } else if (zj < z && (behind < 0 || zj > ls[behind].home().z)) {
                    behind = j;
                }
            }
            out[i] = new int[] {ahead, behind};
        }
        return out;
    }

    /** Which turn of the gait cycle leg {@code i} is in (it lifts when this changes). */
    private int cycleOf(int i) {
        return (int) Math.floor(phase - skeleton.legs[i].phase());
    }

    /** This tick's gait: the body's smoothed motion, how far the cycle moved, and how long a swing takes. */
    private record Gait(double vx, double vy, double vz, float yawRate, boolean moving, double lead, double swingTicks,
            double stride) {}

    /**
     * Advances the gait cycle. The body's speed is smoothed first ({@link SecondOrder}): on the client the mob moves in
     * uneven hops between the server's updates, and feet stepping on that noise is what made big creatures look wrong.
     * The cycle moves by the distance covered, the feet's own speed when turning on the spot, over the stride; the
     * stride is the step distance over the duty (so a standing foot travels one step distance under the body),
     * lengthened when fast so a swing never takes under half {@code step_ticks}.
     */
    private Gait gait(Body body, float s, RigDef.Gait g, double stepDist, boolean climbing) {
        if (Float.isNaN(gaitYaw)) {
            gaitYaw = body.yaw;
        }
        if (Double.isNaN(gaitY)) {
            gaitY = body.y;
        }
        // climbing, going up or down the wall is walking too (on the ground, height changes are the terrain's)
        double vy = velY.tick(climbing ? (float) (body.y - gaitY) : 0);
        gaitY = body.y;
        float dyaw = wrap(body.yaw - gaitYaw);
        gaitYaw = body.yaw;
        double vx = velX.tick((float) body.vx);
        double vz = velZ.tick((float) body.vz);
        float yawRate = turnRate.tick(dyaw);
        double speed = Math.sqrt(vx * vx + vz * vz);
        double feet = Math.abs(Math.toRadians(yawRate)) * skeleton.legReach * s; // how fast the outer feet swing round
        double eff = Math.sqrt(speed * speed + feet * feet + vy * vy);
        float duty = skeleton.duty;
        float swing = 1 - duty;
        double minSwing = Math.max(2, g.stepTicks() * 0.5);
        double maxSwing = Math.max(minSwing, g.stepTicks() * 1.5);
        boolean moving = eff > 0.004 * s && !body.airborne;
        stillTicks = moving ? 0 : stillTicks + 1;
        if (!moving) {
            return new Gait(vx, vy, vz, yawRate, false, 0, g.stepTicks(), stepDist);
        }
        double stride = Math.max(stepDist / duty, eff * minSwing / swing);
        phase += eff / stride;
        double cycleTicks = stride / eff;
        double swingTicks = Math.max(2, Math.min(maxSwing, swing * cycleTicks * 0.9));
        double stance = cycleTicks - swingTicks;
        return new Gait(vx, vy, vz, yawRate, true, stance * 0.5, swingTicks, stride);
    }

    private static double horizontal(Vector3d a, Vector3d b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * A stepping foot part way. It lifts before it swings and swings before it plants (the across-the-ground part is
     * eased over the middle 80% of the step), so toes clear the ground and ledges instead of scraping through them; going
     * up it rises to the new height in the first half, going down it keeps its height until the second half; and an arc
     * of {@code height} on top, higher when climbing.
     */
    private static Vector3d position(LegState l, float extra, double height) {
        Vector3d p = base(l, extra);
        return p.fma(l.arcK, arc(l, extra, height));
    }

    /** The step's path without its arc. */
    private static Vector3d base(LegState l, float extra) {
        float t = Math.min(1, l.t + extra);
        double e = smooth((t - 0.1) / 0.8);
        Vector3d p = new Vector3d(l.from).lerp(l.to, e);
        double rise = l.to.y - l.from.y;
        boolean level = l.lift.y > 0.99; // off the ground; on a wall the foot goes up or down it with the step
        if (level) { // up a ledge early in the step, down one late, and higher over it
            p.y = l.from.y + rise * (rise > 0 ? smooth(t * 2) : smooth(t * 2 - 1));
        }
        return p;
    }

    /** The arc lifting the foot off its path, at full height. */
    private static Vector3d arc(LegState l, float extra, double height) {
        float t = Math.min(1, l.t + extra);
        double rise = l.to.y - l.from.y;
        boolean level = l.lift.y > 0.99;
        // sin squared, not sin: the foot leaves and meets its hold with no speed (sin started and stopped it at full
        // speed, a jolt every lift-off and landing)
        double a = Math.sin(Math.PI * t);
        return new Vector3d(l.lift).mul(a * a * (height + (level ? Math.abs(rise) * 0.35 : 0)));
    }

    /**
     * How much of its arc a step at {@code t} has room for. A foot lifting off a wall lifts toward the body; in a
     * narrow chasm that folded the leg shut against its hip, and a folded leg's knee swings wildly for the least move
     * of its foot. So the arc is lowered where it would bring the foot nearer the hip than {@code nearest}; the lowest
     * share along the step is used for all of it (cut tick by tick, the arc kinked where the cut began).
     */
    private static double arcRoom(LegState l, float t, double height, Vector3d hip, double nearest) {
        float save = l.t;
        l.t = t;
        Vector3d q = base(l, 0).sub(hip);
        Vector3d up = arc(l, 0, height);
        l.t = save;
        double a2 = up.lengthSquared();
        if (a2 < 1e-12 || new Vector3d(q).add(up).length() >= nearest) {
            return 1;
        }
        double b = q.dot(up);
        double c = q.lengthSquared() - nearest * nearest;
        if (c <= 0) {
            return 0;
        }
        double disc = b * b - a2 * c;
        return disc < 0 ? 1 : Math.max(0, Math.min(1, (-b - Math.sqrt(disc)) / a2));
    }

    private static double smooth(double x) {
        double c = Math.max(0, Math.min(1, x));
        return c * c * (3 - 2 * c);
    }

    /** Where a foot is drawn this frame. */
    public Vector3d foot(int i, float partial, float scale) {
        // between last tick's place and this tick's, as Minecraft draws everything: drawing a step ahead along its
        // curve jolted the foot whenever its landing spot moved or it landed
        LegState l = legs[i];
        return new Vector3d(l.prev).lerp(l.foot, partial);
    }

    /** Body height and tilt follow the planted feet, on a spring. */
    private void settleBody(Body body, Matrix4d world, RigDef.Gait g) {
        int n = legs.length;
        if (n == 0) {
            return;
        }
        // The body's height is the entity's plus lift. When the entity steps up a ledge or drops off one, its height jumps
        // in a tick while the feet are still where they were; move lift the other way so the body stays put and rises
        // or sinks on the spring as the feet follow. Without this the body jumped with the entity, then the spring
        // pulled it back toward the feet, then away again as they stepped: a bounce on every ledge. Not while climbing
        // or falling (the body goes with the entity then), nor for a teleport.
        double jump = Double.isNaN(settleY) ? 0 : body.y - settleY;
        settleY = body.y;
        // Falling off a ledge counts too (the first ticks of a fall are "airborne"): the body may lag the entity by up
        // to its legs' reach, then it goes with it, so a long fall still drops the body.
        if (jump != 0 && !climbing && body.scale > 0) {
            float shifted = liftSpring.value() - (float) (jump / body.scale);
            float most = g.reachUp() + g.reachDown();
            if (Math.abs(shifted) <= most) {
                liftSpring.shift((float) (-jump / body.scale));
            } else if (Math.abs(liftSpring.value()) < most) {
                liftSpring.shift(Math.copySign(most, shifted) - liftSpring.value());
            }
        }
        Matrix4d inv = new Matrix4d(world).invert();
        float sum = 0;
        float front = 0;
        float back = 0;
        float left = 0;
        float right = 0;
        int nf = 0;
        int nb = 0;
        int nl = 0;
        int nr = 0;
        RigSkeleton sk = skeleton;
        int braced = 0;
        for (int i = 0; i < n; i++) {
            if (legs[i].braced || legLost(i)) { // a foot on the wall (or a stump) doesn't tell where the ground is
                braced++;
                continue;
            }
            Vector3d p = inv.transformPosition(new Vector3d(legs[i].stepping ? legs[i].to : legs[i].foot));
            RigSkeleton.Leg leg = sk.legs[i];
            float dy = (float) p.y; // ground under that foot against the ground under the entity
            sum += dy;
            if (leg.home().z > sk.tiltCentre.z + 0.01f) {
                front += dy;
                nf++;
            } else if (leg.home().z < sk.tiltCentre.z - 0.01f) {
                back += dy;
                nb++;
            }
            if (leg.home().x > sk.tiltCentre.x + 0.01f) {
                left += dy;
                nl++;
            } else if (leg.home().x < sk.tiltCentre.x - 0.01f) {
                right += dy;
                nr++;
            }
        }
        float reach = g.reachDown();
        int grounded = n - braced;
        float wantLift = grounded == 0 ? 0 : Math.max(-reach, Math.min(g.reachUp(), sum / grounded));
        if (braced > 0 && !climbing) { // held between the walls: the body rides higher (or lower), more the more legs are up
            wantLift += g.braceLift() * braced / n;
        }
        float max = (float) Math.toRadians(g.maxTilt());
        float wantPitch = 0;
        if (nf > 0 && nb > 0 && sk.frontBackZ > 0.1f) {
            wantPitch = (float) Math.atan2(front / nf - back / nb, sk.frontBackZ);
        }
        float wantRoll = 0;
        if (nl > 0 && nr > 0 && sk.leftRightX > 0.1f) {
            wantRoll = (float) Math.atan2(left / nl - right / nr, sk.leftRightX);
        }
        // the limp: the side that lost more legs drops while a leg on it is in the air
        int weak = lossImbalance();
        if (weak != 0 && g.motion().lossLimp() > 0) {
            // as much as the leg in the air most is through its swing (a sine over the step, so the drop and the
            // rise are gentle: an on and off drop snapped the knees)
            float up = 0;
            for (int i = 0; i < n; i++) {
                if (legs[i].stepping && !legLost(i) && Math.signum(sk.legs[i].home().x) == Math.signum(weak)) {
                    up = Math.max(up, (float) Math.sin(Math.PI * Math.max(0, Math.min(1, legs[i].t))));
                }
            }
            wantRoll -= Math.signum(weak) * up * (float) Math.toRadians(g.motion().lossLimp() * Math.abs(weak));
        }
        thump *= 0.55f;
        lift = liftSpring.tick(wantLift - thump);
        pitch = clamp(pitchSpring.tick(clamp(wantPitch, max)), max * 1.25f);
        roll = clamp(rollSpring.tick(clamp(wantRoll, max)), max * 1.25f);
    }

    /** With legs lost: how far the body has moved over toward the side that still has them (rig x, rig blocks). */
    public float shiftX;
    public float prevShiftX;

    /**
     * Climbing ({@code climb_surge}): how far the body has sagged back (under 0) or pulled ahead (over 0) along its
     * forward, rig blocks, and that forward in the turned but untilted frame the body is moved in.
     */
    public float surge;
    public float prevSurge;
    public final Vector3f surgeDir = new Vector3f(0, 0, 1);
    /** The share of its legs in the air, on average lately: the surge is from the swings above and below it. */
    private float airShare = Float.NaN;
    /** Heavy and a little springy: it lurches up the rock and settles. */
    private final SecondOrder surgeSpring = new SecondOrder(0.7f, 0.9f, 0f);

    /** Held off the wall it climbs: how far (rig blocks), last tick, and which way (rig space). */
    public float standoff;
    public float prevStandoff;
    public final Vector3f standoffDir = new Vector3f(0, 0, -1);

    /** The body's tilted frame (as RigPose draws it at rest), world blocks. */
    private Matrix4d bodyFrame(Body body) {
        Vector3f k = skeleton.tiltCentre;
        return toWorld(body).translate(standoffDir.x * standoff + shiftX + surgeDir.x * surge, lift + standoffDir.y * standoff
                        + surgeDir.y * surge, standoffDir.z * standoff + surgeDir.z * surge)
                .translate(k.x, k.y, k.z)
                .rotateX(-pitch - body.tiltPitch).rotateZ(roll + body.tiltRoll).translate(-k.x, -k.y, -k.z);
    }

    /**
     * Climbing, holds the body off the wall so its spine (the tilt centre and the joints of chains with {@code clear})
     * keeps the gait's {@code wall_gap} from the rock (chains off the midline, arms, left out): the entity's box is only the body's core, so a pitched body
     * otherwise sank into the wall it climbed. Eased; gone again off the wall.
     */
    private void standOff(Body body, Ground ground, RigDef.Gait g) {
        prevStandoff = standoff;
        float gap = g.motion().wallGap();
        float want = 0;
        // from a third of the climbing tilt: rearing up to a wall, the head reaches it before the feet do
        float tilt = Math.max(Math.abs(body.tiltPitch), Math.abs(body.tiltRoll));
        if (gap > 0 && body.scale > 0 && g.climbTilt() > 0 && !body.airborne
                && tilt >= Math.toRadians(g.climbTilt() / 3)) {
            Matrix4d yawOnly = toWorld(body);
            Vector3d dir = belly(yawOnly, body); // world, the way its belly faces (at the rock)
            // the same in rig space (before its yaw), for the offset RigPose draws
            Vector3d rig = new Matrix4d(yawOnly).invert().transformDirection(new Vector3d(dir)).normalize();
            standoffDir.set((float) -rig.x, (float) -rig.y, (float) -rig.z); // turning onto a ceiling, it turns too
            float held = standoff;
            standoff = 0;
            Matrix4d frame = bodyFrame(body);
            standoff = held;
            double s = body.scale;
            double back = (gap + 2) * s; // look from behind the point, so one already in the rock still finds the face
            double most = 0;
            List<Vector3d> spine = new ArrayList<>();
            spine.add(new Vector3d(skeleton.tiltCentre));
            boolean onWall = tilt >= Math.toRadians(2 * g.climbTilt());
            for (RigSkeleton.Chain ch : skeleton.chains) {
                // the spine's chains (neck, tail) start on the midline; limbs off to the side (arms) bend clear of
                // the rock themselves and don't hold the body off it
                if (ch.clear() > 0 && Math.abs(ch.points()[0].x) < 1e-3f) {
                    // on the wall proper only the chains' roots: the neck and tail bend clear of the ledges themselves,
                    // and holding the whole body off for every bump left it hanging a leg's length off the rock
                    for (Vector3f p : ch.points()) {
                        spine.add(new Vector3d(p));
                        if (onWall) {
                            break;
                        }
                    }
                }
            }
            for (Vector3d p : spine) {
                Vector3d w = frame.transformPosition(p);
                // down by its feet the "wall" is the floor's bumps (nose down a cliff, its head is below them)
                if (body.tiltPitch >= 0 && w.y < body.y + 0.5 * s) {
                    continue;
                }
                double d = ground.ray(w.x - dir.x * back, w.y - dir.y * back, w.z - dir.z * back, dir.x, dir.y, dir.z,
                        back + gap * s);
                if (!Double.isNaN(d) && d > 0.3) { // (a ray that starts in rock, under the floor, says nothing)
                    most = Math.max(most, gap * s - (d - back));
                }
            }
            want = (float) (most / s);
        }
        standoff += clamp(want - standoff, 0.08f);
        if (standoff < 1e-3f && want == 0) {
            standoff = 0;
        }
    }

    /** Per chain joint: the bend it is easing toward (the bend it wants, smoothed). */
    private float[][] chainAim = new float[0][];
    private float[][] chainAimYaw = new float[0][];
    /** How much of the way to a new wanted bend the aim moves a tick. */
    private static final float AIM_EASE = 0.45f;

    /** The most a chain joint bends to keep clear, and how fast it bends (radians, radians a tick). */
    private static final float CLEAR_MOST = 1.3f;
    private static final float CLEAR_RATE = 0.2f;

    /**
     * Bends chains with {@code clear} set (a neck, a tail) so their joints and tip stay out of the rock: rearing up a wall
     * the head would go into it, and standing on end the tail into the floor. Joint by joint from the body out, the
     * bend about the body's side-to-side axis is the smallest that takes the next joint (and the tip) clear, either
     * way; the chain eases toward it. The pose is the body's tilted frame at rest (the chain's wobble ignored).
     */
    private void keepClear(Body body, Ground ground) {
        if (push != null) { // last tick's push out of the rock comes off: this works on the bends it chose itself
            for (int c = 0; c < push.length; c++) {
                for (int i = 0; i < push[c].length; i++) {
                    chainClear[c][i] -= push[c][i];
                    chainClearYaw[c][i] -= pushYaw[c][i];
                }
            }
        }
        if (chainAim.length != chainClear.length) {
            chainAim = new float[chainClear.length][];
            chainAimYaw = new float[chainClear.length][];
        }
        Matrix4d frame = null;
        for (int c = 0; c < chainClear.length; c++) {
            RigSkeleton.Chain ch = skeleton.chains[c];
            float[] cur = chainClear[c];
            float[] curYaw = chainClearYaw[c];
            if (ch.clear() <= 0 || body.hide > 0 || body.sit > 0) {
                for (int i = 0; i < cur.length; i++) {
                    chainClearV[c][i] = 0;
                    chainClearYawV[c][i] = 0;
                    cur[i] += clamp(-cur[i], CLEAR_RATE);
                    curYaw[i] += clamp(-curYaw[i], CLEAR_RATE);
                }
                continue;
            }
            if (frame == null) {
                frame = bodyFrame(body);
            }
            double r = ch.clear() * body.scale;
            Matrix4d fr = frame;
            boolean level = Math.max(Math.abs(body.tiltPitch), Math.abs(body.tiltRoll)) < Math.toRadians(10);
            int n = cur.length;
            Vector3d[] pts = new Vector3d[n + 1];
            for (int i = 0; i <= n; i++) {
                pts[i] = new Vector3d(ch.points()[i]);
            }
            float[] want = new float[n];
            float[] wantYaw = new float[n];
            boolean[] inRock = new boolean[n];
            // a chain that leads looks ahead of itself while it walks (rig blocks along the body's forward)
            double lead = ch.anticipate() * Math.min(1, Math.max(0, walk));
            for (int i = 0; i < n; i++) {
                // as the chain is posed now (its droop, bounce and lag), with this joint's bend on top
                float bp = ch.droop() * walk + chainPitch[c][i];
                float by = chainYaw[c][i];
                double now = depth(fr, bent(bent(pts, i, bp), i, by, true), i, ground, r);
                inRock[i] = now > 0;
                double soon = lead > 0 && now == 0
                        ? depth(fr, ahead(bent(bent(pts, i, bp), i, by, true), lead), i, ground, r) : 0;
                if (soon > 0) {
                    // rock rising ahead (a bump, a step, the foot of a wall): it rears back now, the smallest bend
                    // that would take the joint out of it where it will be, as far as keeps it clear where it is;
                    // eased in, not snapped, since it is not in the rock yet
                    float best = 0;
                    double least = soon;
                    float first = cur[i] != 0 ? Math.signum(cur[i]) : -1;
                    for (float a = 0.1f; a <= CLEAR_MOST + 1e-4f && least > 0; a += 0.1f) {
                        for (float t : new float[] {first * a, -first * a}) {
                            Vector3d[] q = bent(bent(pts, i, bp + t), i, by, true);
                            if (depth(fr, q, i, ground, r) > 0) {
                                continue;
                            }
                            double d = depth(fr, ahead(q, lead), i, ground, r);
                            if (d < least - 0.05 * r) {
                                least = d;
                                best = t;
                            }
                        }
                    }
                    want[i] = best;
                    pts = bent(bent(pts, i, bp + best), i, by, true);
                    continue;
                }
                if (now == 0 && ch.conform() > 0 && ch.hug() <= 0) {
                    // flexing over the rock it crawls on, whichever way up: the bend, up or down, that puts the next
                    // joint at its rest height off the nearest rock under it (a bump lifts that segment, a dip lowers
                    // it, an edge it goes round curls it round), kept while it is near enough; rock much further off
                    // than that (a drop beside it) is left alone
                    Vector3d centre = new Vector3d(skeleton.tiltCentre);
                    double sunk = clearance(fr, centre, ground, body.scale)
                            - (skeleton.tiltCentre.y - restFootY()) * body.scale;
                    // at least HUG_ROOM times its radius off the rock: held just clear, any wobble put it back in and
                    // it was knocked out again, the head bonking on the rock it bent to
                    double want0 = Math.max(r * HUG_ROOM, (ch.points()[i + 1].y - restFootY()) * body.scale + sunk);
                    double tol = 0.15 * body.scale;
                    Vector3d[] held = bent(bent(pts, i, bp + cur[i]), i, by, true);
                    double heldOff = depth(fr, held, i, ground, r) > 0 ? Double.MAX_VALUE
                            : Math.abs(clearance(fr, held[i + 1], ground, body.scale) - want0);
                    float best = cur[i];
                    if (heldOff > tol) {
                        double least = heldOff == Double.MAX_VALUE ? Double.MAX_VALUE : heldOff;
                        double limit = want0 + 2 * body.scale;
                        best = 0;
                        double straight = clearance(fr, bent(bent(pts, i, bp), i, by, true)[i + 1], ground, body.scale);
                        if (straight <= limit) {
                            least = Math.min(least, Math.abs(straight - want0));
                            for (float a = 0.05f; a <= CLEAR_MOST * 0.6f + 1e-4f; a += 0.05f) {
                                for (float t : new float[] {a, -a}) {
                                    Vector3d[] q = bent(bent(pts, i, bp + t), i, by, true);
                                    if (depth(fr, q, i, ground, r) > 0) {
                                        continue;
                                    }
                                    double off = Math.abs(clearance(fr, q[i + 1], ground, body.scale) - want0);
                                    if (off < least - 0.02 * r) {
                                        least = off;
                                        best = t;
                                    }
                                }
                            }
                        }
                        best *= ch.conform();
                    }
                    want[i] = best;
                    pts = bent(bent(pts, i, bp + best), i, by, true);
                } else if (now == 0 && ch.hug() > 0) {
                    // out of the rock: if the ground has fallen away under the next joint (a cliff's top, the lip
                    // of the wall it climbs) it bends toward it, as far as keeps it clear, to its rest height
                    // its rest height, less what the body stands lower (or higher) than at rest just now
                    Vector3d centre = new Vector3d(skeleton.tiltCentre);
                    double sunk = level ? above(fr, centre, ground, body.scale)
                            - (skeleton.tiltCentre.y - restFootY()) * body.scale : 0;
                    double want0 = Math.max(r, (ch.points()[i + 1].y - restFootY()) * body.scale + sunk);
                    // looking ahead, the joint where it will be: it starts to curl over a top before it gets there
                    Vector3d next = ahead(bent(bent(pts, i, bp), i, by, true), lead)[i + 1];
                    // upside down (under a roof) the rock it holds is over it: it curls up to that, measured the
                    // same way as a flexing body is
                    boolean hanging = fr.transformDirection(new Vector3d(0, -1, 0)).y > 0.3;
                    double far = hanging ? clearance(fr, next, ground, body.scale) : above(fr, next, ground, body.scale);
                    // climbing, only the top of the wall counts (ground under the joint above the body's middle):
                    // the floor far below is not a cliff to curl over
                    boolean lip = level || hanging || fr.transformPosition(new Vector3d(next)).y - far
                            > fr.transformPosition(new Vector3d(skeleton.tiltCentre)).y;
                    float best = 0;
                    if (!lip) {
                        best = 0;
                    } else if (far > want0 + ch.hug() * body.scale) {
                        double least = far - want0;
                        for (float a = 0.1f; a <= CLEAR_MOST + 1e-4f; a += 0.1f) {
                            for (float t : new float[] {a, -a}) {
                                Vector3d[] q = bent(bent(pts, i, bp + t), i, by, true);
                                if (depth(fr, q, i, ground, r) > 0) {
                                    continue;
                                }
                                Vector3d qa = ahead(q, lead)[i + 1];
                                double off = Math.abs((hanging ? clearance(fr, qa, ground, body.scale)
                                        : above(fr, qa, ground, body.scale)) - want0);
                                if (off < least - 0.05 * r) {
                                    least = off;
                                    best = t;
                                }
                            }
                        }
                    } else if (cur[i] != 0 && far > want0 + 0.5 * ch.hug() * body.scale
                            && depth(fr, bent(bent(pts, i, bp + cur[i]), i, by, true), i, ground, r) == 0) {
                        best = cur[i]; // half the margin back before it lets go, so it doesn't flicker at the edge
                    }
                    want[i] = best;
                    pts = bent(bent(pts, i, bp + best), i, by, true);
                } else if (now == 0) {
                    pts = bent(bent(pts, i, bp), i, by, true);
                } else {
                    // the bend, either way, that takes the next joint deepest out of the rock (the smallest one
                    // that clears it); none helps (a wall beside it, not ahead or below): it stays straight
                    // up or down first (up over its back unless it bent the other way already), then aside
                    float best = 0;
                    float bestYaw = 0;
                    double least = now;
                    float first = cur[i] != 0 ? Math.signum(cur[i]) : pts[n].z > pts[i].z ? -1 : 1;
                    float side = curYaw[i] < 0 ? -1 : 1;
                    for (float a = 0.1f; a <= CLEAR_MOST + 1e-4f && least > 0; a += 0.1f) {
                        // level, a wall beside it is likelier than one ahead: aside first (a tail curled up over
                        // its back looked like a scorpion's); climbing, up or down first
                        float[][] tries = level && pts[n].z <= pts[0].z // a tail; a neck ahead bends up or down first
                                ? new float[][] {{0, side * a}, {0, -side * a}, {first * a, 0}, {-first * a, 0}}
                                : new float[][] {{first * a, 0}, {-first * a, 0}, {0, side * a}, {0, -side * a}};
                        for (float[] t : tries) {
                            double d = depth(fr, bent(bent(pts, i, bp + t[0]), i, by + t[1], true), i, ground, r);
                            if (d < least - 0.05 * r) {
                                least = d;
                                best = t[0];
                                bestYaw = t[1];
                            }
                        }
                    }
                    want[i] = best;
                    wantYaw[i] = bestYaw;
                    pts = bent(bent(pts, i, bp + best), i, by + bestYaw, true);
                }
            }
            if (ch.hug() > 0 && n > 1) {
                spread(fr, ch, c, want, wantYaw, inRock, ground, r);
            }
            // eased toward the bend it wants on a critically damped spring, not at a set rate: a bend starts and
            // stops gently, so a body slithers over a bump instead of kinking at each tick's new answer (still at
            // most CLEAR_RATE a tick, so it gets out of the rock in time)
            float[] v = chainClearV[c];
            float[] vy = chainClearYawV[c];
            // the bend it aims for is itself eased: the answer, found anew each tick from the rock under each joint,
            // hops between neighbouring bends as the joints pass over the rock's blocks, and the spine aimed at every
            // hop flicked back and forth (its tail turned back on itself about once a frame)
            if (chainAim[c] == null) {
                chainAim[c] = want.clone();
                chainAimYaw[c] = wantYaw.clone();
            }
            float[] aim = chainAim[c];
            float[] aimYaw = chainAimYaw[c];
            // each joint's bend was found with the joints before it at their wanted bends: once one is in the rock,
            // it and every joint after it take theirs at once (a joint eased while the one before it jumped was left
            // in the rock, bent harder, and the tail reared up over its back)
            boolean snap = false;
            for (int i = 0; i < n; i++) {
                snap |= inRock[i];
                if (snap) {
                    aim[i] = want[i];
                    aimYaw[i] = wantYaw[i];
                } else {
                    aim[i] += (want[i] - aim[i]) * AIM_EASE;
                    aimYaw[i] += (wantYaw[i] - aimYaw[i]) * AIM_EASE;
                    want[i] = aim[i];
                    wantYaw[i] = aimYaw[i];
                }
            }
            for (int i = 0; i < n; i++) {
                if (inRock[i]) { // in the rock (or about to be): out quickly, but speeding up over a tick or two:
                    // knocked straight out at the full rate, then eased back, the head bonked on the rock again and again
                    // (the body and head only: the arms, light and quick, still go straight out)
                    float accel = ch.hug() > 0 || ch.follow() > 0 ? OUT_ACCEL : CLEAR_RATE * 2;
                    v[i] = clamp(v[i] + clamp(want[i] - cur[i] - v[i], accel), CLEAR_RATE);
                    vy[i] = clamp(vy[i] + clamp(wantYaw[i] - curYaw[i] - vy[i], accel), CLEAR_RATE);
                    cur[i] += v[i];
                    curYaw[i] += vy[i];
                    continue;
                }
                v[i] = clamp(v[i] + clamp(CLEAR_K * (want[i] - cur[i]) - CLEAR_D * v[i], CLEAR_ACCEL), CLEAR_RATE);
                cur[i] += v[i];
                vy[i] = clamp(vy[i] + clamp(CLEAR_K * (wantYaw[i] - curYaw[i]) - CLEAR_D * vy[i], CLEAR_ACCEL), CLEAR_RATE);
                curYaw[i] += vy[i];
            }
        }
    }

    /**
     * A front going round a corner (over a wall's top, a ridge) wraps round it with all its joints, not one kinked
     * joint and the rest straight: the bend the joints found one by one (only the last could reach over the edge) is
     * shared out evenly among them (or half way to that), wherever that keeps every joint out of the rock. Only while
     * the bends all go one way, up or down.
     */
    private void spread(Matrix4d fr, RigSkeleton.Chain ch, int c, float[] want, float[] wantYaw, boolean[] inRock,
            Ground ground, double r) {
        int n = want.length;
        float sum = 0;
        float sign = 0;
        for (int i = 0; i < n; i++) {
            if (wantYaw[i] != 0) {
                return;
            }
            if (want[i] != 0) {
                if (sign != 0 && Math.signum(want[i]) != sign) {
                    return;
                }
                sign = Math.signum(want[i]);
                sum += want[i];
            }
        }
        if (sum == 0) {
            return;
        }
        float[] even = new float[n];
        for (int i = 0; i < n; i++) {
            even[i] = sum / n;
        }
        // as even as stays out of the rock: halfway back toward the joint-by-joint bends, then all the way
        for (float mix : new float[] {1f, 0.5f}) {
            float[] t = new float[n];
            Vector3d[] pts = new Vector3d[n + 1];
            for (int i = 0; i <= n; i++) {
                pts[i] = new Vector3d(ch.points()[i]);
            }
            boolean clear = true;
            for (int i = 0; i < n && clear; i++) {
                t[i] = mix * even[i] + (1 - mix) * want[i];
                pts = bent(bent(pts, i, ch.droop() * walk + chainPitch[c][i] + t[i]), i, chainYaw[c][i], true);
                clear = depth(fr, pts, i, ground, r) == 0;
            }
            if (clear) {
                System.arraycopy(t, 0, want, 0, n);
                return;
            }
        }
    }

    /** The points moved {@code lead} rig blocks along the body's forward: where they will be a little later. */
    private static Vector3d[] ahead(Vector3d[] pts, double lead) {
        if (lead == 0) {
            return pts;
        }
        Vector3d[] out = new Vector3d[pts.length];
        for (int j = 0; j < pts.length; j++) {
            out[j] = new Vector3d(pts[j]).add(0, 0, lead);
        }
        return out;
    }

    /** The bends' spring: stiffness and damping a tick (critically damped: D = 2 sqrt K), and its most change a tick. */
    /** The least distance from hip to a floor foot, times the leg's length. */
    private static final double MIN_SPREAD = 0.5;
    /** The nearest a swinging foot comes to its hip, a share of the leg's length. */
    private static final double MIN_SWING = 0.45;
    private static final float CLEAR_K = 0.15f;
    /** The least a hugging chain keeps off the rock it bends to, times its radius. */
    private static final double HUG_ROOM = 1.5;
    private static final float CLEAR_D = 0.77f;
    private static final float CLEAR_ACCEL = 0.08f;
    /** Out of the rock, the most its speed changes a tick (radians a tick). */
    private static final float OUT_ACCEL = 0.1f;

    /** How far the ground is below a rig point (blocks; 8 a scale where there is none that near). */
    /**
     * How far rig-space point {@code p} is off the nearest rock under the body's belly: rays straight out of the belly
     * and fanned forward and back round it (so at an edge it finds the rock it goes round), at most 8 blocks a scale.
     * Level, the first is the old straight-down distance.
     */
    private static double clearance(Matrix4d frame, Vector3d p, Ground ground, double scale) {
        Vector3d w = frame.transformPosition(new Vector3d(p));
        Vector3d belly = frame.transformDirection(new Vector3d(0, -1, 0)).normalize();
        Vector3d ahead = frame.transformDirection(new Vector3d(0, 0, 1)).normalize();
        double max = 8 * scale;
        double best = max;
        for (double a : FAN) {
            Vector3d d = new Vector3d(belly).mul(Math.cos(a)).add(new Vector3d(ahead).mul(Math.sin(a)));
            double hit = ground.ray(w.x, w.y, w.z, d.x, d.y, d.z, best);
            if (!Double.isNaN(hit)) {
                best = Math.min(best, hit);
            }
        }
        return best;
    }

    private static final double[] FAN = {0, Math.toRadians(45), Math.toRadians(-45), Math.toRadians(80), Math.toRadians(-80)};

    private static double above(Matrix4d frame, Vector3d p, Ground ground, double scale) {
        Vector3d w = frame.transformPosition(new Vector3d(p));
        double top = ground.height(w.x, w.z, w.y, w.y - 8 * scale);
        return Double.isNaN(top) ? 8 * scale : w.y - top;
    }

    /** The lowest rest foot's height in rig space (the ground under the rig at rest). */
    private float restFootY() {
        if (Float.isNaN(restFootY)) {
            float y = 0;
            for (RigSkeleton.Leg l : skeleton.legs) {
                y = Math.min(y, l.foot().y);
            }
            restFootY = y;
        }
        return restFootY;
    }

    private float restFootY = Float.NaN;

    /** The points after joint {@code i}, turned about the rig's x axis at joint {@code i} by {@code a} radians. */
    private static Vector3d[] bent(Vector3d[] pts, int i, float a) {
        return bent(pts, i, a, false);
    }

    /** The same about the rig's y axis when {@code yaw}, as Quaternionf.rotateY. */
    private static Vector3d[] bent(Vector3d[] pts, int i, float a, boolean yaw) {
        if (a == 0) {
            return pts;
        }
        if (yaw) {
            Vector3d[] out = new Vector3d[pts.length];
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            for (int j = 0; j < pts.length; j++) {
                out[j] = new Vector3d(pts[j]);
                if (j > i) { // x' = x cos + z sin, z' = -x sin + z cos
                    double x = pts[j].x - pts[i].x;
                    double z = pts[j].z - pts[i].z;
                    out[j].x = pts[i].x + x * cos + z * sin;
                    out[j].z = pts[i].z - x * sin + z * cos;
                }
            }
            return out;
        }
        Vector3d[] out = new Vector3d[pts.length];
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        for (int j = 0; j < pts.length; j++) {
            out[j] = new Vector3d(pts[j]);
            if (j > i) { // as Quaternionf.rotateX: y' = y cos - z sin, z' = y sin + z cos
                double y = pts[j].y - pts[i].y;
                double z = pts[j].z - pts[i].z;
                out[j].y = pts[i].y + y * cos - z * sin;
                out[j].z = pts[i].z + y * sin + z * cos;
            }
        }
        return out;
    }

    /**
     * How deep the joint after {@code i} (the tip after the last) and the segment's middle are in the rock or within
     * {@code r} over it: blocks under the surface, at most 3r each, so inside a wall reads the same however it bends.
     */
    private double depth(Matrix4d frame, Vector3d[] pts, int i, Ground ground, double r) {
        Vector3d mid = new Vector3d(pts[i]).add(pts[i + 1]).mul(0.5);
        // the last segment a half again past its tip: what hangs off the tip bone (a jaw's blades) reaches on past it
        Vector3d past = i + 2 == pts.length ? new Vector3d(pts[i + 1]).mul(1.5).sub(new Vector3d(pts[i]).mul(0.5)) : mid;
        // and its mirror image across the midline: a tip off to one side is one of a pair (two jaws)
        Vector3d[] test = new Vector3d[] {pts[i + 1], mid, past};
        if (i + 2 == pts.length && Math.abs(pts[i + 1].x) > 0.05) {
            test = new Vector3d[] {pts[i + 1], mid, past, new Vector3d(pts[i + 1]).mul(-1, 1, 1),
                    new Vector3d(past).mul(-1, 1, 1)};
        }
        double sum = 0;
        Vector3d down = frame.transformDirection(new Vector3d(0, -1, 0)).normalize(r);
        for (Vector3d p : test) {
            Vector3d w = frame.transformPosition(new Vector3d(p));
            double top = ground.height(w.x, w.z, w.y + 2 * r, w.y - r);
            if (!Double.isNaN(top)) {
                sum += Math.min(3 * r, top - (w.y - r));
            } else if (climbing && (ground.solid(w.x, w.y, w.z) || ground.solid(w.x + down.x, w.y + down.y, w.z + down.z))) {
                // on a wall (climbing): in the wall (the column is rock right through, so it has no top here) or within r of it toward the
                // belly: on a wall the tail lay in the rock, unseen by the column test (random climbs: tail in the
                // rock a fifth of the way up)
                sum += r;
            }
        }
        return sum;
    }

    /** Per chain joint: how far it is turned, on top of its own bends, to keep its segment out of the rock. */
    private float[][] push;
    private float[][] pushYaw;
    /** Per chain joint: its segment's radius (rig blocks), from the hitbox on its bone, or the chain's clear. */
    private float[][] segR;
    /** How far a push eases off a tick (a share), where its segment stays out of the rock without it. */
    private static final float PUSH_EASE = 0.12f;
    /** How much bigger a segment is taken to be when easing a push off: it lets go only with room to spare. */
    private static final double PUSH_ROOM = 1.5;
    /** The steps tried, out from the joint's bend, for the smallest turn that takes its segment out of the rock. */
    private static final float PUSH_STEP = 0.08f;
    /** The most a push changes a tick (radians). */
    private static final float PUSH_RATE = 0.15f;
    /** The same for a segment that legs hang from: slow, so its hips never jump and snap the knees. */
    private static final float LEG_PUSH_RATE = 0.04f;

    /**
     * The last word on the rock: every segment of every chain that keeps clear (a spine, a neck, the arms) is a solid
     * body as big as the hitbox on its bone, and none goes into a block. Joint by joint from the body out, as posed,
     * a segment whose end or middle is in the rock (its centre, or its radius out along the body's up and side) turns
     * the least it must, up or down, aside, or both, within the chain's bend limit; the turn stays while it is needed
     * and eases off once it is not. The bends found before (clearance, flexing, wrapping) are answers about rock under
     * and ahead; this is the hard rule that nothing passes through it, so the hitboxes that follow the bones (struck,
     * striking, and others standing on them) are never in the rock either.
     */
    private void collide(Body body, Ground ground) {
        int nc = skeleton.chains.length;
        if (push == null) {
            push = new float[nc][];
            pushYaw = new float[nc][];
            segR = new float[nc][];
            for (int c = 0; c < nc; c++) {
                int n = skeleton.chains[c].bones().length;
                push[c] = new float[n];
                pushYaw[c] = new float[n];
                segR[c] = new float[n];
                for (int i = 0; i < n; i++) {
                    float r = skeleton.chains[c].clear();
                    for (RigSkeleton.Part p : skeleton.parts) {
                        if (p.bone() == skeleton.chains[c].bones()[i]) {
                            r = Math.max(r, 0.5f * Math.min(p.width(), p.height()));
                        }
                    }
                    segR[c][i] = r;
                }
            }
        }
        if (body.hide > 0 || body.sit > 0) {
            for (int c = 0; c < nc; c++) {
                java.util.Arrays.fill(push[c], 0);
                java.util.Arrays.fill(pushYaw[c], 0);
            }
            return;
        }
        Matrix4d frame = bodyFrame(body);
        for (int c = 0; c < nc; c++) {
            RigSkeleton.Chain ch = skeleton.chains[c];
            if (ch.clear() <= 0) {
                continue;
            }
            int n = ch.bones().length;
            Vector3d[] pts = new Vector3d[n + 1];
            for (int i = 0; i <= n; i++) {
                pts[i] = new Vector3d(ch.points()[i]);
            }
            for (int i = 0; i < n; i++) {
                float bp = ch.droop() * walk + chainPitch[c][i] + chainClear[c][i];
                float by = chainYaw[c][i] + chainClearYaw[c][i];
                double r = segR[c][i] * body.scale;
                // a segment that legs hang from (the chasmfiend's forebody, midbody, hindbody) turns slowly: turned at
                // the full rate its hips jumped and their knees snapped
                float rate = carriesLegs(c, i) ? LEG_PUSH_RATE : PUSH_RATE;
                // eases off where it can
                float p0 = push[c][i] * (1 - PUSH_EASE);
                float y0 = pushYaw[c][i] * (1 - PUSH_EASE);
                // only where it would still be clear with room to spare: eased off as soon as it was just out, it sank
                // back in next tick and was pushed out again, the head bonking on the rock over and over
                double room = ch.hug() > 0 || ch.follow() > 0 ? PUSH_ROOM : 1; // (the arms let go at once)
                if ((push[c][i] != 0 || pushYaw[c][i] != 0)
                        && inRock(frame, bent(bent(pts, i, bp + p0), i, by + y0, true), i, ground, r * room)) {
                    p0 = push[c][i];
                    y0 = pushYaw[c][i];
                }
                float bestP = p0;
                float bestY = y0;
                if (inRock(frame, bent(bent(pts, i, bp + p0), i, by + y0, true), i, ground, r)) {
                    float most = CLEAR_MOST - Math.abs(chainClear[c][i]);
                    float up = push[c][i] != 0 ? Math.signum(push[c][i]) : chainClear[c][i] != 0 ? Math.signum(chainClear[c][i]) : -1;
                    float side = pushYaw[c][i] < 0 ? -1 : 1;
                    boolean found = false;
                    for (float a = PUSH_STEP; a <= Math.max(PUSH_STEP, most) + 1e-4f && !found; a += PUSH_STEP) {
                        float d = a * 0.7071f;
                        float[][] tries = {{up * a, 0}, {-up * a, 0}, {0, side * a}, {0, -side * a},
                                {up * d, side * d}, {up * d, -side * d}, {-up * d, side * d}, {-up * d, -side * d}};
                        for (float[] t : tries) {
                            if (!inRock(frame, bent(bent(pts, i, bp + p0 + t[0]), i, by + y0 + t[1], true), i, ground, r)) {
                                bestP = p0 + t[0];
                                bestY = y0 + t[1];
                                found = true;
                                break;
                            }
                        }
                    }
                }
                // at most PUSH_RATE a tick either way: a push that jumped to each tick's answer flicked the joint (and
                // the legs riding it) over single blocks; a little clipping for a tick or two is the lesser evil
                bestP = push[c][i] + clamp(bestP - push[c][i], rate);
                bestY = pushYaw[c][i] + clamp(bestY - pushYaw[c][i], rate);
                push[c][i] = bestP;
                pushYaw[c][i] = bestY;
                chainClear[c][i] += bestP;
                chainClearYaw[c][i] += bestY;
                pts = bent(bent(pts, i, bp + bestP), i, by + bestY, true);
            }
        }
    }

    private boolean carriesLegs(int c, int i) {
        for (int l = 0; l < skeleton.legs.length; l++) {
            bend(l); // (fills legChain)
            int[] ck = legChain[l];
            if (ck != null && ck[0] == c && ck[1] >= i) {
                return true;
            }
        }
        return false;
    }

    /** Whether segment {@code i} (its end, its middle) is in the rock, within its radius along the body's up and side. */
    private static boolean inRock(Matrix4d frame, Vector3d[] pts, int i, Ground ground, double r) {
        Vector3d up = frame.transformDirection(new Vector3d(0, 1, 0)).normalize(r);
        Vector3d side = frame.transformDirection(new Vector3d(1, 0, 0)).normalize(r);
        for (Vector3d p : new Vector3d[] {pts[i + 1], new Vector3d(pts[i]).add(pts[i + 1]).mul(0.5)}) {
            Vector3d w = frame.transformPosition(new Vector3d(p));
            if (ground.solid(w.x, w.y, w.z) || ground.solid(w.x - up.x, w.y - up.y, w.z - up.z)
                    || ground.solid(w.x + up.x, w.y + up.y, w.z + up.z) || ground.solid(w.x + side.x, w.y + side.y, w.z + side.z)
                    || ground.solid(w.x - side.x, w.y - side.y, w.z - side.z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * How much of the path's rise and fall a following chain takes (the rest is left to {@code conform} and the rock
     * check, which bend it onto the ground too: all of it bent the tail twice over a boulder).
     */
    private static final float FOLLOW_PITCH = 0.5f;
    /** The most a following joint turns from the one before, either way (radians). */
    private static final float FOLLOW_BEND = 0.7f;

    /** Per following chain: its joints and tip where they lay last tick, world blocks (null until placed). */
    private Vector3d[][] trail;
    /** The body's height when the trails were last laid. */
    private double trailY = Double.NaN;

    /**
     * Chains with {@code follow} lie along the path their root took, like a centipede's or a snake's body: each joint
     * keeps its distance from the one before it, pulled toward it from where it was (follow the leader, the distance
     * constraint of FABRIK's backward pass and of Rain World's body chunks), level in the body's frame. The yaw that
     * puts each segment there replaces that share of the chain's lag, at most 0.7 radians a joint. A long body then
     * curves through a bending chasm instead of swinging its tail across it.
     */
    private void follow(Body body) {
        if (trail == null) {
            trail = new Vector3d[skeleton.chains.length][];
        }
        Matrix4d frame = null;
        Matrix4d inv = null;
        // falling, a following chain falls with the body (a fall is not a path the body took): left behind, even a
        // tenth of the drop a tick, the tail reared straight up over a long fall
        double drop = Double.isNaN(trailY) || !body.airborne ? 0 : body.y - trailY;
        trailY = body.y;
        // on a wall too: the tail trails back down the rock it came up and round onto the floor
        for (int c = 0; c < skeleton.chains.length; c++) {
            RigSkeleton.Chain ch = skeleton.chains[c];
            float share = ch.follow();
            if (share <= 0) {
                trail[c] = null;
                continue;
            }
            if (frame == null) {
                frame = bodyFrame(body);
                inv = new Matrix4d(frame).invert();
            }
            Vector3f[] rest = ch.points();
            int n = rest.length - 1;
            Vector3d[] t = trail[c];
            if (t == null || t[0].distance(frame.transformPosition(new Vector3d(rest[0]))) > 4 * body.scale) {
                t = new Vector3d[n + 1]; // placed, or teleported: lay it out at rest
                for (int j = 0; j <= n; j++) {
                    t[j] = frame.transformPosition(new Vector3d(rest[j]));
                }
                trail[c] = t;
            } else if (drop != 0) {
                for (Vector3d p : t) {
                    p.y += drop;
                }
            }
            // in the body's frame: the root where the body has it, each joint after pulled to its length from the one
            // before, toward where it was (up and down too: over a boulder it passed, down the wall it came up), then
            // the yaw and pitch of each joint that lays its segment that way, relative to the joints before it, within
            // FOLLOW_BEND a joint
            float[] a = chainYaw[c];
            float[] pa = chainPitch[c];
            float pshare = share * FOLLOW_PITCH;
            Quaterniond turned = new Quaterniond();
            Vector3d at = new Vector3d(rest[0]);
            Vector3d[] laid = new Vector3d[n + 1];
            laid[0] = new Vector3d(at);
            for (int i = 0; i < n; i++) {
                Vector3d r = new Vector3d(rest[i + 1]).sub(new Vector3d(rest[i]));
                double len = r.length();
                if (len < 1e-6) {
                    laid[i + 1] = new Vector3d(at);
                    continue;
                }
                r.div(len);
                Vector3d want = inv.transformPosition(new Vector3d(t[i + 1])).sub(at);
                if (want.lengthSquared() < 1e-12) {
                    want = turned.transform(new Vector3d(r));
                }
                want.normalize();
                Vector3d d = new Quaterniond(turned).invert().transform(new Vector3d(want)); // in this joint's frame
                // pitch (rotateX: y' = y cos - z sin) to the wanted height, the smaller of the two answers
                double big = Math.hypot(r.y, r.z);
                double pitch = 0;
                if (big > 1e-6) {
                    double phi = Math.atan2(r.z, r.y);
                    double base = Math.acos(Math.max(-1, Math.min(1, d.y / big)));
                    double p1 = base - phi;
                    double p2 = -base - phi;
                    pitch = Math.abs(wrapRad(p1)) < Math.abs(wrapRad(p2)) ? wrapRad(p1) : wrapRad(p2);
                }
                Vector3d v = new Vector3d(r).rotateX(pitch);
                double yaw = wrapRad(Math.atan2(d.x, d.z) - Math.atan2(v.x, v.z));
                float ry = clamp((float) yaw, FOLLOW_BEND);
                float rp = clamp((float) pitch, FOLLOW_BEND);
                a[i] = a[i] * (1 - share) + ry * share;
                chainYawV[c][i] *= 1 - share;
                pa[i] = pa[i] * (1 - pshare) + rp * pshare;
                chainPitchV[c][i] *= 1 - pshare;
                // where it is drawn now (the limits may have pulled it in), for next tick
                turned.rotateY(a[i]).rotateX(pa[i]);
                at = new Vector3d(at).add(turned.transform(new Vector3d(r)).mul(len));
                laid[i + 1] = new Vector3d(at);
            }
            for (int j = 0; j <= n; j++) {
                t[j] = frame.transformPosition(laid[j]);
            }
        }
    }

    /**
     * Rig space at rest to rig space with leg {@code i}'s segment turned as its chain is now, for legs on a
     * chain's bone: the chasmfiend's back legs ride its midbody, which bends round a chasm's curves, and its first legs
     * its fore-thorax, which leads into them.
     */
    private Matrix4d bend(int i) {
        if (legChain == null) {
            legChain = new int[skeleton.legs.length][];
            for (int l = 0; l < legChain.length; l++) {
                int b = skeleton.parent[skeleton.legs[l].upper()];
                for (; b >= 0 && legChain[l] == null; b = skeleton.parent[b]) {
                    for (int c = 0; c < skeleton.chains.length && legChain[l] == null; c++) {
                        int[] bones = skeleton.chains[c].bones();
                        for (int k = 0; k < bones.length; k++) {
                            if (bones[k] == b) {
                                legChain[l] = new int[] {c, k};
                                break;
                            }
                        }
                    }
                }
            }
        }
        Matrix4d m = new Matrix4d();
        int[] ck = legChain[i];
        if (ck == null) {
            return m;
        }
        RigSkeleton.Chain ch = skeleton.chains[ck[0]];
        Vector3f[] pts = ch.points();
        for (int k = 0; k <= ck[1]; k++) {
            // as the pose turns the bone: its yaw, then its pitch (droop, bounce, and the bend that keeps it clear)
            float a = chainYaw[ck[0]][k] + chainClearYaw[ck[0]][k];
            float p = ch.droop() * walk + chainPitch[ck[0]][k] + chainClear[ck[0]][k];
            m.translate(pts[k].x, pts[k].y, pts[k].z).rotateY(a).rotateX(p).translate(-pts[k].x, -pts[k].y, -pts[k].z);
        }
        return m;
    }

    /** Per leg: the chain and joint that carry it, or null. */
    private int[][] legChain;

    private static double wrapRad(double a) {
        while (a > Math.PI) {
            a -= 2 * Math.PI;
        }
        while (a < -Math.PI) {
            a += 2 * Math.PI;
        }
        return a;
    }

    private double bounceIn;
    /** How much of the body's new vertical jolt reaches the chains' bounce each tick. */
    private static final double BOUNCE_EASE = 0.3;

    private void chains(Body body) {
        if (Float.isNaN(lastYaw)) {
            lastYaw = body.yaw;
        }
        float turn = (float) Math.toRadians(wrap(body.yaw - lastYaw));
        lastYaw = body.yaw;
        // the body's vertical speed change this tick (its bounce), blocks a tick per tick
        double vy = Double.isNaN(lastY) ? 0 : body.y + lift * body.scale - lastY;
        // clamped: a hard landing must nudge the tail, not fling it (the chains' bounce is a spring on this)
        double accel = Math.max(-0.02 * body.scale, Math.min(0.02 * body.scale, vy - lastVy));
        lastY = body.y + lift * body.scale;
        lastVy = vy;
        // smoothed over a few ticks: every footfall's small sink (fourteen feet landing in turn) kicked the springs
        // each tick and the whips (antennae, a tail) never settled; a real jolt (a drop, a landing) still comes through
        bounceIn += (accel - bounceIn) * BOUNCE_EASE;
        accel = bounceIn;
        for (int c = 0; c < chainYaw.length; c++) {
            RigSkeleton.Chain ch = skeleton.chains[c];
            float[] a = chainYaw[c];
            if (ch.wobble() <= 0 && ch.bounce() == 0) { // the plain lag: no momentum
                for (int i = 0; i < a.length; i++) {
                    a[i] = a[i] * (1 - ch.stiffness()) - turn * ch.drag() * (i + 1) / a.length;
                    a[i] = clamp(a[i], 1.2f);
                }
                continue;
            }
            // a damped spring per bone: stiffness pulls it home, damping falls as wobble rises, so it overshoots
            float k = ch.stiffness();
            float damp = 2 * (float) Math.sqrt(k) * (1 - 0.85f * Math.min(1, ch.wobble()));
            float[] v = chainYawV[c];
            float[] p = chainPitch[c];
            float[] pv = chainPitchV[c];
            for (int i = 0; i < a.length; i++) {
                float share = (i + 1f) / a.length;
                v[i] += -k * a[i] - damp * v[i] - turn * ch.drag() * share * k * 4;
                a[i] = clamp(a[i] + v[i], 1.2f);
                pv[i] += -k * p[i] - damp * pv[i] + (float) (accel * ch.bounce() * share * 20);
                p[i] = clamp(p[i] + pv[i], 0.9f);
            }
        }
    }

    static float clamp(float v, float max) {
        return Math.max(-max, Math.min(max, v));
    }

    static float wrap(float deg) {
        float d = deg % 360f;
        if (d >= 180f) {
            d -= 360f;
        }
        if (d < -180f) {
            d += 360f;
        }
        return d;
    }

    public static float lerp(float partial, float a, float b) {
        return a + (b - a) * partial;
    }
}
