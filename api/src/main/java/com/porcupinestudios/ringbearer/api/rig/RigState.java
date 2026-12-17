package com.porcupinestudios.ringbearer.api.rig;

import org.joml.Matrix4d;
import org.joml.Vector3d;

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
        public boolean stepping;
        /** Where the foot goes while seated (on the floor in front of the seat); valid while {@code seated}. */
        public final Vector3d seat = new Vector3d();
        public boolean seated;
        /** Planted on a wall to the side instead of the ground (a braced leg). */
        public boolean braced;
        float t;
        float dt;
        boolean placed;
    }

    public final RigSkeleton skeleton;
    public final LegState[] legs;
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
    /** Spring speeds (radians a tick), for chains with wobble or bounce. */
    private final float[][] chainYawV;
    private final float[][] chainPitchV;
    private double lastY = Double.NaN;
    private double lastVy;
    public float walk;
    public float prevWalk;
    private float lastYaw = Float.NaN;
    /** How far a heavy footfall has pushed the body down (blocks at scale 1), springing back over a few ticks. */
    private float thump;
    private int lastGroup = -1;
    private int stillTicks;

    public RigState(RigSkeleton skeleton) {
        this.skeleton = skeleton;
        legs = new LegState[skeleton.legs.length];
        for (int i = 0; i < legs.length; i++) {
            legs[i] = new LegState();
        }
        int nc = skeleton.chains.length;
        chainYaw = new float[nc][];
        prevChainYaw = new float[nc][];
        chainPitch = new float[nc][];
        prevChainPitch = new float[nc][];
        chainYawV = new float[nc][];
        chainPitchV = new float[nc][];
        for (int i = 0; i < nc; i++) {
            int n = skeleton.chains[i].bones().length;
            chainYaw[i] = new float[n];
            prevChainYaw[i] = new float[n];
            chainPitch[i] = new float[n];
            prevChainPitch[i] = new float[n];
            chainYawV[i] = new float[n];
            chainPitchV[i] = new float[n];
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
        for (int c = 0; c < chainYaw.length; c++) {
            System.arraycopy(chainYaw[c], 0, prevChainYaw[c], 0, chainYaw[c].length);
            System.arraycopy(chainPitch[c], 0, prevChainPitch[c], 0, chainPitch[c].length);
        }
        walk += (body.walk - walk) * 0.3f;
        stillTicks = body.walk < 0.05f ? stillTicks + 1 : 0;

        Matrix4d world = toWorld(body);
        Vector3d[] targets = new Vector3d[legs.length];
        double stepDist = g.stepDistance() * s;
        boolean climbing = g.climbTilt() > 0 && body.tiltPitch >= Math.toRadians(g.climbTilt());
        this.climbing = climbing;
        for (int i = 0; i < legs.length; i++) {
            RigSkeleton.Leg leg = skeleton.legs[i];
            Vector3d home = world.transformPosition(new Vector3d(leg.home().x, 0, leg.home().z));
            home.x += body.vx * g.lead();
            home.z += body.vz * g.lead();
            double top = body.y + (leg.hip().y + g.reachUp()) * s;
            double bottom = body.y - g.reachDown() * s;
            double h = body.airborne ? Double.NaN : ground.height(home.x, home.z, top, bottom);
            home.y = Double.isNaN(h) ? body.y : h;
            legs[i].braced = false;
            if (climbing && !body.airborne && body.hide <= 0 && body.sit <= 0) {
                Vector3d wallFoot = climb(world, body, leg, ground, g, s);
                if (wallFoot != null) {
                    home = wallFoot;
                    legs[i].braced = true;
                }
            } else if (leg.brace() && g.brace() > 0 && !body.airborne && body.hide <= 0 && body.sit <= 0) {
                Vector3d wallFoot = brace(world, body, leg, ground, g, s);
                if (wallFoot != null) {
                    home = wallFoot;
                    legs[i].braced = true;
                }
            }
            targets[i] = home;
        }

        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            Vector3d t = targets[i];
            if (!l.placed || horizontal(l.foot, t) > stepDist * 6 || Math.abs(l.foot.y - t.y) > stepDist * 6
                    || body.airborne) {
                l.foot.set(t);
                l.stepping = false;
                l.placed = true;
            }
        }
        seatFeet(body, ground, world, s);
        if (body.airborne) {
            settleBody(body, world, g);
            chains(body);
            return;
        }

        // feet mid-step move on; landing ones plant
        int active = -1;
        float least = 1;
        for (int i = 0; i < legs.length; i++) {
            LegState l = legs[i];
            if (!l.stepping) {
                continue;
            }
            l.to.set(targets[i]);
            l.t += l.dt;
            if (l.t >= 1) {
                l.stepping = false;
                l.foot.set(l.to);
                thump += g.heavy() * 0.05f; // weight: the body sinks a little onto a heavy foot
                if (footfall != null) {
                    footfall.landed(i, l.foot.x, l.foot.y, l.foot.z);
                }
            } else {
                l.foot.set(position(l, 0, g.stepHeight() * s));
                active = skeleton.legs[i].group();
                least = Math.min(least, l.t);
            }
        }

        // which group steps next: the one whose feet lag most, taking turns; with overlap, before the last one lands
        double speed = Math.sqrt(body.vx * body.vx + body.vz * body.vz);
        if (active < 0 || least >= g.overlap()) {
            double best = 0;
            int bestGroup = -1;
            for (int i = 0; i < legs.length; i++) {
                double need = need(i, targets[i], stepDist);
                int grp = skeleton.legs[i].group();
                if (grp == active) {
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
                    if (skeleton.legs[i].group() == bestGroup && need(i, targets[i], stepDist) > 0.35) {
                        start(legs[i], targets[i], stepDist, speed, g);
                    }
                }
            }
        }
        settleBody(body, world, g);
        chains(body);
    }

    /**
     * A braced leg's foot on the wall beside it, or null when no wall is in reach: from the hip straight out to its side
     * (the way its rest foot lies from the body's middle) up to {@code brace} blocks, planted {@code brace_rise} of that
     * distance above the hip, and as far along as its rest foot (plus the step's lead), so the leg spans the gap.
     */
    private static Vector3d brace(Matrix4d world, Body body, RigSkeleton.Leg leg, Ground ground, RigDef.Gait g, float s) {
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
        double d = ground.wall(hip.x, hip.y, hip.z, out.x, out.z, g.brace() * s);
        if (Double.isNaN(d) || d < 0.3 * s) {
            return null;
        }
        return new Vector3d(hip.x + out.x * d, hip.y + d * g.braceRise(), hip.z + out.z * d);
    }

    /**
     * A leg's foot on the wall the body is climbing, or null when none is in reach: the hip turned up with the body's
     * pitch, then straight ahead (the body's facing) to the wall, up to the hip's own height plus the gait's
     * {@code brace} reach. The foot plants where its rest foot would lie along the body, so the legs keep their spread.
     */
    private static Vector3d climb(Matrix4d world, Body body, RigSkeleton.Leg leg, Ground ground, RigDef.Gait g,
            float s) {
        Matrix4d up = new Matrix4d(world).rotateX(body.tiltPitch);
        Vector3d hip = up.transformPosition(new Vector3d(leg.hip().x, leg.hip().y, leg.home().z));
        Vector3d ahead = world.transformDirection(new Vector3d(0, 0, -1)).normalize();
        double reach = (Math.abs(leg.hip().y) + Math.max(g.brace(), 1)) * s;
        double d = ground.wall(hip.x, hip.y, hip.z, ahead.x, ahead.z, reach);
        if (Double.isNaN(d)) {
            return null;
        }
        return new Vector3d(hip.x + ahead.x * d, hip.y, hip.z + ahead.z * d);
    }

    /** Whether the body is pitched up far enough that its legs hold the wall ahead (the gait's climb_tilt). */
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

    private void start(LegState l, Vector3d target, double stepDist, double speed, RigDef.Gait g) {
        l.from.set(l.foot);
        l.to.set(target);
        double d = horizontal(l.foot, target);
        // long strides take a little longer, short shuffles are quick; moving fast, every step is quicker so the
        // feet keep up (a foot may be off the ground while the body covers at most half a step)
        double ticks = g.stepTicks() * Math.min(1.5, Math.max(0.5, d / stepDist));
        if (speed > 1e-3) {
            ticks = Math.min(ticks, 0.5 * stepDist / speed);
        }
        ticks = Math.max(2, ticks);
        l.dt = (float) (1.0 / ticks);
        l.t = 0;
        l.stepping = true;
    }

    private static double horizontal(Vector3d a, Vector3d b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** A stepping foot part way: eased along, lifted in an arc (higher when climbing). */
    private static Vector3d position(LegState l, float extra, double height) {
        float t = Math.min(1, l.t + extra);
        double e = t * t * (3 - 2 * t);
        Vector3d p = new Vector3d(l.from).lerp(l.to, e);
        double climb = Math.max(0, l.to.y - l.from.y);
        p.y += Math.sin(Math.PI * t) * (height + climb * 0.5);
        return p;
    }

    /** Where a foot is drawn this frame. */
    public Vector3d foot(int i, float partial, float scale) {
        LegState l = legs[i];
        if (!l.stepping) {
            return new Vector3d(l.foot);
        }
        return position(l, l.dt * partial, skeleton.def.gait().stepHeight() * scale);
    }

    /** Body height and tilt follow the planted feet, on a spring. */
    private void settleBody(Body body, Matrix4d world, RigDef.Gait g) {
        int n = legs.length;
        if (n == 0) {
            return;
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
            if (legs[i].braced) { // a foot on the wall holds the body up; it doesn't tell where the ground is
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
        float k = g.bodySpring();
        thump *= 0.55f;
        lift += (wantLift - thump - lift) * k;
        pitch += (clamp(wantPitch, max) - pitch) * k;
        roll += (clamp(wantRoll, max) - roll) * k;
    }

    private void chains(Body body) {
        if (Float.isNaN(lastYaw)) {
            lastYaw = body.yaw;
        }
        float turn = (float) Math.toRadians(wrap(body.yaw - lastYaw));
        lastYaw = body.yaw;
        // the body's vertical speed change this tick (its bounce), blocks a tick per tick
        double vy = Double.isNaN(lastY) ? 0 : body.y + lift * body.scale - lastY;
        double accel = vy - lastVy;
        lastY = body.y + lift * body.scale;
        lastVy = vy;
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
