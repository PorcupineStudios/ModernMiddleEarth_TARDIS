package com.porcupinestudios.tardisrb.creature.ood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.Condition;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The Ood's body ({@link OodShape}) and how it moves: hands folded round what it holds, tendrils that never quite rest,
 * arms opened to sing, the sphere held out when something else has hold of it.
 */
public final class OodModel extends HierarchicalModel<Ood> implements HeadedModel, ArmedModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("ood"), "main");
    public static final ModelLayerLocation HEAD = new ModelLayerLocation(TardisRB.id("ood"), "head");

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart greatBrain;
    private final ModelPart body;
    private final ModelPart skirt;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart hindbrain;
    private final ModelPart sphere;
    private final ModelPart[][] tendrils = new ModelPart[OodShape.TENDRILS.length][];
    private final ModelPart[] cord = new ModelPart[OodShape.CORD];

    public OodModel(ModelPart root) {
        this.root = root;
        head = root.getChild("head");
        greatBrain = head.getChild("great_brain");
        body = root.getChild("body");
        skirt = body.getChild("skirt");
        rightArm = root.getChild("right_arm");
        leftArm = root.getChild("left_arm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        hindbrain = root.getChild("hindbrain");
        sphere = root.getChild("sphere");
        for (int i = 0; i < tendrils.length; i++) {
            tendrils[i] = chain("tendril_" + i + "_", OodShape.TENDRILS[i]);
        }
        System.arraycopy(chain("cord_", OodShape.CORD), 0, cord, 0, cord.length);
    }

    private ModelPart[] chain(String name, int joints) {
        ModelPart[] out = new ModelPart[joints];
        ModelPart at = head;
        for (int j = 0; j < joints; j++) {
            at = at.getChild(name + j);
            out[j] = at;
        }
        return out;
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
        (side == HumanoidArm.LEFT ? leftArm : rightArm).translateAndRotate(pose);
    }

    @Override
    public void setupAnim(Ood ood, float swing, float amount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        // each keeps its own time, so a row of them doesn't sway as one
        float t = age + Math.floorMod(ood.getId() * 53, 400);
        boolean possessed = ood.possessed();
        boolean hunting = possessed && ood.isAggressive();
        boolean singing = ood.singing();
        greatBrain.visible = ood.greatBrain();
        boolean ball = ood.condition().sphere();
        hindbrain.visible = ood.condition() == Condition.WILD;
        sphere.visible = ball;

        head.yRot = yaw * Mth.DEG_TO_RAD;
        head.xRot = pitch * Mth.DEG_TO_RAD + (singing ? -0.3f : 0.06f) + Mth.sin(t * 0.045f) * 0.025f;
        head.zRot = possessed ? Mth.sin(t * 0.9f) * 0.03f : Mth.sin(t * 0.03f) * 0.05f; // a listening tilt
        if (possessed) {
            head.xRot += 0.16f;
        }

        rightLeg.xRot = Mth.cos(swing * 0.6662f) * 1.2f * amount;
        leftLeg.xRot = Mth.cos(swing * 0.6662f + Mth.PI) * 1.2f * amount;
        skirt.xRot = 0.05f * amount;
        skirt.xScale = 1 + 0.04f * amount;
        skirt.zScale = 1 + Mth.abs(Mth.cos(swing * 0.6662f)) * 0.9f * amount; // the hem opens over the stride

        // the resting hands: folded round what they hold
        float breath = Mth.sin(t * 0.067f) * 0.02f;
        rightArm.xRot = -0.82f + breath + Mth.cos(swing * 0.6662f + Mth.PI) * 0.12f * amount;
        rightArm.yRot = -0.42f;
        leftArm.xRot = -0.82f + breath + Mth.cos(swing * 0.6662f) * 0.12f * amount;
        leftArm.yRot = 0.42f;
        ModelPart held = ball ? sphere : hindbrain;
        held.y += Mth.sin(t * 0.067f) * 0.25f;
        if (singing) {
            float rise = Mth.sin(t * 0.08f) * 0.12f;
            rightArm.xRot = -0.75f + rise;
            rightArm.yRot = 0.35f;
            rightArm.zRot = 0.75f + rise;
            leftArm.xRot = -0.75f + rise;
            leftArm.yRot = -0.35f;
            leftArm.zRot = -0.75f - rise;
            held.y += -1.5f + rise * 5;
            held.yRot = t * 0.05f;
        } else if (hunting) {
            // the sphere held straight out, the other hand reaching
            rightArm.xRot = -1.45f + Mth.sin(t * 0.35f) * 0.03f;
            rightArm.yRot = -0.25f;
            leftArm.xRot = -1.05f + Mth.sin(t * 0.21f) * 0.08f;
            leftArm.yRot = 0.1f;
            held.setPos(-2.2f, 1.5f, -11.5f);
        }
        if (attackTime > 0) {
            float push = Mth.sin(attackTime * Mth.PI);
            rightArm.xRot -= push * 0.35f;
            held.z -= push * 3;
            body.yRot = push * 0.12f;
        }
        lay(held, t);

        float curl = singing ? 0.17f : hunting ? 0.12f : 0.05f;
        float pace = hunting ? 0.42f : possessed ? 0.2f : 0.075f;
        for (int i = 0; i < tendrils.length; i++) {
            for (int j = 0; j < tendrils[i].length; j++) {
                ModelPart p = tendrils[i][j];
                float wave = t * pace + i * 1.7f - j * 0.8f;
                p.xRot = (j == 0 ? -0.12f - (singing ? 0.35f : 0) - head.xRot * 0.5f : 0.05f) + Mth.sin(wave) * curl
                        + amount * 0.08f * Mth.sin(swing * 0.66f + i);
                p.zRot = (j == 0 ? OodShape.LEAN[i] * (singing ? 2.4f : 1) : 0) + Mth.cos(wave * 0.8f) * curl * 0.6f;
            }
        }
    }

    /** Hangs the cord from the face to what is held: each joint turns a share of the way, with a sag in the middle. */
    private void lay(ModelPart held, float t) {
        // the held thing's top as seen from the cord's root, in the head's own frame
        org.joml.Vector3f to = new org.joml.Vector3f(held.x - head.x, held.y - 2 - head.y, held.z - head.z);
        to.rotate(new org.joml.Quaternionf().rotationZYX(head.zRot, head.yRot, head.xRot).conjugate());
        to.sub(cord[0].x, cord[0].y, cord[0].z);
        float length = to.length();
        float pitch = (float) Math.atan2(to.z, to.y);
        float roll = (float) -Math.atan2(to.x, Math.hypot(to.y, to.z));
        float reach = OodShape.CORD * 2f;
        float sag = length < reach ? (float) Math.sqrt(1 - length / reach) * 1.6f : 0;
        cord[0].xRot = pitch - sag * 0.8f;
        cord[0].zRot = roll;
        cord[0].yScale = Math.max(1, length / reach);
        for (int j = 1; j < cord.length; j++) {
            cord[j].xRot = sag * 1.6f / (cord.length - 1);
            cord[j].zRot = Mth.sin(t * 0.06f + j) * 0.03f;
        }
    }
}
