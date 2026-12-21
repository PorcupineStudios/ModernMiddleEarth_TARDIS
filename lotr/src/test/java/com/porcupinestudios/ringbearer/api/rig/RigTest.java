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
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Kept in the LOTR mod (same package as the rig, in the API) because it checks LOTR's shipped rigs and boss data too.
 * The rig maths: IK lengths and reach, rest pose, stepping in turns, and the body following the ground. */
class RigTest {
    /** An eight-legged body like LOTR's spider: hips at y 17, femur 10 px out, tibia 7 px down to the ground. */
    static RigDef spider() {
        Map<String, RigDef.Bone> bones = new LinkedHashMap<>();
        List<RigDef.Leg> legs = new ArrayList<>();
        bones.put("thorax", new RigDef.Bone(Optional.empty(), List.of(0f, 17f, 0f), List.of(0f, 0f, 0f), List.of()));
        float[] spread = { 45f, 22.5f, -22.5f, -45f };
        float[] z = { 2f, 1f, 0f, -1f };
        for (int i = 0; i < 4; i++) {
            for (int side = 0; side < 2; side++) {
                int n = i * 2 + side + 1;
                float sx = side == 0 ? -1 : 1;
                String up = "leg" + n;
                String lo = "leg" + n + "_lower";
                bones.put(up, new RigDef.Bone(Optional.of("thorax"), List.of(4 * sx, 17f, z[i]),
                        List.of(0f, spread[i] * sx, 0f), List.of()));
                bones.put(lo, new RigDef.Bone(Optional.of(up), List.of(14 * sx, 17f, z[i]), List.of(0f, 0f, 0f),
                        List.of()));
                // alternating tetrapods: L1 R2 L3 R4 / R1 L2 R3 L4
                legs.add(new RigDef.Leg(up, lo, List.of(14 * sx, 24f, z[i]), (i + side) % 2, Optional.empty(), 1f, false, Optional.empty()));
            }
        }
        return new RigDef(List.of(), List.of(64, 32), 1f, Optional.empty(), bones, Optional.of("thorax"),
                Optional.empty(), legs, RigDef.Gait.DEFAULT, List.of(), List.of(), List.of(), Optional.empty(),
                Optional.empty(), java.util.Map.of(), Optional.empty());
    }

    static final RigState.Ground FLAT = (x, z, top, bottom) -> 0 <= top && 0 >= bottom ? 0 : Double.NaN;

    @Test
    void ikReachesAndKeepsBoneLengths() {
        Vector3f hip = new Vector3f(0, 1, 0);
        Vector3f restKnee = new Vector3f(0.6f, 1, 0);
        Vector3f restFoot = new Vector3f(0.6f, 0.5f, 0);
        Vector3f pole = new Vector3f(0, 1, 0);
        Ik.Result r = Ik.solve(hip, new Vector3f(0.5f, 0.2f, 0.3f), 0.6f, 0.5f, pole, hip, restKnee, restFoot, pole,
                new Ik.Result());
        assertEquals(0.6f, r.knee.distance(hip), 1e-4f);
        assertEquals(0.5f, r.foot.distance(r.knee), 1e-4f);
        assertEquals(0f, r.foot.distance(new Vector3f(0.5f, 0.2f, 0.3f)), 1e-4f);
        Vector3f mid = new Vector3f(hip).add(r.foot).mul(0.5f);
        assertTrue(new Vector3f(r.knee).sub(mid).dot(pole) > 0, "knee bends towards the pole (up)");
        // the turns carry each rest bone onto its new direction
        Vector3f d1 = r.upper.transform(new Vector3f(restKnee).sub(hip));
        assertEquals(0f, d1.distance(new Vector3f(r.knee).sub(hip)), 1e-4f);
        Vector3f d2 = r.lower.transform(new Vector3f(restFoot).sub(restKnee));
        assertEquals(0f, d2.distance(new Vector3f(r.foot).sub(r.knee)), 1e-4f);
    }

    @Test
    void ikStretchesTowardsTargetsOutOfReach() {
        Vector3f hip = new Vector3f();
        Vector3f pole = new Vector3f(0, 1, 0);
        Ik.Result r = Ik.solve(hip, new Vector3f(5, 0, 0), 1, 1, pole, hip, new Vector3f(1, 0, 0),
                new Vector3f(1, -1, 0), pole, new Ik.Result());
        assertEquals(2f, r.foot.length(), 1e-2f);
        assertEquals(1f, r.foot.normalize().x, 1e-3f);
    }

