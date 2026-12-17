package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.MaratDisc;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * A Marat disc (canon: disc-shaped and clawed; the rest is our guess): a flat round shell, stepped to look round, low on
 * short legs, with two claws in front. Texture (32x32) from the export: marat_disc.png.
 */
public class MaratDiscModel extends HierarchicalModel<MaratDisc> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("marat_disc"), "main");
    private final ModelPart root, left, right;
    private final ModelPart[] legs = new ModelPart[4];

    public MaratDiscModel(ModelPart root) {
        this.root = root;
        left = root.getChild("claw_left");
        right = root.getChild("claw_right");
        for (int i = 0; i < 4; i++) {
            legs[i] = root.getChild("leg" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        // the shell: a broad flat plate, a narrower cross plate so the outline reads round, a low dome on top
        parts.addOrReplaceChild("shell", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0f, -2.0f, -3.0f, 8, 2, 6)
                .texOffs(0, 8).addBox(-3.0f, -2.0f, -4.0f, 6, 2, 8)
                .texOffs(0, 18).addBox(-2.5f, -3.0f, -2.5f, 5, 1, 5),
                PartPose.offset(0, 23.0f, 0));
        parts.addOrReplaceChild("claw_left", CubeListBuilder.create().texOffs(20, 24).addBox(-0.5f, -0.5f, -3.0f, 1, 1, 3),
                PartPose.offset(1.8f, 22.5f, -3.5f));
        parts.addOrReplaceChild("claw_right", CubeListBuilder.create().texOffs(20, 24).addBox(-0.5f, -0.5f, -3.0f, 1, 1, 3),
                PartPose.offset(-1.8f, 22.5f, -3.5f));
        for (int i = 0; i < 4; i++) {
            float x = (i % 2 == 0 ? 1 : -1) * 3.0f, z = i < 2 ? -1.5f : 1.5f;
            parts.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(28, 24).addBox(-0.5f, 0, -0.5f, 1, 1, 1),
                    PartPose.offset(x, 23.0f, z));
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(MaratDisc disc, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        for (int i = 0; i < 4; i++) {
            float phase = (i == 0 || i == 3) ? 0 : Mth.PI;
            legs[i].xRot = Mth.cos(limbSwing * 2.0f + phase) * 0.8f * limbSwingAmount;
        }
        // the claws pick at the ground now and then
        float pick = Math.max(0, Mth.sin(age * 0.15f)) * 0.5f;
        left.xRot = pick;
        right.xRot = Math.max(0, Mth.sin(age * 0.15f + 1.7f)) * 0.5f;
    }
}
