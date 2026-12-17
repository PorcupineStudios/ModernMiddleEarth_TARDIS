package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Lurg;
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
 * A lurg (canon: fist-sized, six legs that grip stone, eyes in the middle of its back): a low slick body, three legs a
 * side splayed out like a gecko's, and two eye bumps on top. Texture (32x32) from the export: lurg.png.
 */
public class LurgModel extends HierarchicalModel<Lurg> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("lurg"), "main");
    private final ModelPart root;
    private final ModelPart[] legs = new ModelPart[6];

    public LurgModel(ModelPart root) {
        this.root = root;
        for (int i = 0; i < 6; i++) {
            legs[i] = root.getChild("leg" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        parts.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-2.5f, -3.0f, -3.0f, 5, 3, 6)
                .texOffs(0, 16).addBox(-1.5f, -3.8f, -0.5f, 1, 1, 1).addBox(0.5f, -3.8f, -0.5f, 1, 1, 1),
                PartPose.offset(0, 23.0f, 0));
        for (int i = 0; i < 6; i++) {
            boolean left = i % 2 == 0;
            float z = -2.0f + (i / 2) * 2.0f;
            CubeListBuilder leg = CubeListBuilder.create().texOffs(0, 12).mirror(!left)
                    .addBox(left ? 0 : -2.5f, -0.5f, -0.5f, 2.5f, 1, 1);
            parts.addOrReplaceChild("leg" + i, leg, PartPose.offsetAndRotation(left ? 2.5f : -2.5f, 22.5f, z,
                    0, 0, left ? 0.5f : -0.5f));
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Lurg lurg, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        for (int i = 0; i < 6; i++) {
            boolean left = i % 2 == 0;
            // alternating tripods, as six-legged walkers go: legs 0, 3, 4 against 1, 2, 5
            float phase = (i == 0 || i == 3 || i == 4) ? 0 : Mth.PI;
            legs[i].yRot = Mth.cos(limbSwing * 1.6f + phase) * 0.6f * limbSwingAmount * (left ? 1 : -1);
            legs[i].zRot = (left ? 0.5f : -0.5f) + (lurg.onGround() ? 0 : (left ? -0.6f : 0.6f));
        }
    }
}
