package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.PurelakeFish;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** A Purelake fish: a slim body, a fin along the back, side fins and a forked tail. Texture 32x16. */
public class PurelakeFishModel extends HierarchicalModel<PurelakeFish> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("purelake_fish"), "main");
    private final ModelPart root, body, tail;

    public PurelakeFishModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.tail = body.getChild("tail");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p = mesh.getRoot();
        PartDefinition body = p.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1, -1.5f, -3, 2, 3, 6)
                .texOffs(16, 0).addBox(0, -3, -1, 0, 2, 4)
                .texOffs(16, 6).addBox(-2, 0, -1.5f, 1, 0, 2).addBox(1, 0, -1.5f, 1, 0, 2),
                PartPose.offset(0, 22.5f, 0));
        body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 9).addBox(0, -2, 0, 0, 4, 4),
                PartPose.offset(0, 0, 3));
        return LayerDefinition.create(mesh, 32, 16);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(PurelakeFish fish, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        float rate = fish.isInWater() ? (fish.scattering() ? 2.2f : 1.0f) : 1.6f;
        tail.yRot = -Mth.sin(age * 0.6f * rate) * 0.5f * rate;
        body.yRot = Mth.sin(age * 0.6f * rate) * 0.08f;
        body.zRot = fish.isInWater() ? 0 : Mth.HALF_PI;
    }
}
