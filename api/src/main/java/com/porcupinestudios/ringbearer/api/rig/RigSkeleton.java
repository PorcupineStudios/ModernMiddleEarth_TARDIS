package com.porcupinestudios.ringbearer.api.rig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A {@link RigDef} compiled for posing: bones in parent-first order with their rest transforms in rig space.
 *
 * <p>Rig space: blocks at scale 1, origin on the ground under the entity, y up, +z the way it faces, x as the model's
 * x. A model pixel point {@code (x, y, z)} is {@code (x / 16, (24 - y) / 16, -z / 16)} there; this is exactly where
 * Minecraft's living renderer draws it (its flips and 180 degree turn). World = translate(entity) x rotateY(-yaw) x
 * scale x rig space.
 */
public final class RigSkeleton {
    public final RigDef def;
    public final int count;
    public final String[] names;
    public final int[] parent;
    /** Absolute pivots in rig space (unrotated, as written). */
    public final Vector3f[] pivot;
    /** Each bone's own rest rotation. */
    public final Quaternionf[] rest;
    /** Rest pose with no animation: bone space (origin at the pivot) to rig space. */
    public final Matrix4f[] restWorld;
    public final RigDef.Bone[] bones;
    private final Map<String, Integer> index = new HashMap<>();
    /** The bone that carries the body tilt; -1 = every root. */
    public final int body;
    public final int look;
    public final Leg[] legs;
    public final Sway[] sways;
    public final Chain[] chains;
    public final Part[] parts;
    /** Body tilt: centre of the hips, and which legs are front/back/left/right (for pitch and roll). */
    public final Vector3f tiltCentre = new Vector3f();
    public final float frontBackZ;
    public final float leftRightX;
    /** Hide pose: each bone's extra turn when fully hidden (null = none), and how far it sinks (rig blocks). */
    public final Quaternionf[] hidePose;
    /** Per bone, how it is carried on top of its rest rotation ({@code RigDef.Bone.carry}); null where it isn't. */
    public final Quaternionf[] carryPose;
    public final float hideDrop;
    /**
     * Seat pose (null = none): each bone's extra turn seated and half way up (the lean), how far the body sinks
     * (rig blocks), where the feet go (rig blocks from where they stand: x away from the middle, z forward) and how
     * far under the seat they look for the floor.
     */
    public final Quaternionf[] seatPose;
    /** Per leg: where its foot is held when a stance lifts it (rig space), or null to tuck it as a stump. */
    public final Vector3f[] legTuck;
    /** The stances ({@link RigDef.Stance}) by index: names, the legs each lifts, its pose per bone, its ease ticks. */
    public final String[] stanceNames;
    public final boolean[][] stanceLifted;
    public final Quaternionf[][] stancePose;
    public final int[] stanceTicks;
    /** Per stance: the body's shift (rig blocks). */
    public final Vector3f[] stanceMove;
    public final Quaternionf[] risePose;
    public final float seatDrop;
    public final float seatBack;
    public final Vector3f seatFeet;
    public final float seatReach;
    private RigVoxels voxels;
    /** Keyframed actions, in name order; {@link #action(String)} finds one's index. */
    public final Action[] actions;
    private final Map<String, Integer> actionIndex = new HashMap<>();
    /** Flinch: recoil in radians, how long it lasts, the body bone that recoils with any part (-1 = none). */
    public final float flinchAngle;
    public final int flinchTicks;
    public final int flinchBody;

    /** How far any bone or foot reaches from the origin at rest (rig blocks), for render culling. */
    public final float reach;

    /** A compiled leg; rest points in rig space. {@code home} is where the foot plants at rest (on the ground). */
    /** How many leg groups take turns, and the share of the gait cycle each foot stands ({@code RigDef.Motion}). */
    public final int groupCount;
    public final float duty;
    /** The farthest rest foot from the middle across the ground, blocks at scale 1 (how fast feet swing in a turn). */
    public final float legReach;
    /** How far ahead of the middle its farthest bone pivot reaches at rest (rig blocks): where its head ends. */
    public final float front;
    /** How high its highest bone pivot stands at rest (rig blocks): the head's height, for the headroom it needs. */
    public final float top;

