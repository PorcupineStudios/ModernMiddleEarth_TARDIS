package com.porcupinestudios.tardisrb.creature.silurian.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silurian.Silurian;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * A Silurian's body: a crested head with fins, a mask that can come off, armour or a robe, a tongue. The texture's
 * layout is written out again in {@code tardis/tools/silurian_art.py}, which paints it.
 */
public final class SilurianModel extends HumanoidModel<Silurian> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("silurian"), "main");

    private final ModelPart mask;
    private final ModelPart eye;
    private final ModelPart tongue;
    private final ModelPart robe;
    private final ModelPart cuirass;
    private final ModelPart[] armour;

    public SilurianModel(ModelPart root) {
        super(root);
        mask = head.getChild("mask");
        eye = head.getChild("eye");
        tongue = head.getChild("tongue");
        robe = body.getChild("robe");
        cuirass = body.getChild("cuirass");
        armour = new ModelPart[] {rightArm.getChild("shoulder"), leftArm.getChild("shoulder"),
            rightLeg.getChild("tasset"), leftLeg.getChild("tasset")};
        hat.visible = false;
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8),
                PartPose.ZERO);
        // three ridges swept back over the skull, and a fin behind each cheek
        head.addOrReplaceChild("crest", CubeListBuilder.create().texOffs(64, 0).addBox(-1, -2, -4, 2, 3, 9),
                PartPose.offsetAndRotation(0, -8, 0.5F, 0.16F, 0, 0));
        head.addOrReplaceChild("crest_right", CubeListBuilder.create().texOffs(86, 0).addBox(-0.5F, -1.5F, -3, 1, 2, 8),
                PartPose.offsetAndRotation(-3, -8, 0, 0.1F, -0.14F, -0.25F));
        head.addOrReplaceChild("crest_left", CubeListBuilder.create().texOffs(86, 0).mirror().addBox(-0.5F, -1.5F, -3, 1, 2, 8),
                PartPose.offsetAndRotation(3, -8, 0, 0.1F, 0.14F, 0.25F));
        head.addOrReplaceChild("fin_right", CubeListBuilder.create().texOffs(104, 0).addBox(-1, -2, 0, 1, 4, 3),
                PartPose.offsetAndRotation(-3.8F, -3, 0, 0, -0.55F, 0));
        head.addOrReplaceChild("fin_left", CubeListBuilder.create().texOffs(104, 0).mirror().addBox(0, -2, 0, 1, 4, 3),
                PartPose.offsetAndRotation(3.8F, -3, 0, 0, 0.55F, 0));
        head.addOrReplaceChild("brow", CubeListBuilder.create().texOffs(112, 8).addBox(-3.5F, -5.6F, -4.5F, 7, 1, 1), PartPose.ZERO);
        head.addOrReplaceChild("eye", CubeListBuilder.create().texOffs(112, 0).addBox(-1, -7.8F, -4.6F, 2, 2, 1), PartPose.ZERO);
        head.addOrReplaceChild("tongue", CubeListBuilder.create().texOffs(0, 64).addBox(-0.5F, -0.5F, -10, 1, 1, 10),
                PartPose.offset(0, -1.6F, -3.8F));
        PartDefinition mask = head.addOrReplaceChild("mask", CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4, -8.4F, -4, 8, 9, 8, new CubeDeformation(0.55F)), PartPose.ZERO);
        mask.addOrReplaceChild("beak", CubeListBuilder.create().texOffs(64, 12).addBox(-1, -5, -6, 2, 5, 2),
                PartPose.rotation(0.06F, 0, 0));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 32).addBox(-4, 0, -2, 8, 12, 4),
                PartPose.ZERO);
        body.addOrReplaceChild("cuirass", CubeListBuilder.create().texOffs(40, 48).addBox(-4, 0, -2, 8, 7, 4, new CubeDeformation(0.45F)),
                PartPose.ZERO);
        body.addOrReplaceChild("robe", CubeListBuilder.create().texOffs(88, 32).addBox(-4, 0, -2, 8, 12, 4, new CubeDeformation(0.7F)),
                PartPose.offset(0, 9.6F, 0));
        PartDefinition right = root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(24, 32).addBox(-3, -2, -2, 4, 12, 4),
                PartPose.offset(-5, 2, 0));
        PartDefinition left = root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 32).addBox(-1, -2, -2, 4, 12, 4),
                PartPose.offset(5, 2, 0));
        right.addOrReplaceChild("shoulder", CubeListBuilder.create().texOffs(0, 48).addBox(-4, -3, -2.5F, 5, 4, 5),
                PartPose.rotation(0, 0, 0.12F));
        left.addOrReplaceChild("shoulder", CubeListBuilder.create().texOffs(0, 48).mirror().addBox(-1, -3, -2.5F, 5, 4, 5),
                PartPose.rotation(0, 0, -0.12F));
        PartDefinition rightLeg = root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(56, 32).addBox(-2, 0, -2, 4, 12, 4),
                PartPose.offset(-1.9F, 12, 0));
        PartDefinition leftLeg = root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(72, 32).addBox(-2, 0, -2, 4, 12, 4),
                PartPose.offset(1.9F, 12, 0));
        rightLeg.addOrReplaceChild("tasset", CubeListBuilder.create().texOffs(24, 48).addBox(-2.3F, -1, -2.8F, 4, 6, 1), PartPose.ZERO);
        leftLeg.addOrReplaceChild("tasset", CubeListBuilder.create().texOffs(24, 48).mirror().addBox(-1.7F, -1, -2.8F, 4, 6, 1), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(Silurian s, float swing, float amount, float age, float headYaw, float headPitch) {
        super.setupAnim(s, swing, amount, age, headYaw, headPitch);
        boolean armoured = s.armoured();
        mask.visible = s.masked();
        eye.visible = s.thirdEye();
        robe.visible = !armoured;
        cuirass.visible = armoured;
        for (ModelPart p : armour) {
            p.visible = armoured;
        }
        float partial = age - s.tickCount;
        float in = s.tickCount - s.actStart + partial;
        // breathing slowly, and the quick sniff to one side now and then
        float breath = Mth.sin(age * 0.07F) * 0.02F;
        body.xRot += breath;
        head.zRot = Mth.sin(age * 0.11F + s.getId()) > 0.96F ? 0.12F : 0;
        robe.xRot = Mth.abs(Mth.sin(swing * 0.66F)) * amount * 0.25F;
        tongue.visible = false;
        switch (s.act()) {
            case TONGUE -> {
                // draws back, then the tongue is out for three ticks
                float back = Mth.clamp(in / 9, 0, 1);
                boolean out = in >= 9 && in < 14;
                head.xRot += out ? 0.25F : -0.35F * back;
                body.xRot += out ? 0.25F : -0.1F * back;
                rightArm.xRot = leftArm.xRot = 0.5F * back;
                tongue.visible = in >= 8 && in < 15;
                tongue.zScale = Mth.clamp(1 - Math.abs(in - 11) / 4, 0.1F, 1) * 3.4F;
            }
            case AIM -> {
                float up = Mth.clamp(in / 6, 0, 1);
                rightArm.xRot = Mth.lerp(up, rightArm.xRot, -Mth.HALF_PI + head.xRot);
                rightArm.yRot = Mth.lerp(up, rightArm.yRot, -0.1F + head.yRot);
                leftArm.xRot = Mth.lerp(up, leftArm.xRot, -Mth.HALF_PI + 0.1F + head.xRot);
                leftArm.yRot = Mth.lerp(up, leftArm.yRot, 0.6F + head.yRot);
            }
            case EYE -> {
                float up = Mth.clamp(in / 10, 0, 1);
                float sway = Mth.sin(age * 0.15F) * 0.08F;
                rightArm.xRot = Mth.lerp(up, rightArm.xRot, -1.1F + sway);
                leftArm.xRot = Mth.lerp(up, leftArm.xRot, -1.1F - sway);
                rightArm.zRot = 0.5F * up;
                leftArm.zRot = -0.5F * up;
                head.xRot += 0.12F;
            }
            default -> {
                // a hunter's lean when it runs
                body.xRot += amount * 0.12F;
            }
        }
        float fold = Mth.lerp(partial, s.foldO, s.fold);
        if (fold > 0.01F) {
            // the cold: chin on the chest, arms wrapped round, knees up
            head.xRot = Mth.lerp(fold, head.xRot, 0.7F);
            head.yRot *= 1 - fold;
            body.xRot = Mth.lerp(fold, body.xRot, 0.35F);
            rightArm.xRot = Mth.lerp(fold, rightArm.xRot, -0.9F);
            leftArm.xRot = Mth.lerp(fold, leftArm.xRot, -0.9F);
            rightArm.yRot = Mth.lerp(fold, rightArm.yRot, -0.7F);
            leftArm.yRot = Mth.lerp(fold, leftArm.yRot, 0.7F);
            rightLeg.xRot = Mth.lerp(fold, rightLeg.xRot, -1.45F);
            leftLeg.xRot = Mth.lerp(fold, leftLeg.xRot, -1.45F);
            rightLeg.yRot = 0.15F * fold;
            leftLeg.yRot = -0.15F * fold;
            robe.xRot = -1.2F * fold;
        }
        hat.copyFrom(head);
    }
}
