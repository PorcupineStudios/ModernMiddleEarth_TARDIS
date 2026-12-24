package com.porcupinestudios.tardisrb.creature.silurian.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silurian.ShelterRaptor;
import net.minecraft.client.model.AgeableHierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** A shelter raptor: level body, tail held out behind, legs bent at two joints. Painted by {@code silurian_art.py}. */
public final class RaptorModel extends AgeableHierarchicalModel<ShelterRaptor> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("shelter_raptor"), "main");

    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart neck;
    private final ModelPart head;
    private final ModelPart jaw;
    private final ModelPart tail;
    private final ModelPart tip;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final Leg right;
    private final Leg left;

    private record Leg(ModelPart thigh, ModelPart shin, ModelPart foot) {
        static Leg of(ModelPart root, String side) {
            ModelPart thigh = root.getChild(side + "_thigh");
            ModelPart shin = thigh.getChild("shin");
            return new Leg(thigh, shin, shin.getChild("foot"));
        }

        /** A stride: {@code phase} round its circle, the foot kept level. */
        void step(float phase, float amount) {
            float swing = Mth.cos(phase) * 0.7F * amount;
            float lift = Math.max(0, Mth.sin(phase)) * 0.7F * amount;
            thigh.xRot = -0.35F + swing - lift * 0.5F;
            shin.xRot = 0.8F + lift;
            foot.xRot = -(thigh.xRot + shin.xRot);
        }

        void fold(float by) {
            thigh.xRot = Mth.lerp(by, thigh.xRot, -1.1F);
            shin.xRot = Mth.lerp(by, shin.xRot, 2.3F);
            foot.xRot = -(thigh.xRot + shin.xRot);
        }
    }

    public RaptorModel(ModelPart root) {
        super(0.5F, 24);
        this.root = root;
        body = root.getChild("body");
        neck = body.getChild("neck");
        head = neck.getChild("head");
        jaw = head.getChild("jaw");
        tail = body.getChild("tail");
        tip = tail.getChild("tip");
        rightArm = body.getChild("right_arm");
        leftArm = body.getChild("left_arm");
        right = Leg.of(root, "right");
        left = Leg.of(root, "left");
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -5, -9, 8, 9, 15),
                PartPose.offset(0, 6, 2));
        body.addOrReplaceChild("ridge", CubeListBuilder.create().texOffs(0, 60).addBox(-0.5F, -7, -8, 1, 2, 13), PartPose.ZERO);
        PartDefinition neck = body.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(46, 0).addBox(-2, -9, -2.5F, 4, 11, 5),
                PartPose.offsetAndRotation(0, -1.5F, -8, 0.55F, 0, 0));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create().texOffs(64, 0).addBox(-2.5F, -4, -3, 5, 5, 5)
                .texOffs(64, 10).addBox(-1.9F, -3, -9, 4, 3, 6), PartPose.offsetAndRotation(0, -8, 0, -0.55F, 0, 0));
        head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(84, 0).addBox(-1.7F, 0, -8, 3, 1, 8), PartPose.offset(0, 0.2F, -0.5F));
        head.addOrReplaceChild("crest", CubeListBuilder.create().texOffs(106, 0).addBox(-0.5F, -2, -2.5F, 1, 2, 7),
                PartPose.offsetAndRotation(0, -3.6F, -0.5F, 0.12F, 0, 0));
        PartDefinition tail = body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 26).addBox(-2.5F, -2.5F, 0, 5, 6, 10),
                PartPose.offset(0, -2, 5.5F));
        tail.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(30, 26).addBox(-1.5F, -1.5F, 0, 3, 3, 14), PartPose.offset(0, -0.4F, 9));
        for (int i = 0; i < 2; i++) {
            String side = i == 0 ? "right" : "left";
            float x = i == 0 ? -1 : 1;
            PartDefinition arm = body.addOrReplaceChild(side + "_arm", CubeListBuilder.create().texOffs(66, 26).mirror(i == 1)
                    .addBox(-1, 0, -1, 2, 6, 2), PartPose.offsetAndRotation(3.6F * x, 1, -7, 0.5F, 0, 0));
            arm.addOrReplaceChild("hand", CubeListBuilder.create().texOffs(74, 26).mirror(i == 1).addBox(-1, 0, -4, 2, 2, 5),
                    PartPose.offsetAndRotation(0, 5, 0, 0.2F, 0, 0));
            PartDefinition thigh = root.addOrReplaceChild(side + "_thigh", CubeListBuilder.create().texOffs(0, 44).mirror(i == 1)
                    .addBox(-2, -3, -3.5F, 4, 10, 6), PartPose.offsetAndRotation(3.9F * x, 8, 3, -0.35F, 0, 0));
            PartDefinition shin = thigh.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(20, 44).mirror(i == 1)
                    .addBox(-1.2F, -1, -1.5F, 2, 9, 3), PartPose.offsetAndRotation(0, 6, 0, 0.8F, 0, 0));
            shin.addOrReplaceChild("foot", CubeListBuilder.create().texOffs(30, 44).mirror(i == 1).addBox(-1.7F, 0, -5, 3, 2, 7)
                    .texOffs(50, 44).addBox(x < 0 ? 0.8F : -1.6F, -2, -5.5F, 1, 3, 2), PartPose.offsetAndRotation(0, 7.3F, 0, -0.45F, 0, 0));
        }
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(ShelterRaptor r, float swing, float amount, float age, float headYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        amount = Math.min(1, amount);
        float phase = swing * 0.6F;
        right.step(phase, amount);
        left.step(phase + Mth.PI, amount);
        float bob = Mth.sin(phase * 2) * amount;
        body.y += bob * 0.8F;
        body.xRot = 0.03F * bob + 0.06F * amount;
        // head and tail answer each other, and the head stays level as a bird's does
        float yaw = headYaw * Mth.DEG_TO_RAD;
        neck.yRot = yaw * 0.5F;
        head.yRot = yaw * 0.5F;
        neck.xRot += 0.35F * amount + Mth.sin(age * 0.06F) * 0.02F;
        head.xRot += headPitch * Mth.DEG_TO_RAD - 0.35F * amount - body.xRot;
        tail.yRot = -yaw * 0.2F + Mth.sin(age * 0.05F) * 0.08F + Mth.sin(phase) * 0.15F * amount;
        tip.yRot = Mth.sin(age * 0.05F - 0.8F) * 0.12F + Mth.sin(phase - 0.8F) * 0.2F * amount;
        tail.xRot = 0.05F + bob * 0.04F;
        tip.xRot = -0.08F;
        jaw.xRot = 0.03F + Math.max(0, Mth.sin(age * 0.05F) - 0.9F) * 1.5F;
        if (attackTime > 0) {
            float bite = Mth.sin(attackTime * Mth.PI);
            neck.xRot += bite * 0.6F;
            jaw.xRot = bite * 0.8F;
        }
        rightArm.xRot += Mth.sin(age * 0.07F) * 0.05F;
        leftArm.xRot -= Mth.sin(age * 0.07F) * 0.05F;
        if (!r.onGround() && !r.isInWater()) {
            // a leap: legs forward, tail up
            right.thigh.xRot = -0.9F;
            left.thigh.xRot = -0.6F;
            tail.xRot = -0.25F;
        }
        float fold = Mth.lerp(age - r.tickCount, r.foldO, r.fold);
        if (fold > 0.01F) {
            body.y += 9 * fold;
            for (Leg leg : new Leg[] {right, left}) {
                leg.thigh.y += 9 * fold;
                leg.fold(fold);
            }
            neck.xRot += 0.5F * fold;
            head.xRot += -0.2F * fold;
            tail.yRot += 0.5F * fold;
            tip.yRot += 0.7F * fold;
        }
    }
}