    public record Leg(int upper, int lower, Vector3f hip, Vector3f knee, Vector3f foot, Vector3f footLocal, float l1,
            float l2, Vector3f pole, Quaternionf upperRest, Quaternionf lowerRest, int group, Vector3f home,
            boolean brace, float phase) {}

    public record Sway(int bone, int axis, float amount, float speed, float phase, float walk) {}

    /**
     * {@code follow}: 0 to 1, how much the chain lies along the path its root took (follow the leader) rather than
     * lagging behind turns; {@code clear}: how far (blocks at scale 1, 0 = never) the chain bends to keep its joints
     * and tip off the ground and out of walls; {@code points}: its joints then its tip in rig space at rest.
     */
    public record Chain(int[] bones, float drag, float stiffness, float droop, float wobble, float bounce, float clear,
            float follow, float hug, float conform, float anticipate, Vector3f[] points) {}

    /**
     * A compiled action: key times, each key's turn per bone (null = none), its body offset (rig blocks), cues with
     * their point in rig space.
     */
    public record Action(String name, int ticks, float[] times, Quaternionf[][] poses, Vector3f[] moves, float[] cueTimes,
            float[] cueShake, Vector3f[] cueAt, boolean lock) {}

    /** A hitbox: {@code local} is its centre in its bone's space. */
    public record Part(String name, int bone, Vector3f local, float width, float height, float damage,
            boolean solid) {}

