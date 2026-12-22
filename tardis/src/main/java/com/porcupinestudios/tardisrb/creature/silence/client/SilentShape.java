package com.porcupinestudios.tardisrb.creature.silence.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The Silent's boxes. Written by {@code tools/silence_art.py}, which paints the skin to fit: don't edit. */
final class SilentShape {
    private SilentShape() {}

    static LayerDefinition create() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.25F, 0F, -2.25F, 8.5F, 14F, 4.5F)
                .texOffs(104, 45).addBox(-5.25F, 0.5F, -1.75F, 1.25F, 3F, 3.5F)
                .texOffs(115, 45).addBox(4F, 0.5F, -1.75F, 1.25F, 3F, 3.5F)
                .texOffs(47, 55).addBox(-2F, -0.75F, -2F, 4F, 1F, 4F),
                PartPose.offset(0F, -6F, 0F));
        body.addOrReplaceChild("skirt", CubeListBuilder.create()
                .texOffs(86, 34).addBox(-4.5F, -0.5F, -2.5F, 9F, 4F, 5F),
                PartPose.offset(0F, 14F, 0F));
        body.addOrReplaceChild("robe", CubeListBuilder.create()
                .texOffs(34, 20).addBox(-4.75F, -0.5F, -2.75F, 9.5F, 7F, 5.5F)
                .texOffs(61, 0).addBox(-5.25F, 6.5F, -3.25F, 10.5F, 9F, 6.5F),
                PartPose.offset(0F, 14F, 0F));
        body.addOrReplaceChild("neck", CubeListBuilder.create()
                .texOffs(18, 55).addBox(-1.5F, -2.5F, -1.25F, 3F, 3F, 3F),
                PartPose.offset(0F, 0F, 0F));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 20).addBox(-4F, -8.5F, -4.25F, 8F, 4F, 8.5F)
                .texOffs(0, 34).addBox(-4.5F, -7.75F, -3.5F, 9F, 2.5F, 7F)
                .texOffs(56, 34).addBox(-3.5F, -9.75F, -3.75F, 7F, 1.25F, 7.5F)
                .texOffs(28, 45).addBox(-2.75F, -10.5F, -2.75F, 5.5F, 0.75F, 5.5F)
                .texOffs(64, 55).addBox(-3.25F, -8.25F, 4.25F, 6.5F, 4F, 1F)
                .texOffs(20, 62).addBox(-2.25F, -7.5F, 5.25F, 4.5F, 2.5F, 0.5F)
                .texOffs(4, 62).addBox(-3.5F, -7.75F, -4.75F, 7F, 2.25F, 0.5F)
                .texOffs(54, 62).addBox(-3.25F, -4.75F, -4.5F, 6.5F, 1F, 1F)
                .texOffs(0, 45).addBox(-3.25F, -4.5F, -3.25F, 6.5F, 1.5F, 7F)
                .texOffs(33, 34).addBox(-2.75F, -4F, -3.5F, 5.5F, 4F, 5.5F)
                .texOffs(106, 55).addBox(-3.25F, -2.25F, -3.75F, 1.25F, 1F, 2.75F)
                .texOffs(115, 55).addBox(2F, -2.25F, -3.75F, 1.25F, 1F, 2.75F)
                .texOffs(49, 62).addBox(-0.5F, -3.75F, -4F, 1F, 2.25F, 0.75F),
                PartPose.offset(0F, -2F, 0F));
        head.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0, 55).addBox(-2F, -0.5F, -4.25F, 4F, 1.5F, 4.5F),
                PartPose.offset(0F, 0F, 1F));
        head.addOrReplaceChild("maw", CubeListBuilder.create()
                .texOffs(89, 45).addBox(-1.75F, -1F, -4F, 3.5F, 2.75F, 3.5F),
                PartPose.offset(0F, 0F, 1F));
        PartDefinition rightArm = body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(65, 20).addBox(-1.75F, -1F, -1.5F, 3F, 9F, 3F),
                PartPose.offset(-5.5F, 1.25F, 0F));
        PartDefinition rightForearm = rightArm.addOrReplaceChild("right_forearm", CubeListBuilder.create()
                .texOffs(91, 20).addBox(-1.25F, 0F, -1.25F, 2.5F, 8F, 2.5F)
                .texOffs(31, 62).addBox(-1F, 8F, -1F, 2F, 0.5F, 2F),
                PartPose.offset(-0.25F, 8F, 0F));
        rightForearm.addOrReplaceChild("right_hand", CubeListBuilder.create()
                .texOffs(80, 55).addBox(-0.75F, 0F, -1.25F, 1.5F, 2.5F, 2.5F)
                .texOffs(31, 55).addBox(-0.5F, 2.5F, -1.25F, 0.75F, 4.5F, 0.75F)
                .texOffs(35, 55).addBox(-0.5F, 2.5F, -0.35F, 0.75F, 5F, 0.75F)
                .texOffs(98, 55).addBox(-0.5F, 2.5F, 0.5F, 0.75F, 4.25F, 0.75F)
                .texOffs(124, 55).addBox(-0.25F, 1F, -2F, 0.75F, 3F, 0.75F),
                PartPose.offset(0F, 8.5F, 0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(27, 0).addBox(-2F, 0F, -2F, 4F, 15F, 4F)
                .texOffs(51, 45).addBox(-1.75F, 15F, -3.5F, 3.5F, 1F, 5.5F),
                PartPose.offset(-2.1F, 8F, 0F));
        PartDefinition leftArm = body.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(78, 20).addBox(-1.25F, -1F, -1.5F, 3F, 9F, 3F),
                PartPose.offset(5.5F, 1.25F, 0F));
        PartDefinition leftForearm = leftArm.addOrReplaceChild("left_forearm", CubeListBuilder.create()
                .texOffs(102, 20).addBox(-1.25F, 0F, -1.25F, 2.5F, 8F, 2.5F)
                .texOffs(40, 62).addBox(-1F, 8F, -1F, 2F, 0.5F, 2F),
                PartPose.offset(0.25F, 8F, 0F));
        leftForearm.addOrReplaceChild("left_hand", CubeListBuilder.create()
                .texOffs(89, 55).addBox(-0.75F, 0F, -1.25F, 1.5F, 2.5F, 2.5F)
                .texOffs(39, 55).addBox(-0.25F, 2.5F, -1.25F, 0.75F, 4.5F, 0.75F)
                .texOffs(43, 55).addBox(-0.25F, 2.5F, -0.35F, 0.75F, 5F, 0.75F)
                .texOffs(102, 55).addBox(-0.25F, 2.5F, 0.5F, 0.75F, 4.25F, 0.75F)
                .texOffs(0, 62).addBox(-0.5F, 1F, -2F, 0.75F, 3F, 0.75F),
                PartPose.offset(0F, 8.5F, 0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(44, 0).addBox(-2F, 0F, -2F, 4F, 15F, 4F)
                .texOffs(70, 45).addBox(-1.75F, 15F, -3.5F, 3.5F, 1F, 5.5F),
                PartPose.offset(2.1F, 8F, 0F));
        return LayerDefinition.create(mesh, 128, 128);
    }
}
