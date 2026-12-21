package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Whitespine;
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
 * A whitespine (canon: horse-sized, low and shark-like, carapace across the back with stark white spines along it, a
 * square face with sharpened mandibles and two pairs of tusks pointing down from the upper jaw, two powerful hind legs
 * and four smaller forelimbs). Texture 128x64 from the export: whitespine.png.
 */
public class WhitespineModel extends HierarchicalModel<Whitespine> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("whitespine"), "main");
    private final ModelPart root, body, head, jaw, tail, tailTip;
    private final ModelPart[] hind = new ModelPart[2];
    private final ModelPart[] fore = new ModelPart[4];

    public WhitespineModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = root.getChild("head");
        this.jaw = head.getChild("jaw");
        this.tail = root.getChild("tail");
        this.tailTip = tail.getChild("tip");
        for (int i = 0; i < 2; i++) {
            hind[i] = root.getChild("hind" + i);
        }
        for (int i = 0; i < 4; i++) {
            fore[i] = root.getChild("fore" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition p = mesh.getRoot();
        CubeListBuilder b = CubeListBuilder.create().texOffs(0, 0).addBox(-5, -3.5f, -9, 10, 7, 18)
                .texOffs(0, 25).addBox(-6, -5, -8, 12, 2, 16);
        for (int i = 0; i < 6; i++) {
            float z = -6.5f + i * 2.5f;
            float h = i == 1 || i == 2 ? 4 : 3;
            b.texOffs(90, 0).addBox(-0.5f, -5 - h, z, 1, h, 2);
            if (i % 2 == 0) {
                b.texOffs(90, 0).addBox(-4.5f, -4.5f - h + 1, z + 0.5f, 1, h - 1, 1).addBox(3.5f, -4.5f - h + 1, z + 0.5f, 1, h - 1, 1);
            }
        }
        p.addOrReplaceChild("body", b, PartPose.offset(0, 17, 0));
        PartDefinition head = p.addOrReplaceChild("head", CubeListBuilder.create().texOffs(56, 0).addBox(-4, -3, -7, 8, 6, 7)
                .texOffs(86, 0).addBox(-3.5f, 2, -6.5f, 1, 3, 1).addBox(2.5f, 2, -6.5f, 1, 3, 1)
                .addBox(-2, 2, -6.8f, 1, 2, 1).addBox(1, 2, -6.8f, 1, 2, 1),
                PartPose.offset(0, 17, -9));
        head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(56, 13).addBox(-3, 0, -5, 6, 2, 5),
                PartPose.offset(0, 2, -1.5f));
        PartDefinition tail = p.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 43).addBox(-2, -2, 0, 4, 4, 12),
                PartPose.offsetAndRotation(0, 16.5f, 8.5f, -0.1f, 0, 0));
        tail.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(32, 43).addBox(-1, -1, 0, 2, 2, 8),
                PartPose.offset(0, 0.5f, 11.5f));
        for (int i = 0; i < 2; i++) {
            p.addOrReplaceChild("hind" + i, CubeListBuilder.create().texOffs(56, 20).mirror(i == 1).addBox(-1.5f, 0, -2, 3, 7, 4),
                    PartPose.offset(i == 0 ? 5.5f : -5.5f, 17, 5));
        }
        for (int i = 0; i < 4; i++) {
            float z = i < 2 ? -6.5f : -2.5f;
            p.addOrReplaceChild("fore" + i, CubeListBuilder.create().texOffs(70, 20).mirror(i % 2 == 1).addBox(-1, 0, -1, 2, 5, 2),
                    PartPose.offsetAndRotation(i % 2 == 0 ? 5.2f : -5.2f, 19, z, 0, 0, i % 2 == 0 ? -0.25f : 0.25f));
        }
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Whitespine w, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = yaw * Mth.DEG_TO_RAD * 0.6f;
        head.xRot = pitch * Mth.DEG_TO_RAD * 0.5f;
        float walk = limbSwing * 0.7f;
        hind[0].xRot = Mth.cos(walk) * 1.0f * limbSwingAmount;
        hind[1].xRot = Mth.cos(walk + Mth.PI) * 1.0f * limbSwingAmount;
        for (int i = 0; i < 4; i++) {
            float phase = (i == 0 || i == 3) ? 0 : Mth.PI;
            fore[i].xRot = Mth.cos(walk * 1.4f + phase) * 0.8f * limbSwingAmount;
        }
        // the body swims side to side like a shark's as it goes, the tail answering
        body.yRot = Mth.sin(walk) * 0.08f * limbSwingAmount;
        tail.yRot = Mth.sin(walk + 1.2f) * 0.35f * limbSwingAmount + Mth.sin(age * 0.05f) * 0.08f;
        tailTip.yRot = Mth.sin(walk + 2.2f) * 0.4f * limbSwingAmount;
        jaw.xRot = w.isAggressive() ? 0.5f + Mth.sin(age * 0.6f) * 0.25f : Mth.sin(age * 0.04f) * 0.04f;
        if (w.hunkered()) {
            body.y += 2;
            head.y += 3;
            tail.y += 3;
        }
    }
}