    @Test
    void restPoseMatchesTheModel() {
        RigSkeleton sk = new RigSkeleton(spider());
        RigState state = new RigState(sk);
        RigState.Body body = new RigState.Body();
        state.tick(body, FLAT, null);
        RigPose pose = new RigPose(sk).pose(state, body, 0, true);
        for (RigSkeleton.Leg leg : sk.legs) {
            Vector3f foot = pose.point(leg.lower(), leg.footLocal());
            assertEquals(0f, foot.distance(leg.foot()), 2e-3f, "foot on its rest spot");
            Vector3f knee = pose.bones[leg.lower()].getTranslation(new Vector3f());
            assertEquals(0f, knee.distance(leg.knee()), 2e-3f, "knee at rest");
            assertEquals(0f, leg.foot().y, 1e-6f);
        }
        assertEquals(1, sk.parent[sk.bone("leg1_lower")] == sk.bone("leg1") ? 1 : 0);
    }

    @Test
    void walkingStepsInTurnsAndKeepsUp() {
        RigSkeleton sk = new RigSkeleton(spider());
        RigState state = new RigState(sk);
        RigState.Body body = new RigState.Body();
        body.walk = 1;
        int[] landings = new int[1];
        RigState.Footfall count = (leg, x, y, z) -> landings[0]++;
        for (int t = 0; t < 200; t++) {
            body.vz = 0.12;
            body.z += body.vz;
            body.age = t;
            state.tick(body, FLAT, count);
            int group = -1;
            for (int i = 0; i < state.legs.length; i++) {
                if (state.legs[i].stepping) {
                    int g = sk.legs[i].group();
                    assertTrue(group < 0 || group == g, "only one group steps at a time (tick " + t + ")");
                    group = g;
                }
            }
            Matrix4d world = RigState.toWorld(body);
            for (int i = 0; i < state.legs.length; i++) {
                Vector3d home = world.transformPosition(new Vector3d(sk.legs[i].home().x, 0, sk.legs[i].home().z));
                double dx = state.legs[i].foot.x - home.x;
                double dz = state.legs[i].foot.z - home.z;
                assertTrue(Math.sqrt(dx * dx + dz * dz) < 3 * sk.def.gait().stepDistance(),
                        "foot " + i + " keeps up at tick " + t);
            }
        }
        assertTrue(landings[0] > 20, "feet land as it walks: " + landings[0]);
        // and the posed feet reach the planner's feet
        RigPose pose = new RigPose(sk).pose(state, body, 0.5f, true);
        Matrix4d inv = RigState.toWorld(body).invert();
        for (int i = 0; i < sk.legs.length; i++) {
            Vector3d want = inv.transformPosition(state.foot(i, 0.5f, 1));
            Vector3f got = pose.point(sk.legs[i].lower(), sk.legs[i].footLocal());
            double reach = sk.legs[i].l1() + sk.legs[i].l2();
            Vector3f hip = pose.bones[sk.legs[i].upper()].getTranslation(new Vector3f());
            if (hip.distance((float) want.x, (float) want.y, (float) want.z) < reach - 0.01) {
                assertEquals(0, got.distance((float) want.x, (float) want.y, (float) want.z), 2e-3);
            }
        }
    }

    @Test
    void bodyTiltsUpASlope() {
        RigSkeleton sk = new RigSkeleton(spider());
        RigState state = new RigState(sk);
        RigState.Body body = new RigState.Body();
        // ground rises 1 block per block towards +z (where it faces)
        RigState.Ground slope = (x, z, top, bottom) -> {
            double h = Math.max(-1, Math.min(1, z * 0.5));
            return h <= top && h >= bottom ? h : Double.NaN;
        };
        for (int t = 0; t < 60; t++) {
            state.tick(body, slope, null);
        }
        assertTrue(state.pitch > 0.1f, "nose up a rising slope: " + state.pitch);
        assertEquals(0f, state.roll, 1e-3f);
    }

