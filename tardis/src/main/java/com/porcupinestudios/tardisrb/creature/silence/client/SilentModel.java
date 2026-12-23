package com.porcupinestudios.tardisrb.creature.silence.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.Confessor;
import com.porcupinestudios.tardisrb.creature.silence.SilentEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/** A Silent's poses: still arms and a long stride, a lean when it speaks, hands out and jaw open when it strikes. */
final class SilentModel extends HierarchicalModel<SilentEntity> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("silent"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart skirt;
    private final ModelPart robe;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart maw;
    private final ModelPart[] arm = new ModelPart[2];
    private final ModelPart[] forearm = new ModelPart[2];
    private final ModelPart[] hand = new ModelPart[2];
    private final ModelPart[] leg = new ModelPart[2];

    SilentModel(ModelPart root) {
        this.root = root;
        body = root.getChild("body");
        skirt = body.getChild("skirt");
        robe = body.getChild("robe");
        head = body.getChild("head");
        jaw = head.getChild("jaw");
        maw = head.getChild("maw");
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "right" : "left";
            arm[i] = body.getChild(side + "_arm");
            forearm[i] = arm[i].getChild(side + "_forearm");
            hand[i] = forearm[i].getChild(side + "_hand");
            leg[i] = root.getChild(side + "_leg");
        }
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(SilentEntity e, float swing, float amount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float partial = age - e.tickCount;
        float in = Mth.clamp((e.modeTicks() + partial) / 12F, 0, 1);
        in = in * in * (3 - 2 * in);
        SilentEntity.Mode mode = e.mode();

        head.yRot = yaw * Mth.DEG_TO_RAD;
        head.xRot = pitch * Mth.DEG_TO_RAD + 0.10F;
        // a long stride with hardly any arm in it
        boolean robed = e instanceof Confessor;
        skirt.visible = !robed;
        robe.visible = robed;
        // the cassock hides a short, gliding step
        amount = Math.min(amount, 1) * (robed ? 0.07F : 1);
        leg[0].xRot = Mth.cos(swing * 0.5F) * 0.9F * amount;
        leg[1].xRot = -leg[0].xRot;
        robe.xRot = 0.03F * Mth.sin(swing * 0.5F) * amount * 12;
        skirt.xRot = Math.abs(leg[0].xRot) * 0.12F;
        float breath = Mth.sin(age * 0.05F);
        body.xRot = 0.03F + 0.05F * amount;
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1;
            arm[i].zRot = s * (0.07F + 0.01F * breath);
            arm[i].xRot = -leg[i].xRot * 0.15F;
            forearm[i].xRot = -0.12F;
            // fingers never quite still
            hand[i].xRot = 0.05F * Mth.sin(age * 0.07F + i * 2);
            hand[i].zRot = -s * 0.05F;
        }
        maw.visible = false;

        switch (mode) {
            case WHISPER -> {
                body.xRot += 0.14F * in;
                head.xRot -= 0.12F * in;
                head.zRot = 0.22F * in * Mth.sin(age * 0.03F + e.getId());
                arm[0].xRot = Mth.lerp(in, arm[0].xRot, -0.75F);
                forearm[0].xRot = Mth.lerp(in, forearm[0].xRot, -0.8F);
                hand[0].xRot = in * (0.3F + 0.12F * Mth.sin(age * 0.18F));
            }
            case CHARGE -> strike(age, in, 0.25F + 0.75F * Mth.clamp((e.modeTicks() + partial) / 40F, 0, 1));
            case ROOST -> {
                body.xRot = 0;
                head.xRot = 0.35F;
                head.yRot = 0;
                for (int i = 0; i < 2; i++) {
                    float s = i == 0 ? 1 : -1;
                    leg[i].xRot = 0;
                    leg[i].zRot = -s * 0.06F;
                    arm[i].xRot = -0.55F;
                    arm[i].zRot = -s * 0.32F;
                    arm[i].yRot = -s * 0.25F;
                    forearm[i].xRot = -1.75F;
                    forearm[i].zRot = -s * 0.55F;
                }
                body.y += 0.15F * breath;
            }
            default -> {
                if (e.struck() != null) {
                    strike(age, 1, 1);
                }
            }
        }
    }

    /** Arms out in front, fingers at you, trembling harder as the charge grows; the skin over the mouth gives way. */
    private void strike(float age, float in, float power) {
        body.xRot = Mth.lerp(in, body.xRot, -0.08F);
        for (int i = 0; i < 2; i++) {
            float s = i == 0 ? 1 : -1;
            float shake = 0.05F * power * Mth.sin(age * 2.3F + i * 1.7F);
            arm[i].xRot = Mth.lerp(in, arm[i].xRot, -1.35F + shake);
            arm[i].yRot = in * -s * 0.18F;
            forearm[i].xRot = Mth.lerp(in, forearm[i].xRot, -0.25F);
            hand[i].xRot = in * (0.25F + shake * 2);
        }
        jaw.xRot = in * 0.42F * power;
        jaw.y += in * 1.4F * power;
        maw.visible = true;
        head.zRot = 0.04F * power * Mth.sin(age * 3.1F);
    }

    /** The tip of a hand's fingers in model space (for the arcs), as a pose the caller applies. */
    void toFingers(int side, com.mojang.blaze3d.vertex.PoseStack pose) {
        root.translateAndRotate(pose);
        body.translateAndRotate(pose);
        arm[side].translateAndRotate(pose);
        forearm[side].translateAndRotate(pose);
        hand[side].translateAndRotate(pose);
        pose.translate(0, 7 / 16F, 0);
    }
}
