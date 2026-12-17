package com.porcupinestudios.ringbearer.api.rig;

import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Poses a skeleton: body lift and tilt, the look bone, sways and lagging chains by forward kinematics, then the legs by
 * {@link Ik} to their feet. The result is one matrix per bone, bone space (origin at its pivot, rest orientation) to
 * rig space. Used by the server for hitboxes and by the client to draw. Pure maths; unit-tested.
 */
public final class RigPose {
    public final Matrix4f[] bones;
    private final RigSkeleton skeleton;
    private final Ik.Result solved = new Ik.Result();

    public RigPose(RigSkeleton skeleton) {
        this.skeleton = skeleton;
        bones = new Matrix4f[skeleton.count];
        for (int i = 0; i < bones.length; i++) {
            bones[i] = new Matrix4f();
        }
    }

    /**
     * Poses the rig for one frame.
     *
     * @param body the entity, positions interpolated for this frame
     * @param partial how far into the tick (0 on the server)
     * @param ik whether legs reach for their feet (false far away: legs keep their rest pose)
     */
    public RigPose pose(RigState state, RigState.Body body, float partial, boolean ik) {
        RigSkeleton sk = skeleton;
        float lift = RigState.lerp(partial, state.prevLift, state.lift);
        float pitch = RigState.lerp(partial, state.prevPitch, state.pitch);
        float roll = RigState.lerp(partial, state.prevRoll, state.roll);
        float walk = RigState.lerp(partial, state.prevWalk, state.walk);
        float h = body.hide;
        float awake = 1 - h;
        // seated: the body goes back over the seat and sinks onto it on eased curves, the feet staying planted;
        // the lean over the feet peaks near the seated end, so getting up he leans before he lifts
        float sit = Math.max(0, Math.min(1, body.sit));
        float seated = smooth(sit);
        float lean = seatLean(sit);
        float back = smooth(Math.max(0, Math.min(1, (sit - 0.1f) / 0.7f)));
        float sink = smooth(Math.max(0, Math.min(1, (sit - 0.15f) / 0.85f)));
        // an action playing: which two keys it is between and how far (eased); its body offset
        RigSkeleton.Action act = body.action >= 0 && body.action < sk.actions.length ? sk.actions[body.action] : null;
        int ka = -1;
        int kb = -1;
        float kf = 0;
        Vector3f move = new Vector3f();
        if (act != null && act.times().length > 0 && body.actionTime <= act.ticks()) {
            float t = body.actionTime;
            float[] times = act.times();
            int last = times.length - 1;
            if (t <= times[0]) {
                kb = 0;
                kf = times[0] <= 0 ? 1 : smooth(t / times[0]);
            } else if (t >= times[last]) {
                ka = last;
                float span = act.ticks() - times[last];
                kf = span <= 0 ? 0 : smooth((t - times[last]) / span);
            } else {
                for (int k = 0; k < last; k++) {
                    if (t >= times[k] && t <= times[k + 1]) {
                        ka = k;
                        kb = k + 1;
                        float span = times[k + 1] - times[k];
                        kf = span <= 0 ? 1 : smooth((t - times[k]) / span);
                        break;
                    }
                }
            }
            Vector3f ma = ka >= 0 ? act.moves()[ka] : new Vector3f();
            Vector3f mb = kb >= 0 ? act.moves()[kb] : new Vector3f();
            new Vector3f(ma).lerp(mb, kf, move);
        }
        Vector3f c = sk.tiltCentre;
        Matrix4f bodyFrame = new Matrix4f()
                .translation(move.x, lift - sk.hideDrop * h - sk.seatDrop * sink + move.y, -sk.seatBack * back + move.z)
                .translate(c)
                .rotateX(-pitch - body.tiltPitch).rotateZ(roll + body.tiltRoll).translate(-c.x, -c.y, -c.z);
        Quaternionf bodyTurn = bodyFrame.getNormalizedRotation(new Quaternionf());

        Quaternionf[] anim = new Quaternionf[sk.count];
        if (sk.look >= 0 && awake > 0) {
            anim[sk.look] = new Quaternionf().rotateY((float) Math.toRadians(-body.headYaw * awake))
                    .rotateX((float) Math.toRadians(body.headPitch * awake));
        }
        for (RigSkeleton.Sway s : sk.sways) {
            float amount = s.amount() * (1 + (s.walk() - 1) * walk) * awake;
            float a = (float) Math.sin(body.age * s.speed() + s.phase()) * amount;
            Quaternionf q = switch (s.axis()) {
                case 1 -> new Quaternionf().rotationY(-a);
                case 2 -> new Quaternionf().rotationZ(-a);
                default -> new Quaternionf().rotationX(a);
            };
            anim[s.bone()] = anim[s.bone()] == null ? q : anim[s.bone()].mul(q);
        }
        for (int ch = 0; ch < sk.chains.length; ch++) {
            RigSkeleton.Chain chain = sk.chains[ch];
            for (int i = 0; i < chain.bones().length; i++) {
                float yaw = RigState.lerp(partial, state.prevChainYaw[ch][i], state.chainYaw[ch][i]) * awake;
                float bob = RigState.lerp(partial, state.prevChainPitch[ch][i], state.chainPitch[ch][i]) * awake;
                Quaternionf q = new Quaternionf().rotationY(yaw).rotateX(chain.droop() * walk + bob);
                int b = chain.bones()[i];
                anim[b] = anim[b] == null ? q : anim[b].mul(q);
            }
        }

        if (h > 0) {
            for (int b = 0; b < sk.count; b++) {
                if (sk.hidePose[b] != null) {
                    Quaternionf q = new Quaternionf().slerp(sk.hidePose[b], h);
                    anim[b] = anim[b] == null ? q : anim[b].mul(q);
                }
            }
        }

        if (sit > 0) {
            for (int b = 0; b < sk.count; b++) {
                if (sk.seatPose[b] != null) {
                    Quaternionf q = new Quaternionf().slerp(sk.seatPose[b], seated);
                    anim[b] = anim[b] == null ? q : anim[b].mul(q);
                }
                if (sk.risePose[b] != null && lean > 0) {
                    Quaternionf q = new Quaternionf().slerp(sk.risePose[b], lean);
                    anim[b] = anim[b] == null ? q : anim[b].mul(q);
                }
            }
        }

        if (act != null && (ka >= 0 || kb >= 0)) {
            Quaternionf none = new Quaternionf();
            for (int b = 0; b < sk.count; b++) {
                Quaternionf qa = ka >= 0 ? act.poses()[ka][b] : null;
                Quaternionf qb = kb >= 0 ? act.poses()[kb][b] : null;
                if (qa == null && qb == null) {
                    continue;
                }
                // before the first key it comes from no pose, after the last it goes back to none
                Quaternionf q = new Quaternionf(qa == null ? none : qa).slerp(qb == null ? none : qb, kf);
                anim[b] = anim[b] == null ? q : anim[b].mul(q);
            }
        }
        if (body.flinchBone >= 0 && sk.flinchTicks > 0 && body.flinchTime < sk.flinchTicks) {
            // a quick recoil back and a slower settle
            float u = body.flinchTime / sk.flinchTicks;
            float e = smooth(u < 0.2f ? u / 0.2f : 1 - (u - 0.2f) / 0.8f) * sk.flinchAngle;
            for (int b : new int[] {body.flinchBone, sk.flinchBody}) {
                if (b >= 0 && b < sk.count) {
                    Quaternionf q = new Quaternionf().rotationX(b == body.flinchBone ? -e : -e * 0.4f);
                    anim[b] = anim[b] == null ? q : anim[b].mul(q);
                }
            }
        }

        // feet in rig space
        Vector3f[] feet = new Vector3f[sk.legs.length];
        int[] legOfUpper = new int[sk.count];
        int[] legOfLower = new int[sk.count];
        java.util.Arrays.fill(legOfUpper, -1);
        java.util.Arrays.fill(legOfLower, -1);
        if (ik && sk.legs.length > 0) {
            Matrix4d inv = RigState.toWorld(body).invert();
            for (int i = 0; i < sk.legs.length; i++) {
                Vector3d w = state.foot(i, partial, body.scale);
                RigState.LegState l = state.legs[i];
                if (sit > 0 && l.seated) {
                    // the feet move to their seated spots in the first part of sitting down (the last part of getting
                    // up), lifted a little on the way if the seat moves them; with no seat feet they stay planted
                    float f = smooth(Math.min(1, sit * 1.7f));
                    w = new Vector3d(w).lerp(l.seat, f);
                    if (sk.seatFeet.lengthSquared() > 1e-6f) {
                        w.y += Math.sin(Math.PI * f) * 0.1 * body.scale;
                    }
                }
                Vector3d r = inv.transformPosition(w);
                feet[i] = new Vector3f((float) r.x, (float) r.y, (float) r.z);
                legOfUpper[sk.legs[i].upper()] = i;
                legOfLower[sk.legs[i].lower()] = i;
            }
        }

        Vector3f[] knees = new Vector3f[sk.legs.length];
        Quaternionf[] lowerTurn = new Quaternionf[sk.legs.length];
        for (int b = 0; b < sk.count; b++) {
            int p = sk.parent[b];
            Matrix4f m = bones[b];
            if (legOfLower[b] >= 0 && knees[legOfLower[b]] != null) {
                int li = legOfLower[b];
                m.translation(knees[li]).rotate(lowerTurn[li]).rotate(sk.legs[li].lowerRest());
                continue;
            }
            if (p < 0) {
                m.set(sk.body < 0 || sk.body == b ? bodyFrame : new Matrix4f()).translate(sk.pivot[b]);
            } else {
                m.set(bones[p]).translate(new Vector3f(sk.pivot[b]).sub(sk.pivot[p]));
            }
            m.rotate(sk.rest[b]);
            if (anim[b] != null) {
                m.rotate(anim[b]);
            }
            int li = legOfUpper[b];
            if (li >= 0) {
                RigSkeleton.Leg leg = sk.legs[li];
                Vector3f hip = m.getTranslation(new Vector3f());
                Vector3f pole = bodyTurn.transform(new Vector3f(leg.pole()));
                Ik.solve(hip, feet[li], leg.l1(), leg.l2(), pole, leg.hip(), leg.knee(), leg.foot(), leg.pole(),
                        solved);
                // the upper bone's rest orientation is its rest-world rotation; IK turns it from there
                m.translation(hip).rotate(new Quaternionf(solved.upper)).rotate(leg.upperRest());
                knees[li] = new Vector3f(solved.knee);
                lowerTurn[li] = new Quaternionf(solved.lower);
            }
        }
        return this;
    }

    /** The lean over the feet while sitting down or getting up: 0 standing and seated, 1 at {@code sit} 0.65. */
    static float seatLean(float sit) {
        float t = sit < 0.65f ? sit / 0.65f * 0.5f : 0.5f + (sit - 0.65f) / 0.35f * 0.5f;
        return (float) Math.sin(Math.PI * Math.max(0, Math.min(1, t)));
    }

    static float smooth(float t) {
        return t * t * (3 - 2 * t);
    }

    /** A point given in a bone's space (offset from its pivot, rig blocks) in rig space now. */
    public Vector3f point(int bone, Vector3f local) {
        return bones[bone].transformPosition(new Vector3f(local));
    }
}