    public RigSkeleton(RigDef def) {
        this.def = def;
        List<String> order = order(def.bones());
        count = order.size();
        names = order.toArray(new String[0]);
        for (int i = 0; i < count; i++) {
            index.put(names[i], i);
        }
        parent = new int[count];
        pivot = new Vector3f[count];
        rest = new Quaternionf[count];
        restWorld = new Matrix4f[count];
        bones = new RigDef.Bone[count];
        for (int i = 0; i < count; i++) {
            RigDef.Bone b = def.bones().get(names[i]);
            bones[i] = b;
            int p = b.parent().map(index::get).orElse(-1);
            parent[i] = p < i ? p : -1;
            pivot[i] = point(b.pivot());
            rest[i] = rotation(b.rotation());
            Matrix4f m = parent[i] < 0 ? new Matrix4f() : new Matrix4f(restWorld[parent[i]]);
            Vector3f off = parent[i] < 0 ? new Vector3f(pivot[i]) : new Vector3f(pivot[i]).sub(pivot[parent[i]]);
            restWorld[i] = m.translate(off).rotate(rest[i]);
        }
        body = def.body().map(this::bone).orElse(-1);
        look = def.look().map(this::bone).orElse(-1);

        List<Leg> legList = new ArrayList<>();
        List<Float> phaseList = new ArrayList<>();
        List<Vector3f> tuckList = new ArrayList<>();
        float reachMax = 0;
        for (RigDef.Leg l : def.legs()) {
            int u = bone(l.upper());
            int lo = bone(l.lower());
            if (u < 0 || lo < 0) {
                continue;
            }
            Vector3f hip = restWorld[u].getTranslation(new Vector3f());
            Vector3f knee = restWorld[lo].getTranslation(new Vector3f());
            Vector3f footLocal = dir(l.foot().get(0) - bones[lo].pivot().get(0),
                    l.foot().get(1) - bones[lo].pivot().get(1), l.foot().get(2) - bones[lo].pivot().get(2));
            Vector3f foot = restWorld[lo].transformPosition(new Vector3f(footLocal));
            Vector3f pole;
            if (l.bend().isPresent()) {
                List<Float> b = l.bend().get();
                pole = dir(b.get(0), b.get(1), b.get(2)).normalize();
            } else {
                pole = new Vector3f(knee).sub(new Vector3f(hip).add(foot).mul(0.5f));
                if (pole.lengthSquared() < 1e-6f) {
                    pole.set(0, 1, 0);
                }
                pole.normalize();
            }
            Quaternionf ur = restWorld[u].getNormalizedRotation(new Quaternionf());
            Quaternionf lr = restWorld[lo].getNormalizedRotation(new Quaternionf());
            Vector3f home = new Vector3f(hip.x + (foot.x - hip.x) * l.spread(), 0,
                    hip.z + (foot.z - hip.z) * l.spread());
            legList.add(new Leg(u, lo, hip, knee, foot, footLocal, hip.distance(knee), knee.distance(foot), pole, ur,
                    lr, l.group(), home, l.brace(), 0));
            phaseList.add(l.phase().orElse(Float.NaN));
            tuckList.add(l.tuck().map(RigSkeleton::point).orElse(null));
            reachMax = Math.max(reachMax, Math.max(foot.length(), home.length()));
        }
        // the gait cycle: each leg lifts at its phase; unset, its group's turn, groups evenly spaced in number order
        java.util.TreeSet<Integer> groups = new java.util.TreeSet<>();
        for (Leg l : legList) {
            groups.add(l.group());
        }
        List<Integer> groupOrder = new ArrayList<>(groups);
        for (int i = 0; i < legList.size(); i++) {
            Leg l = legList.get(i);
            float ph = phaseList.get(i);
            if (Float.isNaN(ph)) {
                ph = groupOrder.indexOf(l.group()) / (float) Math.max(1, groupOrder.size());
            }
            ph -= (float) Math.floor(ph);
            legList.set(i, new Leg(l.upper(), l.lower(), l.hip(), l.knee(), l.foot(), l.footLocal(), l.l1(), l.l2(),
                    l.pole(), l.upperRest(), l.lowerRest(), l.group(), l.home(), l.brace(), ph));
        }
        groupCount = Math.max(1, groupOrder.size());
        legTuck = tuckList.toArray(new Vector3f[0]);
        List<String> stances = new ArrayList<>(new java.util.TreeSet<>(def.stances().keySet()));
        stanceNames = stances.toArray(new String[0]);
        stanceLifted = new boolean[stanceNames.length][legList.size()];
        stancePose = new Quaternionf[stanceNames.length][count];
        stanceTicks = new int[stanceNames.length];
        stanceMove = new Vector3f[stanceNames.length];
        for (int s = 0; s < stanceNames.length; s++) {
            RigDef.Stance st = def.stances().get(stanceNames[s]);
            stanceTicks[s] = Math.max(1, st.ticks());
            stanceMove[s] = new Vector3f(st.move().get(0) / 16f, -st.move().get(1) / 16f, -st.move().get(2) / 16f);
            for (String up : st.lifted()) {
                int b = bone(up);
                for (int k = 0; k < legList.size(); k++) {
                    if (legList.get(k).upper() == b) {
                        stanceLifted[s][k] = true;
                    }
                }
            }
            for (var e : st.pose().entrySet()) {
                int b = bone(e.getKey());
                if (b >= 0) {
                    stancePose[s][b] = rotation(e.getValue());
                }
            }
        }
        float far = 0;
        for (Leg l : legList) {
            far = Math.max(far, (float) Math.hypot(l.home().x, l.home().z));
        }
        legReach = far;
        float ahead = 0;
        float high = 0;
        for (int i = 0; i < count; i++) {
            ahead = Math.max(ahead, pivot[i].z);
            high = Math.max(high, pivot[i].y);
        }
        front = ahead;
        top = high;
        RigDef.Gait gait = def.gait();
        duty = gait.motion().duty() > 0 ? Math.min(0.95f, gait.motion().duty())
                : 1 - Math.min(0.5f, 1 / (groupCount * Math.max(0.1f, gait.overlap())));
        legs = legList.toArray(new Leg[0]);

        List<Sway> swayList = new ArrayList<>();
        for (RigDef.Sway s : def.sways()) {
            int b = bone(s.bone());
            if (b >= 0) {
                int axis = switch (s.axis()) {
                    case "y" -> 1;
                    case "z" -> 2;
                    default -> 0;
                };
                swayList.add(new Sway(b, axis, (float) Math.toRadians(s.amount()), s.speed(), s.phase(), s.walk()));
            }
        }
        sways = swayList.toArray(new Sway[0]);

        // a chain's tip is found among what hangs off its last bone, but not legs or other chains (a head's front legs
        // or antennae): those move on their own, and a foot below the head made the neck test the ground at its feet
        notTip = new boolean[count];
        for (Leg l : legs) {
            notTip[l.upper()] = true;
            notTip[l.lower()] = true;
        }
        for (RigDef.Chain c : def.chains()) {
            for (String n : c.bones()) {
                int b = bone(n);
                if (b >= 0) {
                    notTip[b] = true;
                }
            }
        }
        List<Chain> chainList = new ArrayList<>();
        for (RigDef.Chain c : def.chains()) {
            int[] ids = c.bones().stream().mapToInt(this::bone).filter(b -> b >= 0).toArray();
            if (ids.length > 0) {
                chainList.add(new Chain(ids, c.drag(), c.stiffness(), (float) Math.toRadians(c.droop()), c.wobble(),
                        (float) Math.toRadians(c.bounce()), c.clear(), c.follow(), c.hug(), c.conform(), c.anticipate(), chainPoints(ids, c.follow() > 0)));
            }
        }
        chains = chainList.toArray(new Chain[0]);

        List<Part> partList = new ArrayList<>();
        for (RigDef.Part p : def.parts()) {
            int b = bone(p.bone());
            if (b < 0) {
                continue;
            }
            Vector3f local = dir(p.center().get(0) - bones[b].pivot().get(0),
                    p.center().get(1) - bones[b].pivot().get(1), p.center().get(2) - bones[b].pivot().get(2));
            partList.add(new Part(p.name(), b, local, p.width(), p.height(), p.damage(), p.solid()));
            reachMax = Math.max(reachMax, restWorld[b].transformPosition(new Vector3f(local)).length()
                    + Math.max(p.width(), p.height()));
        }
        parts = partList.toArray(new Part[0]);

        float fz = 0;
        float lx = 0;
        if (legs.length > 0) {
            float minZ = Float.MAX_VALUE;
            float maxZ = -Float.MAX_VALUE;
            float minX = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            for (Leg l : legs) {
                tiltCentre.add(l.hip);
                minZ = Math.min(minZ, l.foot.z);
                maxZ = Math.max(maxZ, l.foot.z);
                minX = Math.min(minX, l.foot.x);
                maxX = Math.max(maxX, l.foot.x);
            }
            tiltCentre.div(legs.length);
            fz = maxZ - minZ;
            lx = maxX - minX;
        } else if (body >= 0) {
            tiltCentre.set(pivot[body]);
        }
        frontBackZ = fz;
        leftRightX = lx;
        for (int i = 0; i < count; i++) {
            reachMax = Math.max(reachMax, restWorld[i].getTranslation(new Vector3f()).length() + 1);
        }
        reach = reachMax;
        carryPose = new Quaternionf[count];
        for (int i = 0; i < count; i++) {
            List<Float> cr = bones[i].carry();
            if (cr.get(0) != 0 || cr.get(1) != 0 || cr.get(2) != 0) {
                carryPose[i] = rotation(cr);
            }
        }
        hidePose = new Quaternionf[count];
        float drop = 0;
        if (def.hide().isPresent()) {
            def.hide().get().pose().forEach((name, deg) -> {
                int b = bone(name);
                if (b >= 0) {
                    hidePose[b] = rotation(deg);
                }
            });
            drop = def.hide().get().drop() / 16f;
        }
        hideDrop = drop;
        seatPose = new Quaternionf[count];
        risePose = new Quaternionf[count];
        RigDef.Seat seat = def.seat().orElse(null);
        if (seat != null) {
            seat.pose().forEach((name, deg) -> {
                int b = bone(name);
                if (b >= 0) {
                    seatPose[b] = rotation(deg);
                }
            });
            seat.rise().forEach((name, deg) -> {
                int b = bone(name);
                if (b >= 0) {
                    risePose[b] = rotation(deg);
                }
            });
        }
        seatDrop = seat == null ? 0 : seat.drop() / 16f;
        seatBack = seat == null ? 0 : seat.back() / 16f;
        seatFeet = seat == null ? new Vector3f() : new Vector3f(seat.feet().get(0) / 16f, -seat.feet().get(1) / 16f,
                -seat.feet().get(2) / 16f);
        seatReach = seat == null ? 0 : seat.reach();

        List<String> actionNames = new ArrayList<>(def.actions().keySet());
        java.util.Collections.sort(actionNames);
        actions = new Action[actionNames.size()];
        for (int a = 0; a < actions.length; a++) {
            RigDef.Action d = def.actions().get(actionNames.get(a));
            List<RigDef.Key> keys = new ArrayList<>(d.keys());
            keys.sort(java.util.Comparator.comparingDouble(RigDef.Key::t));
            float[] times = new float[keys.size()];
            Quaternionf[][] poses = new Quaternionf[keys.size()][count];
            Vector3f[] moves = new Vector3f[keys.size()];
            for (int k = 0; k < keys.size(); k++) {
                RigDef.Key key = keys.get(k);
                times[k] = key.t();
                Quaternionf[] pose = poses[k];
                key.pose().forEach((name, deg) -> {
                    int b = bone(name);
                    if (b >= 0) {
                        pose[b] = rotation(deg);
                    }
                });
                moves[k] = new Vector3f(key.move().get(0) / 16f, -key.move().get(1) / 16f, -key.move().get(2) / 16f);
            }
            int n = d.cues().size();
            float[] cueTimes = new float[n];
            float[] cueShake = new float[n];
            Vector3f[] cueAt = new Vector3f[n];
            for (int c = 0; c < n; c++) {
                cueTimes[c] = d.cues().get(c).t();
                cueShake[c] = d.cues().get(c).shake();
                cueAt[c] = point(d.cues().get(c).at());
            }
            actions[a] = new Action(actionNames.get(a), Math.max(1, d.ticks()), times, poses, moves, cueTimes, cueShake,
                    cueAt, d.lock());
            actionIndex.put(actionNames.get(a), a);
        }
        RigDef.Flinch fl = def.flinch().orElse(null);
        flinchAngle = fl == null ? 0 : (float) Math.toRadians(fl.degrees());
        flinchTicks = fl == null ? 0 : Math.max(1, fl.ticks());
        flinchBody = fl == null ? -1 : fl.bodyBone().map(this::bone).orElse(-1);
    }

