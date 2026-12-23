package com.porcupinestudios.tardisrb.creature.zygon.client;

import com.porcupinestudios.tardisrb.creature.zygon.Zygon;
import com.porcupinestudios.tardisrb.creature.zygon.ZygonCaste;
import java.util.List;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * A Zygon: squat and heavy, its domed head sunk between the shoulders, suckers all over. It stoops and rolls as it
 * walks, breathes with its whole trunk, reaches with an open palm to sting, and spreads both hands to discharge.
 */
public class ZygonModel extends HierarchicalModel<Zygon> {
    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightFore;
    private final ModelPart leftFore;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final List<ModelPart> suckers;

    public ZygonModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        head = body.getChild("head");
        rightArm = body.getChild("right_arm");
        leftArm = body.getChild("left_arm");
        rightFore = rightArm.getChild("right_forearm");
        leftFore = leftArm.getChild("left_forearm");
        rightLeg = root.getChild("right_leg");
        leftLeg = root.getChild("left_leg");
        suckers = List.of(body.getChild("body_suckers"), head.getChild("head_suckers"),
                rightArm.getChild("right_arm_suckers"), leftArm.getChild("left_arm_suckers"));
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Zygon z, float swing, float amount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        boolean young = z.caste().equals(ZygonCaste.HATCHLING);
        suckers.forEach(p -> p.visible = !young); // they grow them later

        float step = swing * 0.7f;
        float breath = Mth.sin(age * 0.08f);
        rightLeg.xRot += Mth.cos(step) * 1.1f * amount;
        leftLeg.xRot += Mth.cos(step + Mth.PI) * 1.1f * amount;
        body.zRot += Mth.cos(step) * 0.09f * amount;
        body.xRot += 0.1f + 0.12f * amount + breath * 0.012f;
        body.xScale = 1 + breath * 0.012f;
        body.zScale = 1 + breath * 0.02f;
        head.yRot += headYaw * Mth.DEG_TO_RAD * 0.8f;
        head.xRot += headPitch * Mth.DEG_TO_RAD * 0.8f - body.xRot * 0.7f;
        head.zRot -= body.zRot * 0.6f;

        rightArm.xRot += Mth.cos(step + Mth.PI) * 0.8f * amount - 0.12f;
        leftArm.xRot += Mth.cos(step) * 0.8f * amount - 0.12f;
        rightArm.zRot += 0.14f + breath * 0.03f;
        leftArm.zRot -= 0.14f + breath * 0.03f;
        rightFore.xRot -= 0.35f;
        leftFore.xRot -= 0.35f;

        if (attackTime > 0) { // the palm thrust: drawn back, then out
            float t = attackTime;
            float out = t < 0.3f ? -t / 0.3f * 0.5f : Mth.sin((t - 0.3f) / 0.7f * Mth.PI) * 1.9f;
            rightArm.xRot = rightArm.xRot * 0.3f - out;
            rightArm.yRot -= 0.25f * Mth.sin(t * Mth.PI);
            rightFore.xRot *= 1 - Mth.clamp(out, 0, 1);
            body.yRot += 0.3f * Mth.sin(t * Mth.PI);
        }
        float charge = z.charge();
        if (charge > 0) {
            float up = Mth.sqrt(charge);
            float shake = Mth.sin(age * 2.7f) * 0.05f * charge;
            for (int side = -1; side <= 1; side += 2) {
                ModelPart arm = side < 0 ? rightArm : leftArm;
                arm.xRot = Mth.lerp(up, arm.xRot, -1.45f + shake);
                arm.yRot = Mth.lerp(up, arm.yRot, side * 0.35f);
                arm.zRot = Mth.lerp(up, arm.zRot, 0);
            }
            rightFore.xRot = Mth.lerp(up, rightFore.xRot, -0.1f);
            leftFore.xRot = Mth.lerp(up, leftFore.xRot, -0.1f);
            body.xRot -= 0.18f * up;
        }
        if (z.isVehicle()) { // a hand up to the shoulder, holding on to whoever it carries
            rightArm.xRot = -2.5f;
            rightArm.zRot = 0.25f;
            rightFore.xRot = -0.7f;
            body.xRot += 0.15f;
        }
    }
}
