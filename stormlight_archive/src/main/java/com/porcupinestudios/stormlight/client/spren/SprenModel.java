package com.porcupinestudios.stormlight.client.spren;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** A spren's body in Shadesmar: moves whichever of the common bones its rig has (tools/spren.py). */
public class SprenModel extends EntityModel<RadiantSpren> {
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart armRight;
    private final ModelPart armLeft;
    @Nullable
    private final ModelPart legRight;
    @Nullable
    private final ModelPart legLeft;
    @Nullable
    private final ModelPart skirt;
    @Nullable
    private final ModelPart hair;
    @Nullable
    private final ModelPart sword;
    @Nullable
    private static final int MAX_STRANDS = 24;
    private final ModelPart foreRight;
    @Nullable
    private final ModelPart foreLeft;
    private final List<ModelPart> strands = new ArrayList<>();

    public SprenModel(ModelPart root) {
        this.root = root;
        head = root.getChild("head");
        armRight = root.getChild("arm_right");
        armLeft = root.getChild("arm_left");
        legRight = child(root, "leg_right");
        legLeft = child(root, "leg_left");
        skirt = child(root, "skirt");
        hair = child(head, "hair");
        sword = child(root, "sword");
        for (ModelPart of : List.of(head, root.getChild("body"))) {
            for (int i = 0; i < MAX_STRANDS; i++) { // numbered through the whole body, so a part can start at any number
                if (of.hasChild("strand_" + i)) {
                    strands.add(of.getChild("strand_" + i));
                }
            }
        }
        foreRight = child(armRight, "fore_right");
        foreLeft = child(armLeft, "fore_left");
    }

    @Nullable
    private static ModelPart child(ModelPart of, String name) {
        return of.hasChild(name) ? of.getChild(name) : null;
    }

    @Override
    public void setupAnim(RadiantSpren spren, float walk, float walkAmount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        boolean dead = spren.isDeadeye();
        float heavy = spren.kind() == SprenKind.PEAKSPREN ? 0.7f : 1;
        head.yRot = headYaw * Mth.DEG_TO_RAD;
        head.xRot = headPitch * Mth.DEG_TO_RAD + (dead ? 0.35f : 0);
        head.zRot = dead ? 0.12f : 0;
        float swing = Mth.cos(walk * 0.6662f * heavy);
        float arms = dead ? 0.15f : 0.8f;
        armRight.xRot -= swing * arms * walkAmount;
        armLeft.xRot += swing * arms * walkAmount;
        float breath = dead ? 0 : Mth.sin(age * 0.067f) * 0.04f;
        armRight.zRot += 0.05f + breath;
        armLeft.zRot -= 0.05f + breath;
        // under a robe the legs may only move as far as the cloth does
        float stride = skirt != null ? 0.35f : 1.1f;
        if (legRight != null && legLeft != null) {
            legRight.xRot += swing * stride * walkAmount;
            legLeft.xRot -= swing * stride * walkAmount;
        }
        if (skirt != null) {
            skirt.xRot += walkAmount * 0.14f;
            skirt.zRot += swing * walkAmount * 0.05f;
        }
        if (hair != null) {
            hair.xRot += 0.06f + walkAmount * 0.35f + (dead ? 0 : Mth.sin(age * 0.05f) * 0.03f);
        }
        if (foreRight != null && foreLeft != null && !dead) { // standing, it thinks: one hand to its chin, the other under that elbow
            float rest = Math.max(0, 1 - walkAmount * 5);
            armRight.xRot += 0.20f * rest;
            foreRight.xRot -= 2.35f * rest;
            foreRight.yRot -= 0.35f * rest;
            armLeft.xRot -= 0.10f * rest;
            foreLeft.xRot -= 1.15f * rest;
            foreLeft.yRot += 1.05f * rest;
        }
        if (sword != null) { // it hangs in the air, not on a belt
            sword.y += dead ? 0 : Mth.sin(age * 0.06f) * 0.6f;
        }
        for (int i = 0; i < strands.size(); i++) {
            strands.get(i).xRot += walkAmount * 0.3f + (dead ? 0 : Mth.sin(age * 0.06f + i * 1.7f) * 0.06f);
        }
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
        root.render(pose, buffer, light, overlay, color);
    }

    /** Whether the trunk is drawn, or only the head and limbs. */
    void showTrunk(boolean show) {
        root.getChild("body").visible = show;
    }
}
