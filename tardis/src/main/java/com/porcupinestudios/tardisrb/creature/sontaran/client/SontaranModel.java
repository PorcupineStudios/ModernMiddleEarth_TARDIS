package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.Poses;
import com.porcupinestudios.tardisrb.creature.sontaran.Rank;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran.Gesture;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The Sontaran's body. Its bones come from {@code assets/tardis_rb/sontaran/model.json} (written by
 * {@code tardis/tools/sontaran.py}); the poses are here, each one blended in by its weight ({@link Poses}).
 */
public final class SontaranModel extends HierarchicalModel<Sontaran> implements ArmedModel, HeadedModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("sontaran"), "main");
    private static final String FILE = "/assets/tardis_rb/sontaran/model.json";

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart face;
    private final ModelPart helmet;
    private final ModelPart insignia;
    private final ModelPart satchel;
    private final ModelPart bandolier;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightForearm;
    private final ModelPart leftForearm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private float partial;

    public SontaranModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        head = root.getChild("head");
        face = head.getChild("face");
        helmet = head.getChild("helmet");
        insignia = body.getChild("insignia");
        satchel = body.getChild("satchel");
        bandolier = body.getChild("bandolier");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightForearm = rightArm.getChild("right_forearm");
        leftForearm = leftArm.getChild("left_forearm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
    }

    /** Reads the bones from the jar: layers are made before resource packs load. Parents come before children. */
    public static LayerDefinition layer() {
        JsonObject json;
        try (InputStream in = SontaranModel.class.getResourceAsStream(FILE)) {
            if (in == null) {
                throw new IllegalStateException("missing " + FILE);
            }
            json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("could not read " + FILE, e);
        }
        MeshDefinition mesh = new MeshDefinition();
        Map<String, PartDefinition> parts = new HashMap<>();
        for (JsonElement e : json.getAsJsonArray("bones")) {
            JsonObject bone = e.getAsJsonObject();
            CubeListBuilder cubes = CubeListBuilder.create();
            for (JsonElement be : bone.getAsJsonArray("boxes")) {
                float[] o = floats(be.getAsJsonObject(), "origin");
                float[] s = floats(be.getAsJsonObject(), "size");
                float[] uv = floats(be.getAsJsonObject(), "uv");
                cubes.texOffs((int) uv[0], (int) uv[1]).addBox(o[0], o[1], o[2], s[0], s[1], s[2]);
            }
            float[] p = floats(bone, "pivot");
            float[] r = floats(bone, "rotation");
            PartDefinition parent = bone.get("parent").isJsonNull() ? mesh.getRoot()
                    : parts.get(bone.get("parent").getAsString());
            String name = bone.get("name").getAsString();
            parts.put(name, parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(p[0], p[1], p[2],
                    r[0] * Mth.DEG_TO_RAD, r[1] * Mth.DEG_TO_RAD, r[2] * Mth.DEG_TO_RAD)));
        }
        float[] t = floats(json, "texture");
        return LayerDefinition.create(mesh, (int) t[0], (int) t[1]);
    }

    private static float[] floats(JsonObject o, String key) {
        var a = o.getAsJsonArray(key);
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }

    @Override
    public void prepareMobModel(Sontaran mob, float limbSwing, float limbSwingAmount, float partialTick) {
        partial = partialTick;
    }

    @Override
    public void setupAnim(Sontaran mob, float swing, float amount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        helmet.visible = mob.hasHelmet();
        face.visible = !helmet.visible;
        insignia.visible = mob.duty() == Rank.Duty.COMMANDER;
        satchel.visible = mob.duty() == Rank.Duty.MEDIC;
        bandolier.visible = mob.duty() == Rank.Duty.GRENADIER;

        head.yRot = headYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD;
        walk(swing, Math.min(1, amount), age);
        Poses poses = mob.poses;
        aim(poses.aiming(partial), headYaw * Mth.DEG_TO_RAD, headPitch * Mth.DEG_TO_RAD);
        strike(mob.getAttackAnim(partial));
        salute(poses.gesture(Gesture.SALUTE, partial));
        chant(poses.gesture(Gesture.CHANT, partial), age);
        tend(poses.gesture(Gesture.TEND, partial), age);
        throwing(poses.gesture(Gesture.THROW, partial));
        kneel(poses.gesture(Gesture.YIELD, partial), 0.25f, true);
        kneel(poses.stunned(partial), 0.95f, false);
        if (mob.isStunned()) {
            body.zRot += Mth.sin(age * 1.9f) * 0.02f; // twitching
            head.zRot += Mth.sin(age * 1.3f) * 0.05f;
        }
    }

    /** A clone in its tank: curled up small at first, standing asleep at the end. No gear yet. */
    public void poseClone(float growth, float time) {
        root.getAllParts().forEach(ModelPart::resetPose);
        helmet.visible = false;
        face.visible = true;
        insignia.visible = satchel.visible = bandolier.visible = false;
        float curl = 1 - growth;
        head.xRot = 0.25f + 0.55f * curl;
        for (ModelPart arm : new ModelPart[] {rightArm, leftArm}) {
            arm.xRot = -0.25f - 0.9f * curl + Mth.sin(time * 0.05f) * 0.04f;
        }
        rightForearm.xRot = leftForearm.xRot = -0.3f - 1.4f * curl;
        rightLeg.xRot = -1.3f * curl;
        leftLeg.xRot = -1.45f * curl;
    }

    /** A heavy, rolling march: the weight goes over each foot in turn. */
    private void walk(float swing, float amount, float age) {
        float step = swing * 0.85f;
        rightLeg.xRot = Mth.cos(step) * 1.05f * amount;
        leftLeg.xRot = -Mth.cos(step) * 1.05f * amount;
        rightArm.xRot = -Mth.cos(step) * 0.6f * amount;
        leftArm.xRot = Mth.cos(step) * 0.6f * amount;
        rightArm.zRot = 0.09f;
        leftArm.zRot = -0.09f;
        rightForearm.xRot = -0.3f - 0.25f * amount;
        leftForearm.xRot = -0.3f - 0.25f * amount;
        float roll = Mth.sin(step) * 0.07f * amount;
        float bob = Math.abs(Mth.sin(step)) * 0.9f * amount;
        body.zRot = roll;
        body.yRot = Mth.cos(step) * 0.06f * amount;
        for (ModelPart p : new ModelPart[] {body, head, rightArm, leftArm}) {
            p.y -= bob;
        }
        // breathing
        float breath = Mth.sin(age * 0.07f);
        rightArm.y += breath * 0.12f;
        leftArm.y += breath * 0.12f;
        rightArm.zRot += breath * 0.015f;
        leftArm.zRot -= breath * 0.015f;
    }

    /** Both hands on the blaster, sighting along it. */
    private void aim(float w, float yaw, float pitch) {
        if (w <= 0) {
            return;
        }
        to(rightArm, w, pitch - 1.25f, yaw - 0.25f, 0);
        to(rightForearm, w, -0.32f, 0, 0);
        to(leftArm, w, pitch - 1.15f, yaw + 0.75f, 0);
        to(leftForearm, w, -0.45f, 0, 0);
        body.yRot = Mth.lerp(w, body.yRot, yaw * 0.35f);
    }

    private void strike(float t) {
        if (t <= 0) {
            return;
        }
        float up = Mth.sin(Mth.sqrt(t) * Mth.PI);
        rightArm.xRot -= up * 1.9f;
        rightArm.zRot += up * 0.35f;
        rightForearm.xRot += up * 0.25f;
        body.yRot += Mth.sin(Mth.sqrt(t) * Mth.TWO_PI) * 0.22f;
    }

    /** Fist to the chest. */
    private void salute(float w) {
        to(rightArm, w, -0.75f, -0.55f, 0);
        to(rightForearm, w, -1.35f, -0.65f, 0);
        head.xRot = Mth.lerp(w, head.xRot, -0.08f);
    }

    /** Fist into palm, over and over, stamping. */
    private void chant(float w, float age) {
        if (w <= 0) {
            return;
        }
        float beat = Math.abs(Mth.sin(age * 0.32f));
        to(leftArm, w, -0.8f, 0.45f, 0);
        to(leftForearm, w, -0.95f, 0.5f, 0);
        to(rightArm, w, -0.8f - beat * 0.7f, -0.45f, 0);
        to(rightForearm, w, -0.95f, -0.5f, 0);
        rightLeg.xRot -= w * Math.max(0, Mth.sin(age * 0.32f)) * 0.5f;
    }

    private void tend(float w, float age) {
        to(rightArm, w, -1.35f + Mth.sin(age * 0.5f) * 0.08f, -0.2f, 0);
        to(leftArm, w, -1.35f - Mth.sin(age * 0.5f) * 0.08f, 0.2f, 0);
        head.xRot = Mth.lerp(w, head.xRot, 0.25f);
    }

    private void throwing(float w) {
        to(rightArm, w, -2.7f, 0, 0.2f);
        to(rightForearm, w, -0.7f, 0, 0);
        to(leftArm, w, -1.1f, 0, 0);
    }

    /** Down on its knees; {@code slump} is how far it folds forward. */
    private void kneel(float w, float slump, boolean salute) {
        if (w <= 0) {
            return;
        }
        float drop = 4.2f * w;
        rightLeg.xRot = Mth.lerp(w, rightLeg.xRot, 1.35f);
        leftLeg.xRot = Mth.lerp(w, leftLeg.xRot, salute ? -1.35f : 1.35f);
        // the upper body turns about the hips, so head and arms ride on the torso
        float lean = slump * w;
        for (ModelPart p : new ModelPart[] {head, rightArm, leftArm}) {
            float up = 16 - p.y;
            p.y = 16 - up * Mth.cos(lean) + p.z * Mth.sin(lean);
            p.z -= up * Mth.sin(lean);
        }
        for (ModelPart p : new ModelPart[] {body, head, rightArm, leftArm, rightLeg, leftLeg}) {
            p.y += drop;
        }
        body.xRot += lean;
        head.xRot = Mth.lerp(w, head.xRot, lean * 0.85f + 0.3f);
        if (!salute) {
            to(rightArm, w, 0.1f, 0, 0.12f);
            to(leftArm, w, 0.05f, 0, -0.12f);
            to(rightForearm, w, -0.15f, 0, 0);
            to(leftForearm, w, -0.15f, 0, 0);
        } else {
            salute(w);
        }
    }

    private static void to(ModelPart part, float w, float x, float y, float z) {
        if (w > 0) {
            part.xRot = Mth.lerp(w, part.xRot, x);
            part.yRot = Mth.lerp(w, part.yRot, y);
            part.zRot = Mth.lerp(w, part.zRot, z);
        }
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public ModelPart getHead() {
        return head;
    }

    @Override
    public void translateToHand(HumanoidArm side, PoseStack pose) {
        root.translateAndRotate(pose);
        boolean right = side == HumanoidArm.RIGHT;
        (right ? rightArm : leftArm).translateAndRotate(pose);
        (right ? rightForearm : leftForearm).translateAndRotate(pose);
        // ItemInHandLayer expects a vanilla arm (pivot 10 pixels above the grip, a pixel out); this one is 5 long
        pose.translate((right ? 1 : -1) / 16f, -5 / 16f, 0);
    }
}