    @Test
    void chainsLagBehindTurns() {
        RigDef d = spider();
        RigDef withTail = new RigDef(d.npcTypes(), d.texture(), d.scale(), d.scaleState(), d.bones(), d.body(),
                d.look(), d.legs(), d.gait(), d.sways(), List.of(new RigDef.Chain(List.of("thorax"), 0.5f, 0.2f, 0, 0, 0)),
                d.parts(), d.hide(), d.seat(), d.actions(), d.flinch());
        RigState state = new RigState(new RigSkeleton(withTail));
        RigState.Body body = new RigState.Body();
        state.tick(body, FLAT, null);
        body.yaw = 20;
        state.tick(body, FLAT, null);
        assertTrue(state.chainYaw[0][0] < 0, "turning one way bends the chain the other way");
        for (int t = 0; t < 80; t++) {
            state.tick(body, FLAT, null);
        }
        assertEquals(0f, state.chainYaw[0][0], 1e-3f, "and it settles");
    }

    /** A springy chain (wobble) overshoots past straight after a turn, swings back and still settles. */
    @Test
    void wobblyChainsOvershootAndSettle() {
        RigDef d = spider();
        RigDef withTail = new RigDef(d.npcTypes(), d.texture(), d.scale(), d.scaleState(), d.bones(), d.body(),
                d.look(), d.legs(), d.gait(), d.sways(),
                List.of(new RigDef.Chain(List.of("thorax"), 0.5f, 0.2f, 0, 0.8f, 0)),
                d.parts(), d.hide(), d.seat(), d.actions(), d.flinch());
        RigState state = new RigState(new RigSkeleton(withTail));
        RigState.Body body = new RigState.Body();
        state.tick(body, FLAT, null);
        body.yaw = 30;
        state.tick(body, FLAT, null);
        float most = 0;
        float least = 0;
        for (int t = 0; t < 200; t++) {
            state.tick(body, FLAT, null);
            most = Math.max(most, state.chainYaw[0][0]);
            least = Math.min(least, state.chainYaw[0][0]);
        }
        assertTrue(least < 0 && most > 0.02f, "it swings both ways: " + least + " .. " + most);
        assertEquals(0f, state.chainYaw[0][0], 1e-3f, "and settles");
    }

