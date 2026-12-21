package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Santhid;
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
 * A santhid (canon: a great gnarled shell crusted with weed and small crystals over a knotted grey-blue body, mighty
 * fins, two huge eyes in folds at the sides of its head, thick blue tendrils trailing deep). Drawn a third of size and
 * scaled up three times by {@link SanthidRenderer}. Texture 128x128: santhid.png.
 */
public class SanthidModel extends HierarchicalModel<Santhid> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("santhid"), "main");
    private static final int TENDRILS = 6, SEGMENTS = 3;
    private final ModelPart root, body, head, finL, finR;
    private final ModelPart[][] tendrils = new ModelPart[TENDRILS][SEGMENTS];

    public SanthidModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = body.getChild("head");
        this.finL = body.getChild("fin_l");
        this.finR = body.getChild("fin_r");
        for (int t = 0; t < TENDRILS; t++) {
            ModelPart part = body;
            for (int s = 0; s < SEGMENTS; s++) {
                part = part.getChild("tendril" + t + "_" + s);
                tendrils[t][s] = part;
            }
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-10, -6, -12, 20, 6, 24)                 // the knotted body under the shell
                .texOffs(0, 30).addBox(-11, -12, -11, 22, 6, 24)               // the shell
                .texOffs(0, 60).addBox(-8, -15, -8, 16, 3, 18)                 // its gnarled crown
                .texOffs(70, 60).addBox(-3, -17, -2, 2, 2, 2).addBox(4, -16, 3, 2, 1, 2).addBox(-6, -16, 6, 2, 1, 2),  // crystals
                PartPose.offset(0, 24, 0));
        body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 82).addBox(-6, -4, -6, 12, 6, 6)
                .texOffs(40, 82).addBox(-7, -4, -5, 2, 3, 3).addBox(5, -4, -5, 2, 3, 3),   // the two great eyes
                PartPose.offset(0, -2, -12));
        body.addOrReplaceChild("fin_l", CubeListBuilder.create().texOffs(52, 82).addBox(0, 0, -4, 10, 1, 8),
                PartPose.offset(10, -3, -4));
        body.addOrReplaceChild("fin_r", CubeListBuilder.create().texOffs(52, 82).mirror().addBox(-10, 0, -4, 10, 1, 8),
                PartPose.offset(-10, -3, -4));
        for (int t = 0; t < TENDRILS; t++) {
            float x = -7.5f + t * 3, z = 4 + (t % 2) * 4;
            PartDefinition parent = body;
            for (int s = 0; s < SEGMENTS; s++) {
                parent = parent.addOrReplaceChild("tendril" + t + "_" + s, CubeListBuilder.create()
                        .texOffs(0, 96 + s * 10).addBox(-1, 0, -1, 2, 8, 2),
                        s == 0 ? PartPose.offset(x, 0, z) : PartPose.offset(0, 8, 0));
            }
        }
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Santhid santhid, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        float slow = age * 0.05f;
        finL.zRot = Mth.sin(slow * 2) * 0.35f;
        finR.zRot = -Mth.sin(slow * 2) * 0.35f;
        head.yRot = yaw * Mth.DEG_TO_RAD * 0.5f;
        body.zRot = Mth.sin(slow) * 0.03f;
        for (int t = 0; t < TENDRILS; t++) {
            for (int s = 0; s < SEGMENTS; s++) {
                // trailing behind and swaying (they trail deep, out of sight)
                tendrils[t][s].xRot = (s == 0 ? 0.5f : 0.2f) + Mth.sin(slow * 3 + t - s * 0.9f) * 0.15f;
                tendrils[t][s].zRot = Mth.cos(slow * 2 + t * 1.3f - s) * 0.12f;
            }
        }
    }
}
