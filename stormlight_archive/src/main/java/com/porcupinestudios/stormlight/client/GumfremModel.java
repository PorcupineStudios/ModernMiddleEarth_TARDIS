package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Gumfrem;
import net.minecraft.client.model.AgeableHierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * A gumfrem (canon: chull-like; the look is ours): a round, low body under overlapping soft plates, a blunt head carried
 * low with two short feelers, six stubby legs. Texture 64x64: gumfrem.png. Calves at half size.
 */
public class GumfremModel extends AgeableHierarchicalModel<Gumfrem> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("gumfrem"), "main");
    private final ModelPart root, head;
    private final ModelPart[] legs = new ModelPart[6];
    private final ModelPart[] feelers = new ModelPart[2];

    public GumfremModel(ModelPart root) {
        super(0.5f, 24.0f);
        this.root = root;
        ModelPart body = root.getChild("body");
        this.head = body.getChild("head");
        feelers[0] = head.getChild("feeler0");
        feelers[1] = head.getChild("feeler1");
        for (int i = 0; i < 6; i++) {
            legs[i] = root.getChild("leg" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p = mesh.getRoot();
        PartDefinition body = p.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6, -6, -7, 12, 6, 14)                    // the body
                .texOffs(0, 20).addBox(-5, -9, -6, 10, 3, 5)                    // front plate
                .texOffs(0, 28).addBox(-5.5f, -9.5f, -1.5f, 11, 3, 5)           // middle plate
                .texOffs(32, 20).addBox(-5, -8.5f, 3, 10, 3, 4),                // back plate
                PartPose.offset(0, 20, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(32, 28).addBox(-3, -2, -5, 6, 4, 5),
                PartPose.offset(0, -2, -7));
        head.addOrReplaceChild("feeler0", CubeListBuilder.create().texOffs(0, 36).addBox(-0.5f, -0.5f, -4, 1, 1, 4),
                PartPose.offsetAndRotation(-2, -1, -5, 0.3f, 0.3f, 0));
        head.addOrReplaceChild("feeler1", CubeListBuilder.create().texOffs(0, 36).addBox(-0.5f, -0.5f, -4, 1, 1, 4),
                PartPose.offsetAndRotation(2, -1, -5, 0.3f, -0.3f, 0));
        for (int i = 0; i < 6; i++) {
            float x = i % 2 == 0 ? 5 : -5, z = -4.5f + (i / 2) * 4.5f;
            p.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(12, 36).addBox(-1, 0, -1, 2, 4, 2),
                    PartPose.offset(x, 20, z));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Gumfrem g, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = yaw * Mth.DEG_TO_RAD * 0.6f;
        head.xRot = pitch * Mth.DEG_TO_RAD * 0.5f;
        for (int i = 0; i < 2; i++) {
            feelers[i].xRot += Mth.sin(age * 0.15f + i) * 0.15f;
        }
        // a plodding six-legged walk: alternate tripods
        for (int i = 0; i < 6; i++) {
            boolean a = (i == 0 || i == 3 || i == 4);
            legs[i].xRot = Mth.cos(limbSwing * 0.9f + (a ? 0 : Mth.PI)) * 0.7f * limbSwingAmount;
        }
    }
}
