package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Rat;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** A rat: a hunched body, a pointed head with round ears, short legs and a long bare tail. Texture 32x32: rat.png. */
public class RatModel extends HierarchicalModel<Rat> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("rat"), "main");
    private final ModelPart root, body, head, tail;
    private final ModelPart[] legs = new ModelPart[4];

    public RatModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = root.getChild("head");
        this.tail = root.getChild("tail");
        for (int i = 0; i < 4; i++) {
            legs[i] = root.getChild("leg" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p = mesh.getRoot();
        p.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -2, -3, 3, 3, 6),
                PartPose.offsetAndRotation(0, 21.5f, 0, -0.12f, 0, 0));
        p.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 9).addBox(-1, -1, -2.5f, 2, 2, 3)
                .texOffs(10, 9).addBox(-0.5f, -0.3f, -3.5f, 1, 1, 1)
                .texOffs(14, 9).addBox(-1.6f, -2, -1, 1, 1, 0.5f).addBox(0.6f, -2, -1, 1, 1, 0.5f),
                PartPose.offset(0, 21, -3));
        p.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 15).addBox(-0.5f, -0.5f, 0, 1, 1, 7),
                PartPose.offsetAndRotation(0, 21, 3, -0.2f, 0, 0));     // drooping to the ground
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? 1 : -1, z = i < 2 ? -2 : 2;
            p.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(18, 0).addBox(-0.5f, 0, -0.5f, 1, 1.5f, 1),
                    PartPose.offset(x, 22.5f, z));
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Rat rat, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = yaw * Mth.DEG_TO_RAD;
        head.xRot = pitch * Mth.DEG_TO_RAD + Mth.sin(age * 0.9f) * 0.04f;     // sniffing
        float run = limbSwing * 1.6f;
        legs[0].xRot = legs[3].xRot = Mth.cos(run) * 1.0f * limbSwingAmount;
        legs[1].xRot = legs[2].xRot = -Mth.cos(run) * 1.0f * limbSwingAmount;
        tail.yRot = Mth.sin(age * 0.2f) * 0.3f + Mth.sin(run) * 0.3f * limbSwingAmount;
    }
}
