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
    /** Each leg's knee direction last pose (rig space, across the hip-foot line), so a knee never flips over. */
    private Vector3f[] lastBend;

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
        float acting = 0; // how far into the action's poses (0 none, 1 between its keys): the carry gives way to it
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
            acting = ka < 0 ? kf : kb < 0 ? 1 - kf : 1;
            Vector3f ma = ka >= 0 ? act.moves()[ka] : new Vector3f();
            Vector3f mb = kb >= 0 ? act.moves()[kb] : new Vector3f();
            new Vector3f(ma).lerp(mb, kf, move);
        }
        if (body.stanceBlend != null) { // a stance's body shift (a crouch), eased with its pose
            for (int st = 0; st < body.stanceBlend.length && st < sk.stanceMove.length; st++) {
                float w = smooth(body.stanceBlend[st] * (1 - seated));
                if (w > 0) {
                    move.fma(w, sk.stanceMove[st]);
                }
            }
        }
        Vector3f c = sk.tiltCentre;
        float off = RigState.lerp(partial, state.prevStandoff, state.standoff); // held off a wall it climbs
        float surge = RigState.lerp(partial, state.prevSurge, state.surge); // its weight on its grips, climbing
        Matrix4f bodyFrame = new Matrix4f()
                .translation(move.x + state.standoffDir.x * off + RigState.lerp(partial, state.prevShiftX, state.shiftX)
                        + state.surgeDir.x * surge, lift - sk.hideDrop * h - sk.seatDrop * sink + move.y + state.standoffDir.y * off
                        + state.surgeDir.y * surge, -sk.seatBack * back + move.z + state.standoffDir.z * off + state.surgeDir.z * surge)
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
                float clear = RigState.lerp(partial, state.prevChainClear[ch][i], state.chainClear[ch][i]);
                float aside = RigState.lerp(partial, state.prevChainClearYaw[ch][i], state.chainClearYaw[ch][i]);
                Quaternionf q = new Quaternionf().rotationY(yaw + aside).rotateX(chain.droop() * walk + bob + clear);
                int b = chain.bones()[i];
                anim[b] = anim[b] == null ? q : anim[b].mul(q);
            }
        }

        float carried = awake * (1 - seated) * (1 - acting);
        if (carried > 0) {
            for (int b = 0; b < sk.count; b++) {
                if (sk.carryPose[b] != null) {
                    Quaternionf q = new Quaternionf().slerp(sk.carryPose[b], carried);
                    anim[b] = anim[b] == null ? q : anim[b].mul(q);
                }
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

        if (body.stanceBlend != null) {
            for (int st = 0; st < body.stanceBlend.length && st < sk.stancePose.length; st++) {
                float w = body.stanceBlend[st] * (1 - seated);
                if (w <= 0) {
                    continue;
                }
                for (int b = 0; b < sk.count; b++) {
                    if (sk.stancePose[st][b] != null) {
                        Quaternionf q = new Quaternionf().slerp(sk.stancePose[st][b], smooth(w));
                        anim[b] = anim[b] == null ? q : anim[b].mul(q);
                    }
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
                Vector3f pole = steadyPole(li, hip, feet[li], bodyTurn.transform(new Vector3f(leg.pole())));
                Ik.solve(hip, feet[li], leg.l1(), leg.l2(), pole, leg.hip(), leg.knee(), leg.foot(), leg.pole(),
                        solved);
                Vector3f bent = new Vector3f(solved.knee).sub(hip);
                Vector3f along = new Vector3f(feet[li]).sub(hip);
                if (along.lengthSquared() > 1e-8f) {
                    along.normalize();
                    bent.sub(new Vector3f(along).mul(bent.dot(along)));
                }
                if (bent.lengthSquared() > 1e-8f) {
                    lastBend[li] = bent.normalize();
                }
                // the upper bone's rest orientation is its rest-world rotation; IK turns it from there
                m.translation(hip).rotate(new Quaternionf(solved.upper)).rotate(leg.upperRest());
                knees[li] = new Vector3f(solved.knee);
                lowerTurn[li] = new Quaternionf(solved.lower);
            }
        }
        return this;
    }

    /**
     * The knee's pole, kept from flipping. A two-bone IK puts the knee on the pole's side of the hip-foot line; when the
     * foot swings to where that line runs nearly along the pole (a leg reaching up a wall, or out to the side, with the
     * pole pointing that way) the side the pole falls on is decided by a hair and the knee flips from frame to frame.
     * As the pole's part across the line gets small, this hands over to the side the knee was on last time (a standard
     * pole-vector fix: keep the bend plane continuous rather than recompute it from scratch).
     */
    private Vector3f steadyPole(int li, Vector3f hip, Vector3f foot, Vector3f pole) {
        if (lastBend == null || lastBend.length != skeleton.legs.length) {
            lastBend = new Vector3f[skeleton.legs.length];
        }
        Vector3f u = new Vector3f(foot).sub(hip);
        Vector3f last = lastBend[li];
        if (u.lengthSquared() < 1e-8f || last == null) {
            return pole;
        }
        u.normalize();
        float len = pole.length();
        Vector3f across = new Vector3f(pole).sub(new Vector3f(u).mul(pole.dot(u)));
        float share = len < 1e-6f ? 0 : across.length() / len; // 1: pole square to the leg, 0: along it
        Vector3f keep = new Vector3f(last).sub(new Vector3f(u).mul(last.dot(u)));
        if (keep.lengthSquared() < 1e-8f) {
            return pole;
        }
        keep.normalize();
        if (across.lengthSquared() > 1e-8f) {
            across.normalize();
        }
        float w = Math.max(0, Math.min(1, (share - 0.25f) / 0.45f)); // under 0.25 all memory, over 0.7 all pole
        // a folded leg (foot near its hip) turns its hip-foot line fast for the least move of the foot, and a pole
        // projected square to that line swings the knee round with it; folded, the knee keeps the side it had
        float reach = new Vector3f(foot).sub(hip).length() / reachOf(li);
        w *= smooth(Math.max(0, Math.min(1, (reach - FOLDED) / 0.3f)));
        Vector3f want = new Vector3f(keep).mul(1 - w).add(across.mul(w));
        if (want.lengthSquared() < 1e-8f) {
            return keep;
        }
        want.normalize();
        // the knee's side turns about the hip-foot line at most KNEE_TURN a pose, however the pole moved: a knee
        // crossing to the leg's other side sweeps round it over several frames instead of snapping there (231 of the
        // rough course's 381 big knee jolts were the knee jumping sides while its foot moved smoothly)
        float cos = Math.max(-1, Math.min(1, keep.dot(want)));
        float angle = (float) Math.acos(cos);
        if (angle <= KNEE_TURN) {
            return want;
        }
        Vector3f side = new Vector3f(u).cross(keep); // keep turned a quarter turn about the leg line
        float sign = side.dot(want) >= 0 ? 1 : -1;
        return new Vector3f(keep).mul((float) Math.cos(KNEE_TURN)).add(side.mul(sign * (float) Math.sin(KNEE_TURN)));
    }

    /** Under this share of its length a leg counts as folded and its knee keeps its side. */
    private static final float FOLDED = 0.3f;

    private float reachOf(int li) {
        RigSkeleton.Leg leg = skeleton.legs[li];
        return Math.max(1e-4f, leg.l1() + leg.l2()); // rig space: the scale is in the body frame
    }

    /** How far a knee's side may turn about its leg in one pose, radians. */
    private static final float KNEE_TURN = (float) Math.toRadians(12);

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