    /** The stone giant's hide pile is its own crouched boxes in blocks, and the crouch poses cleanly. */
    @Test
    void hidingGiantBecomesItsOwnShape() throws java.io.IOException {
        String json = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/lotr_port/rig/stone_giant.json"));
        RigDef def = RigDef.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString(json)).getOrThrow();
        RigSkeleton sk = new RigSkeleton(def);
        RigVoxels vox = sk.voxels();
        assertTrue(vox.cells.length > 60, "a pile of real size: " + vox.cells.length);
        int top = 0;
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int[] c : vox.cells) {
            assertTrue(c[1] >= 0, "nothing under the ground");
            top = Math.max(top, c[1] + 1);
            assertTrue(seen.add(((long) c[0] << 40) ^ ((long) c[1] << 20) ^ c[2]), "each cell once");
        }
        assertTrue(top < def.scale() * 54 / 16f, "crouched lower than it stands: " + top);
        assertTrue(vox.blocks.contains("minecraft:stone"), "mostly stone");
        // the crouch itself poses finite and lower
        RigState state = new RigState(sk);
        RigPose pose = new RigPose(sk);
        RigState.Body body = new RigState.Body();
        body.scale = def.scale();
        for (float h = 0; h <= 1; h += 0.1f) {
            body.hide = h;
            state.tick(body, FLAT, null);
            pose.pose(state, body, 1, true);
            for (org.joml.Matrix4f m : pose.bones) {
                assertTrue(m.isFinite(), "finite crouch at " + h);
            }
        }
        int head = sk.bone("head");
        assertTrue(pose.bones[head].m31() < sk.restWorld[head].m31() - 0.3f, "head comes down");
    }

    /** Every shipped rig file parses, names only real bones, and walks without NaNs or lost feet. */
    @Test
    void shippedRigsWalk() throws java.io.IOException {
        java.nio.file.Path dir = java.nio.file.Path.of("src/main/resources/data/lotr_port/rig");
        List<java.nio.file.Path> files;
        try (var list = java.nio.file.Files.list(dir)) {
            files = list.filter(f -> f.toString().endsWith(".json")).toList();
        }
        assertTrue(!files.isEmpty(), "rig files in " + dir.toAbsolutePath());
        for (java.nio.file.Path f : files) {
            com.google.gson.JsonElement json = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f));
            RigDef def = RigDef.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
            RigSkeleton sk = new RigSkeleton(def);
            assertEquals(def.legs().size(), sk.legs.length, f + ": every leg names real bones");
            assertEquals(def.parts().size(), sk.parts.length, f + ": every part names a real bone");
            for (int b = 0; b < sk.count; b++) {
                assertTrue(!sk.orphan(b), f + ": bone " + sk.names[b] + " has a real parent");
            }
            RigState state = new RigState(sk);
            RigPose pose = new RigPose(sk);
            RigState.Body body = new RigState.Body();
            body.scale = def.scale();
            body.walk = 1;
            for (int t = 0; t < 120; t++) {
                body.vz = 0.1 * def.scale();
                body.z += body.vz;
                body.yaw = t < 60 ? 0 : (t - 60) * 2;
                body.age = t;
                state.tick(body, FLAT, null);
                pose.pose(state, body, 0.5f, true);
                for (org.joml.Matrix4f m : pose.bones) {
                    assertTrue(m.isFinite(), f + ": finite pose at tick " + t);
                }
            }
        }
    }

    /**
     * The Great Goblin sits on his throne: standing on a seat half a block over the floor in front, sitting sinks his
     * hips, his feet go forward off the seat down onto the floor, the pose stays finite all the way, he leans forward
     * half way (getting up) and is upright again seated.
     */
    @Test
    void goblinKingSitsOnHisSeat() throws java.io.IOException {
        String json = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/lotr_port/rig/goblin_king.json"));
        RigDef def = RigDef.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString(json)).getOrThrow();
        assertTrue(def.seat().isPresent(), "the king's rig has a seat");
        RigSkeleton sk = new RigSkeleton(def);
        // he stands on the floor (0) in front of the seat and sits back onto it: his feet stay where they stand
        RigState.Ground seat = (x, z, top, bottom) -> 0 <= top && 0 >= bottom ? 0 : Double.NaN;
        RigState state = new RigState(sk);
        RigPose pose = new RigPose(sk);
        RigState.Body body = new RigState.Body();
        body.scale = def.scale();
        int hips = sk.bone("hips");
        int head = sk.bone("head");
        float lastHips = Float.MAX_VALUE;
        float headMid = 0;
        float headSeated = 0;
        for (int t = 0; t <= 50; t++) {
            body.sit = t / 50f;
            body.age = t;
            state.tick(body, seat, null);
            pose.pose(state, body, 1, true);
            for (org.joml.Matrix4f m : pose.bones) {
                assertTrue(m.isFinite(), "finite pose sitting at " + body.sit);
            }
            float y = pose.bones[hips].m31();
            assertTrue(y <= lastHips + 1e-4f, "the hips only ever go down sitting: " + y + " after " + lastHips);
            lastHips = y;
            if (t == 25) {
                headMid = pose.bones[head].m32();
            }
            if (t == 50) {
                headSeated = pose.bones[head].m32();
            }
        }
        assertEquals(sk.restWorld[hips].m31() - sk.seatDrop, lastHips, 0.05f, "seated hips sink by the seat's drop");
        assertEquals(sk.restWorld[hips].m32() - sk.seatBack, pose.bones[hips].m32(), 0.05f,
                "seated hips go back onto the seat by the seat's back");
        assertTrue(headMid > headSeated + 0.1f, "he leans forward half way: head z " + headMid + " vs " + headSeated);
        for (int i = 0; i < sk.legs.length; i++) {
            RigState.LegState l = state.legs[i];
            assertTrue(l.seated, "leg " + i + " has a seated spot");
            assertEquals(0, l.seat.y, 1e-6, "leg " + i + " stays on the floor");
            assertEquals(sk.legs[i].home().z * def.scale(), l.seat.z, 0.05, "leg " + i + " stays planted where it stood");
            // the foot's lower bone reaches down to it: its tip (rig space, unscaled) on the floor
            org.joml.Vector3f tip = pose.bones[sk.legs[i].lower()].transformPosition(
                    new org.joml.Vector3f(sk.legs[i].footLocal()));
            assertEquals(0, tip.y, 0.08, "leg " + i + "'s foot on the floor: " + tip);
        }
    }

    /**
     * The Great Goblin's fight moves: every bone they name is his, the pose stays finite all through each, a strike
     * moves him from standing, and at the end he is back to standing. The fight's data names only his moves, lands
     * each inside its move, and its weak spots and grab hand are his parts and bones.
     */
    @Test
    void goblinKingActionsAndFightDataAgree() throws java.io.IOException {
        String json = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/lotr_port/rig/goblin_king.json"));
        RigDef def = RigDef.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString(json)).getOrThrow();
        RigSkeleton sk = new RigSkeleton(def);
        for (String name : List.of("sweep", "slam", "thrust", "grab", "roar", "stagger")) {
            assertTrue(sk.action(name) >= 0, "the king's rig has no " + name);
            for (RigDef.Key k : def.actions().get(name).keys()) {
                for (String bone : k.pose().keySet()) {
                    assertTrue(sk.bone(bone) >= 0, name + " names a bone he hasn't: " + bone);
                }
            }
        }
        assertTrue(def.flinch().isPresent() && sk.flinchTicks > 0, "the king doesn't flinch");
        RigState.Ground flat = (x, z, top, bottom) -> 0 <= top && 0 >= bottom ? 0 : Double.NaN;
        int staff = sk.bone("staff");
        for (RigSkeleton.Action act : sk.actions) {
            RigState state = new RigState(sk);
            RigPose pose = new RigPose(sk);
            RigPose still = new RigPose(sk);
            RigState.Body body = new RigState.Body();
            body.scale = def.scale();
            float moved = 0;
            for (int t = 0; t <= act.ticks(); t++) {
                body.age = 0;
                body.action = sk.action(act.name());
                body.actionTime = t;
                state.tick(body, flat, null);
                pose.pose(state, body, 1, true);
                RigState.Body none = new RigState.Body();
                none.scale = def.scale();
                still.pose(state, none, 1, true);
                for (org.joml.Matrix4f m : pose.bones) {
                    assertTrue(m.isFinite(), act.name() + ": pose not finite at " + t);
                }
                Vector3f a = pose.bones[staff].transformPosition(new Vector3f(0, 2, 0));
                Vector3f b = still.bones[staff].transformPosition(new Vector3f(0, 2, 0));
                moved = Math.max(moved, a.distance(b));
                if (t == act.ticks()) {
                    for (int i = 0; i < sk.count; i++) {
                        Vector3f p = pose.bones[i].transformPosition(new Vector3f());
                        Vector3f q = still.bones[i].transformPosition(new Vector3f());
                        assertTrue(p.distance(q) < 0.02f, act.name() + " doesn't end standing: bone " + i);
                    }
                }
            }
            if (!act.name().equals("grab") && !act.name().equals("stagger")) {
                assertTrue(moved > 0.3f, act.name() + " hardly moves his staff: " + moved);
            }
        }

        String fightJson = java.nio.file.Files.readString(
                java.nio.file.Path.of("src/main/resources/data/lotr_port/boss_fights/great_goblin.json"));
        com.porcupinestudios.lotrport.npc.boss.BossFightDef fight =
                com.porcupinestudios.lotrport.npc.boss.BossFightDef.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                        com.google.gson.JsonParser.parseString(fightJson)).getOrThrow();
        for (var a : fight.attacks()) {
            int i = sk.action(a.action());
            assertTrue(i >= 0, "attack " + a.name() + " plays " + a.action() + ", which his rig hasn't");
            assertTrue(a.hitTick() < sk.actions[i].ticks(), a.name() + " lands after its move ends");
        }
        assertTrue(sk.action(fight.stagger().action()) >= 0, "no stagger move");
        assertTrue(sk.bone(fight.grab().holdBone()) >= 0, "the grab holds in a bone he hasn't");
        assertTrue(fight.grab().throwTick() < sk.actions[sk.action("grab")].ticks(), "the throw comes after the grab");
        for (String part : fight.stagger().parts()) {
            boolean found = false;
            for (RigSkeleton.Part p : sk.parts) {
                found |= p.name().equals(part);
            }
            assertTrue(found, "weak spot " + part + " isn't one of his parts");
        }
        assertEquals(3, fight.phases().size(), "three phases");
    }
}
