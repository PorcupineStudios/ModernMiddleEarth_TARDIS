package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Mink;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** A mink: a long low body, a small wedge head with round ears, short legs and a bushy tail. Texture 32x32: mink.png. */
public class MinkModel extends HierarchicalModel<Mink> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("mink"), "main");
    private final ModelPart root, body, head, tail;
    private final ModelPart[] legs = new ModelPart[4];

    public MinkModel(ModelPart root) {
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
        p.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -1.5f, -4, 3, 3, 8),
                PartPose.offset(0, 20.5f, 0));
        p.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 11).addBox(-1.5f, -1.5f, -3, 3, 3, 3)
                .texOffs(12, 11).addBox(-1, -0.5f, -4, 2, 1.5f, 1)
                .texOffs(18, 11).addBox(-1.5f, -2.5f, -1.5f, 1, 1, 1).addBox(0.5f, -2.5f, -1.5f, 1, 1, 1),
                PartPose.offset(0, 20, -4));
        p.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 17).addBox(-1, -1, 0, 2, 2, 6),
                PartPose.offsetAndRotation(0, 20, 4, -0.35f, 0, 0));
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? 1 : -1, z = i < 2 ? -3 : 3;
            p.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(22, 0).addBox(-0.5f, 0, -0.5f, 1, 2, 1),
                    PartPose.offset(x, 22, z));
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Mink mink, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = yaw * Mth.DEG_TO_RAD;
        head.xRot = pitch * Mth.DEG_TO_RAD;
        // a bounding run: the body arches, legs in pairs
        float run = limbSwing * 1.2f;
        body.xRot = Mth.sin(run) * 0.15f * limbSwingAmount;
        legs[0].xRot = legs[1].xRot = Mth.cos(run) * 1.1f * limbSwingAmount;
        legs[2].xRot = legs[3].xRot = -Mth.cos(run) * 1.1f * limbSwingAmount;
        tail.xRot += Mth.sin(age * 0.2f) * 0.08f + Mth.cos(run) * 0.2f * limbSwingAmount;
        tail.yRot = Mth.sin(age * 0.13f) * 0.15f;
    }
}
