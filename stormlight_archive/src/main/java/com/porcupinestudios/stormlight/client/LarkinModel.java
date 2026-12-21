package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Larkin;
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
 * A larkin (canon: palm-sized, like a cremling with wings folding out of its back, solid silver eyes, an axehound's
 * snout): a shelled body in plates, a snouted head, six short legs and two pairs of thin wings, folded flat along the
 * back at rest and buzzing in flight. Texture 32x32: larkin.png.
 */
public class LarkinModel extends HierarchicalModel<Larkin> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("larkin"), "main");
    private final ModelPart root, body, head;
    private final ModelPart[] wings = new ModelPart[4], legs = new ModelPart[6];

    public LarkinModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = body.getChild("head");
        for (int i = 0; i < 4; i++) {
            wings[i] = body.getChild("wing" + i);
        }
        for (int i = 0; i < 6; i++) {
            legs[i] = body.getChild("leg" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-1.5f, -1.5f, -2, 3, 2, 4)
                .texOffs(0, 6).addBox(-1, -1.2f, 2, 2, 1.5f, 2)
                .texOffs(8, 6).addBox(-0.5f, -0.8f, 4, 1, 1, 1.5f),
                PartPose.offset(0, 22, 0));
        body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(14, 0).addBox(-1, -1, -2, 2, 2, 2)
                .texOffs(14, 4).addBox(-0.5f, -0.3f, -3.2f, 1, 1, 1.2f)        // the axehound snout
                .texOffs(20, 4).addBox(-1.2f, -0.9f, -1.6f, 0.4f, 0.6f, 0.6f).addBox(0.8f, -0.9f, -1.6f, 0.4f, 0.6f, 0.6f),  // silver eyes
                PartPose.offset(0, -0.5f, -2));
        for (int i = 0; i < 4; i++) {
            boolean left = i % 2 == 0;
            body.addOrReplaceChild("wing" + i, CubeListBuilder.create().texOffs(0, 12 + (i / 2) * 5)
                    .addBox(left ? 0 : -5, 0, -1, 5, 0, i < 2 ? 3 : 2),
                    PartPose.offset(left ? 0.5f : -0.5f, -1.6f, i < 2 ? -0.5f : 1.5f));
        }
        for (int i = 0; i < 6; i++) {
            float x = i % 2 == 0 ? 1.5f : -1.5f, z = -1.2f + (i / 2) * 1.4f;
            body.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(24, 0).addBox(-0.25f, 0, -0.25f, 0.5f, 2, 0.5f),
                    PartPose.offsetAndRotation(x, 0, z, 0, 0, i % 2 == 0 ? -0.5f : 0.5f));
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Larkin larkin, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = yaw * Mth.DEG_TO_RAD;
        head.xRot = pitch * Mth.DEG_TO_RAD;
        boolean flying = larkin.isFlying() && !larkin.isInSittingPose();
        for (int i = 0; i < 4; i++) {
            boolean left = i % 2 == 0;
            if (flying) {
                // a wasp's buzz: fast, the two pairs out of step
                float beat = Mth.sin(age * 2.6f + (i / 2) * Mth.PI) * 0.6f;
                wings[i].zRot = (left ? -1 : 1) * (0.25f + beat);
            } else {
                // folded back flat along the shell
                wings[i].yRot = (left ? -1 : 1) * 1.3f;
                wings[i].zRot = (left ? 1 : -1) * 0.1f;
            }
        }
        for (int i = 0; i < 6; i++) {
            legs[i].xRot = flying ? 0.6f : Mth.cos(limbSwing * 2 + i * 1.6f) * 0.6f * limbSwingAmount;
        }
        if (flying) {
            body.y += Mth.sin(age * 0.3f) * 0.4f;
        }
    }
}
