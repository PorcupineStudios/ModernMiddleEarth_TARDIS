package com.porcupinestudios.tardisrb.creature.ood.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** The Ood's boxes. Written by {@code tardis/tools/ood_art.py}, which paints the textures on the same boxes: change it there. */
final class OodShape {
    /** Joints in each of the face's tendrils, and how far each leans outwards at rest. */
    static final int[] TENDRILS = {3, 4, 4, 4, 4, 3, 3, 4, 3};
    static final float[] LEAN = {0.16F, 0.07F, 0.02F, -0.02F, -0.07F, -0.16F, 0.1F, 0F, -0.1F};
    static final int CORD = 6;

    private OodShape() {}

    /** The whole Ood. */
    static LayerDefinition whole() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4F, -9F, -4F, 8F, 8F, 8F, new CubeDeformation(0F))
                .texOffs(32, 0).addBox(-3F, -10F, -3F, 6F, 1F, 7F, new CubeDeformation(0.3F))
                .texOffs(60, 0).addBox(-3F, -8F, 4F, 6F, 6F, 1F, new CubeDeformation(0.3F))
                .texOffs(76, 0).addBox(-4F, -7F, -5F, 8F, 1F, 1F, new CubeDeformation(0.1F))
                .texOffs(96, 0).addBox(-3F, -5F, -5F, 6F, 4F, 2F, new CubeDeformation(0F))
                .texOffs(96, 8).addBox(-2F, -2F, -2F, 4F, 3F, 4F, new CubeDeformation(0.2F)),
                PartPose.offset(0F, 0F, 0F));
        head.addOrReplaceChild("great_brain", CubeListBuilder.create()
                .texOffs(0, 64).addBox(-5F, -14F, -2F, 10F, 8F, 9F, new CubeDeformation(0F))
                .texOffs(40, 64).addBox(-4F, -15F, -1F, 8F, 1F, 7F, new CubeDeformation(0.2F))
                .texOffs(72, 64).addBox(-4F, -12F, 7F, 8F, 6F, 2F, new CubeDeformation(0F)),
                PartPose.offset(0F, 0F, 0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-4F, 0F, -2F, 8F, 12F, 4F, new CubeDeformation(0F))
                .texOffs(24, 16).addBox(-4F, -1F, -2F, 8F, 3F, 4F, new CubeDeformation(0.35F)),
                PartPose.offset(0F, 0F, 0F));
        body.addOrReplaceChild("skirt", CubeListBuilder.create()
                .texOffs(48, 16).addBox(-4F, 0F, -2F, 8F, 11F, 4F, new CubeDeformation(0.45F)),
                PartPose.offset(0F, 10F, 0F));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(72, 16).addBox(-2F, -2F, -2F, 3F, 9F, 4F, new CubeDeformation(0F))
                .texOffs(86, 16).addBox(-2F, 6F, -2F, 3F, 2F, 4F, new CubeDeformation(0.25F))
                .texOffs(100, 16).addBox(-2F, 8F, -1F, 2F, 2F, 3F, new CubeDeformation(0F))
                .texOffs(110, 16).addBox(-2F, 10F, -1F, 1F, 2F, 3F, new CubeDeformation(0F)),
                PartPose.offset(-5F, 2F, 0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(72, 30).addBox(-1F, -2F, -2F, 3F, 9F, 4F, new CubeDeformation(0F))
                .texOffs(86, 30).addBox(-1F, 6F, -2F, 3F, 2F, 4F, new CubeDeformation(0.25F))
                .texOffs(100, 30).addBox(0F, 8F, -1F, 2F, 2F, 3F, new CubeDeformation(0F))
                .texOffs(110, 30).addBox(1F, 10F, -1F, 1F, 2F, 3F, new CubeDeformation(0F)),
                PartPose.offset(5F, 2F, 0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(0, 34).addBox(-2F, 0F, -2F, 4F, 9F, 4F, new CubeDeformation(0F))
                .texOffs(16, 34).addBox(-2F, 9F, -3F, 4F, 3F, 5F, new CubeDeformation(0.1F)),
                PartPose.offset(-1.9F, 12F, 0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(36, 34).addBox(-2F, 0F, -2F, 4F, 9F, 4F, new CubeDeformation(0F))
                .texOffs(52, 34).addBox(-2F, 9F, -3F, 4F, 3F, 5F, new CubeDeformation(0.1F)),
                PartPose.offset(1.9F, 12F, 0F));
        root.addOrReplaceChild("hindbrain", CubeListBuilder.create()
                .texOffs(0, 50).addBox(-2F, -2F, -2F, 4F, 4F, 4F, new CubeDeformation(0F))
                .texOffs(16, 50).addBox(-1F, -3F, -1F, 3F, 1F, 3F, new CubeDeformation(0.2F)),
                PartPose.offset(0F, 9F, -6F));
        root.addOrReplaceChild("sphere", CubeListBuilder.create()
                .texOffs(30, 50).addBox(-2F, -2F, -2F, 4F, 4F, 4F, new CubeDeformation(-0.25F))
                .texOffs(46, 50).addBox(-1F, -1F, -2F, 2F, 2F, 4F, new CubeDeformation(0.15F)),
                PartPose.offset(0F, 9F, -6F));
        PartDefinition tendril_0_0 = head.addOrReplaceChild("tendril_0_0", CubeListBuilder.create()
                .texOffs(64, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-2.5F, -2.4F, -4.6F));
        PartDefinition tendril_0_1 = tendril_0_0.addOrReplaceChild("tendril_0_1", CubeListBuilder.create()
                .texOffs(64, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_0_1.addOrReplaceChild("tendril_0_2", CubeListBuilder.create()
                .texOffs(64, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_1_0 = head.addOrReplaceChild("tendril_1_0", CubeListBuilder.create()
                .texOffs(68, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-1.5F, -2.1F, -5.2F));
        PartDefinition tendril_1_1 = tendril_1_0.addOrReplaceChild("tendril_1_1", CubeListBuilder.create()
                .texOffs(68, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_1_2 = tendril_1_1.addOrReplaceChild("tendril_1_2", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_1_2.addOrReplaceChild("tendril_1_3", CubeListBuilder.create()
                .texOffs(68, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_2_0 = head.addOrReplaceChild("tendril_2_0", CubeListBuilder.create()
                .texOffs(72, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-0.5F, -1.9F, -5.4F));
        PartDefinition tendril_2_1 = tendril_2_0.addOrReplaceChild("tendril_2_1", CubeListBuilder.create()
                .texOffs(72, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_2_2 = tendril_2_1.addOrReplaceChild("tendril_2_2", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_2_2.addOrReplaceChild("tendril_2_3", CubeListBuilder.create()
                .texOffs(72, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_3_0 = head.addOrReplaceChild("tendril_3_0", CubeListBuilder.create()
                .texOffs(64, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(0.5F, -1.9F, -5.4F));
        PartDefinition tendril_3_1 = tendril_3_0.addOrReplaceChild("tendril_3_1", CubeListBuilder.create()
                .texOffs(64, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_3_2 = tendril_3_1.addOrReplaceChild("tendril_3_2", CubeListBuilder.create()
                .texOffs(64, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_3_2.addOrReplaceChild("tendril_3_3", CubeListBuilder.create()
                .texOffs(64, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_4_0 = head.addOrReplaceChild("tendril_4_0", CubeListBuilder.create()
                .texOffs(68, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(1.5F, -2.1F, -5.2F));
        PartDefinition tendril_4_1 = tendril_4_0.addOrReplaceChild("tendril_4_1", CubeListBuilder.create()
                .texOffs(68, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_4_2 = tendril_4_1.addOrReplaceChild("tendril_4_2", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_4_2.addOrReplaceChild("tendril_4_3", CubeListBuilder.create()
                .texOffs(68, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_5_0 = head.addOrReplaceChild("tendril_5_0", CubeListBuilder.create()
                .texOffs(72, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(2.5F, -2.4F, -4.6F));
        PartDefinition tendril_5_1 = tendril_5_0.addOrReplaceChild("tendril_5_1", CubeListBuilder.create()
                .texOffs(72, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_5_1.addOrReplaceChild("tendril_5_2", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_6_0 = head.addOrReplaceChild("tendril_6_0", CubeListBuilder.create()
                .texOffs(64, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-2F, -1.4F, -4.2F));
        PartDefinition tendril_6_1 = tendril_6_0.addOrReplaceChild("tendril_6_1", CubeListBuilder.create()
                .texOffs(64, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_6_1.addOrReplaceChild("tendril_6_2", CubeListBuilder.create()
                .texOffs(64, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_7_0 = head.addOrReplaceChild("tendril_7_0", CubeListBuilder.create()
                .texOffs(68, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(0F, -1.2F, -4.5F));
        PartDefinition tendril_7_1 = tendril_7_0.addOrReplaceChild("tendril_7_1", CubeListBuilder.create()
                .texOffs(68, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_7_2 = tendril_7_1.addOrReplaceChild("tendril_7_2", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_7_2.addOrReplaceChild("tendril_7_3", CubeListBuilder.create()
                .texOffs(68, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_8_0 = head.addOrReplaceChild("tendril_8_0", CubeListBuilder.create()
                .texOffs(72, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(2F, -1.4F, -4.2F));
        PartDefinition tendril_8_1 = tendril_8_0.addOrReplaceChild("tendril_8_1", CubeListBuilder.create()
                .texOffs(72, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_8_1.addOrReplaceChild("tendril_8_2", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition cord_0 = head.addOrReplaceChild("cord_0", CubeListBuilder.create()
                .texOffs(100, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)),
                PartPose.offset(0F, -1F, -4.4F));
        PartDefinition cord_1 = cord_0.addOrReplaceChild("cord_1", CubeListBuilder.create()
                .texOffs(100, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition cord_2 = cord_1.addOrReplaceChild("cord_2", CubeListBuilder.create()
                .texOffs(100, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition cord_3 = cord_2.addOrReplaceChild("cord_3", CubeListBuilder.create()
                .texOffs(100, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition cord_4 = cord_3.addOrReplaceChild("cord_4", CubeListBuilder.create()
                .texOffs(100, 62).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)),
                PartPose.offset(0F, 2F, 0F));
        cord_4.addOrReplaceChild("cord_5", CubeListBuilder.create()
                .texOffs(100, 65).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0F)),
                PartPose.offset(0F, 2F, 0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    /** The head alone, for colonists (API {@code ColonistHeads}). */
    static LayerDefinition head() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4F, -9F, -4F, 8F, 8F, 8F, new CubeDeformation(0F))
                .texOffs(32, 0).addBox(-3F, -10F, -3F, 6F, 1F, 7F, new CubeDeformation(0.3F))
                .texOffs(60, 0).addBox(-3F, -8F, 4F, 6F, 6F, 1F, new CubeDeformation(0.3F))
                .texOffs(76, 0).addBox(-4F, -7F, -5F, 8F, 1F, 1F, new CubeDeformation(0.1F))
                .texOffs(96, 0).addBox(-3F, -5F, -5F, 6F, 4F, 2F, new CubeDeformation(0F))
                .texOffs(96, 8).addBox(-2F, -2F, -2F, 4F, 3F, 4F, new CubeDeformation(0.2F)),
                PartPose.offset(0F, 0F, 0F));
        PartDefinition tendril_0_0 = head.addOrReplaceChild("tendril_0_0", CubeListBuilder.create()
                .texOffs(64, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-2.5F, -2.4F, -4.6F));
        PartDefinition tendril_0_1 = tendril_0_0.addOrReplaceChild("tendril_0_1", CubeListBuilder.create()
                .texOffs(64, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_0_1.addOrReplaceChild("tendril_0_2", CubeListBuilder.create()
                .texOffs(64, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_1_0 = head.addOrReplaceChild("tendril_1_0", CubeListBuilder.create()
                .texOffs(68, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-1.5F, -2.1F, -5.2F));
        PartDefinition tendril_1_1 = tendril_1_0.addOrReplaceChild("tendril_1_1", CubeListBuilder.create()
                .texOffs(68, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_1_2 = tendril_1_1.addOrReplaceChild("tendril_1_2", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_1_2.addOrReplaceChild("tendril_1_3", CubeListBuilder.create()
                .texOffs(68, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_2_0 = head.addOrReplaceChild("tendril_2_0", CubeListBuilder.create()
                .texOffs(72, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-0.5F, -1.9F, -5.4F));
        PartDefinition tendril_2_1 = tendril_2_0.addOrReplaceChild("tendril_2_1", CubeListBuilder.create()
                .texOffs(72, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_2_2 = tendril_2_1.addOrReplaceChild("tendril_2_2", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_2_2.addOrReplaceChild("tendril_2_3", CubeListBuilder.create()
                .texOffs(72, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_3_0 = head.addOrReplaceChild("tendril_3_0", CubeListBuilder.create()
                .texOffs(64, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(0.5F, -1.9F, -5.4F));
        PartDefinition tendril_3_1 = tendril_3_0.addOrReplaceChild("tendril_3_1", CubeListBuilder.create()
                .texOffs(64, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_3_2 = tendril_3_1.addOrReplaceChild("tendril_3_2", CubeListBuilder.create()
                .texOffs(64, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_3_2.addOrReplaceChild("tendril_3_3", CubeListBuilder.create()
                .texOffs(64, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_4_0 = head.addOrReplaceChild("tendril_4_0", CubeListBuilder.create()
                .texOffs(68, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(1.5F, -2.1F, -5.2F));
        PartDefinition tendril_4_1 = tendril_4_0.addOrReplaceChild("tendril_4_1", CubeListBuilder.create()
                .texOffs(68, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_4_2 = tendril_4_1.addOrReplaceChild("tendril_4_2", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_4_2.addOrReplaceChild("tendril_4_3", CubeListBuilder.create()
                .texOffs(68, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_5_0 = head.addOrReplaceChild("tendril_5_0", CubeListBuilder.create()
                .texOffs(72, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(2.5F, -2.4F, -4.6F));
        PartDefinition tendril_5_1 = tendril_5_0.addOrReplaceChild("tendril_5_1", CubeListBuilder.create()
                .texOffs(72, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_5_1.addOrReplaceChild("tendril_5_2", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_6_0 = head.addOrReplaceChild("tendril_6_0", CubeListBuilder.create()
                .texOffs(64, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(-2F, -1.4F, -4.2F));
        PartDefinition tendril_6_1 = tendril_6_0.addOrReplaceChild("tendril_6_1", CubeListBuilder.create()
                .texOffs(64, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_6_1.addOrReplaceChild("tendril_6_2", CubeListBuilder.create()
                .texOffs(64, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_7_0 = head.addOrReplaceChild("tendril_7_0", CubeListBuilder.create()
                .texOffs(68, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(0F, -1.2F, -4.5F));
        PartDefinition tendril_7_1 = tendril_7_0.addOrReplaceChild("tendril_7_1", CubeListBuilder.create()
                .texOffs(68, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_7_2 = tendril_7_1.addOrReplaceChild("tendril_7_2", CubeListBuilder.create()
                .texOffs(68, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_7_2.addOrReplaceChild("tendril_7_3", CubeListBuilder.create()
                .texOffs(68, 59).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.18F)),
                PartPose.offset(0F, 2F, 0F));
        PartDefinition tendril_8_0 = head.addOrReplaceChild("tendril_8_0", CubeListBuilder.create()
                .texOffs(72, 50).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.12F)),
                PartPose.offset(2F, -1.4F, -4.2F));
        PartDefinition tendril_8_1 = tendril_8_0.addOrReplaceChild("tendril_8_1", CubeListBuilder.create()
                .texOffs(72, 53).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(0.02F)),
                PartPose.offset(0F, 2F, 0F));
        tendril_8_1.addOrReplaceChild("tendril_8_2", CubeListBuilder.create()
                .texOffs(72, 56).addBox(-0.5F, 0F, -0.5F, 1F, 2F, 1F, new CubeDeformation(-0.08F)),
                PartPose.offset(0F, 2F, 0F));
        return LayerDefinition.create(mesh, 128, 128);
    }
}
