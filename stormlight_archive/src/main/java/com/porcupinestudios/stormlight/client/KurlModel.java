package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Kurl;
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
 * A kurl (canon: a cross between a crab and a tortoise): a domed, plated shell on a wider rim, a blunt head, two
 * pincers in front and three legs a side. Tucked, the head, pincers and legs go in and the shell sits on the ground.
 * Texture (64x64) from the export: kurl.png.
 */
public class KurlModel extends HierarchicalModel<Kurl> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("kurl"), "main");
    private final ModelPart root;
    private final ModelPart shell;
    private final ModelPart head;
    private final ModelPart[] claws = new ModelPart[2];
    private final ModelPart[] legs = new ModelPart[6];

    public KurlModel(ModelPart root) {
        this.root = root;
        this.shell = root.getChild("shell");
        this.head = root.getChild("head");
        claws[0] = root.getChild("claw0");
        claws[1] = root.getChild("claw1");
        for (int i = 0; i < 6; i++) {
            legs[i] = root.getChild("leg" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        parts.addOrReplaceChild("shell", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6, -6, -7, 12, 5, 14)            // the dome
                .texOffs(0, 20).addBox(-7, -2, -8, 14, 1, 16)           // the rim
                .texOffs(0, 38).addBox(-4, -7, -5, 8, 1, 10),           // the crown plates
                PartPose.offset(0, 20, 0));
        parts.addOrReplaceChild("head", CubeListBuilder.create().texOffs(36, 38).addBox(-2, -2, -4, 4, 3, 4),
                PartPose.offset(0, 19.5f, -7));
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? 3.5f : -3.5f;
            parts.addOrReplaceChild("claw" + i, CubeListBuilder.create().texOffs(36, 46).mirror(i == 1)
                    .addBox(-1, -1, -5, 2, 2, 5).texOffs(50, 46).addBox(-1.5f, -1.5f, -7, 3, 3, 2),
                    PartPose.offsetAndRotation(x, 20.5f, -6, 0, i == 0 ? -0.3f : 0.3f, 0));
        }
        for (int i = 0; i < 6; i++) {
            boolean left = i % 2 == 0;
            float z = -4 + (i / 2) * 4;
            parts.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(0, 50).mirror(!left)
                    .addBox(left ? 0 : -5, -0.5f, -0.5f, 5, 1, 1),
                    PartPose.offsetAndRotation(left ? 6 : -6, 19.5f, z, 0, 0, left ? 0.7f : -0.7f));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Kurl kurl, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        boolean tucked = kurl.tucked();
        head.visible = !tucked;
        for (ModelPart c : claws) {
            c.visible = !tucked;
        }
        for (ModelPart l : legs) {
            l.visible = !tucked;
        }
        if (tucked) {
            shell.y += 3;           // down on the ground, all in
            return;
        }
        head.yRot = yaw * Mth.DEG_TO_RAD * 0.5f;
        head.xRot = pitch * Mth.DEG_TO_RAD * 0.5f;
        // pincers open and close a little as it goes, and raise when it charges
        float snap = Mth.sin(age * 0.25f) * 0.15f;
        claws[0].yRot += snap;
        claws[1].yRot -= snap;
        if (kurl.isAggressive()) {
            claws[0].xRot = claws[1].xRot = -0.6f;
        }
        for (int i = 0; i < 6; i++) {
            boolean left = i % 2 == 0;
            float phase = (i == 0 || i == 3 || i == 4) ? 0 : Mth.PI;
            legs[i].yRot = Mth.cos(limbSwing * 1.4f + phase) * 0.5f * limbSwingAmount * (left ? 1 : -1);
            legs[i].zRot += Mth.sin(limbSwing * 1.4f + phase) * 0.25f * limbSwingAmount;
        }
        shell.y += Mth.abs(Mth.sin(limbSwing * 1.4f)) * 0.4f * limbSwingAmount;
    }
}