    /** An action's index by name, or -1. */
    public int action(String name) {
        Integer i = actionIndex.get(name);
        return i == null ? -1 : i;
    }

    /** The blocks it hides as (made once per rig). */
    public RigVoxels voxels() {
        if (voxels == null) {
            voxels = RigVoxels.of(this);
        }
        return voxels;
    }

    /** A stance's index by name, or -1. */
    public int stance(String name) {
        for (int i = 0; i < stanceNames.length; i++) {
            if (stanceNames[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /** A bone's index, -1 if there is none of that name. */
    public int bone(String name) {
        Integer i = index.get(name);
        return i == null ? -1 : i;
    }

    /** Model pixels (absolute) to rig space. */
    /**
     * A chain's joints, then its tip: the bone pivot below its last bone farthest from it, or for a following chain
     * farthest along its last segment (from the last bone's parent for a one-bone chain) and moved onto the segment's
     * line side to side (a tail fan's corner off to one side made it bend its tip); with none, one more segment on.
     */
    private boolean[] notTip;

    private Vector3f[] chainPoints(int[] ids, boolean onLine) {
        Vector3f[] pts = new Vector3f[ids.length + 1];
        for (int i = 0; i < ids.length; i++) {
            pts[i] = new Vector3f(pivot[ids[i]]);
        }
        int last = ids[ids.length - 1];
        Vector3f from = ids.length > 1 ? pts[ids.length - 2] : parent[last] >= 0 ? pivot[parent[last]] : new Vector3f();
        Vector3f dir = new Vector3f(pivot[last]).sub(from);
        float len = dir.length();
        if (len < 1e-4f) {
            dir.set(0, 0, 1);
            len = 1;
        } else {
            dir.div(len);
        }
        float far = 0;
        Vector3f tip = null;
        for (int b = 0; b < count; b++) {
            boolean own = true; // not on a leg or another chain on the way up to the last bone
            for (int p = b; p >= 0 && p != last; p = parent[p]) {
                own &= !notTip[p];
            }
            if (!own) {
                continue;
            }
            for (int p = parent[b]; p >= 0; p = parent[p]) {
                if (p == last) {
                    // a following chain's tip is the pivot farthest along it, any other's the farthest away (a
                    // head's lowest-hanging jaw, which keeps the whole head clear)
                    float along = onLine ? new Vector3f(pivot[b]).sub(pivot[last]).dot(dir)
                            : pivot[b].distance(pivot[last]);
                    if (along > far) {
                        far = along;
                        tip = new Vector3f(pivot[b]);
                    }
                    break;
                }
            }
        }
        if (tip == null || far < 0.3f * len) {
            pts[ids.length] = new Vector3f(dir).mul(len).add(pivot[last]);
        } else {
            if (onLine) {
                tip.x = pivot[last].x + dir.x * far;
            }
            pts[ids.length] = tip;
        }
        return pts;
    }

    public static Vector3f point(List<Float> p) {
        return new Vector3f(p.get(0) / 16f, (24f - p.get(1)) / 16f, -p.get(2) / 16f);
    }

    /** A model pixel offset to rig space. */
    public static Vector3f dir(float x, float y, float z) {
        return new Vector3f(x / 16f, -y / 16f, -z / 16f);
    }

    /** A model rotation (degrees, Minecraft's z-y-x order) in rig space: the y and z turns flip with the axes. */
    public static Quaternionf rotation(List<Float> deg) {
        return new Quaternionf().rotationZYX((float) Math.toRadians(-deg.get(2)), (float) Math.toRadians(-deg.get(1)),
                (float) Math.toRadians(deg.get(0)));
    }

    /** Bone names with every parent before its children; bones with a missing parent become roots. */
    private static List<String> order(Map<String, RigDef.Bone> bones) {
        List<String> out = new ArrayList<>();
        List<String> left = new ArrayList<>(bones.keySet());
        left.sort(String::compareTo); // a stable order whatever map the codec made
        while (!left.isEmpty()) {
            boolean moved = false;
            for (int i = 0; i < left.size(); i++) {
                String n = left.get(i);
                String p = bones.get(n).parent().orElse(null);
                if (p == null || !bones.containsKey(p) || out.contains(p)) {
                    out.add(n);
                    left.remove(i--);
                    moved = true;
                }
            }
            if (!moved) { // a loop: break it
                out.add(left.remove(0));
            }
        }
        return out;
    }

    /** Whether a bone's parent was named but missing or looped (it was made a root). */
    public boolean orphan(int b) {
        return parent[b] < 0 && bones[b].parent().isPresent();
    }
}
