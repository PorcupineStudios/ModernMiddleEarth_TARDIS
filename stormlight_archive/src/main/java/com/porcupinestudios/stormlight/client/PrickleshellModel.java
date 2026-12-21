package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Prickleshell;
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
 * A prickleshell (canon: turtle-shaped, six legs, a spiked shell): a low domed shell bristling with spines in rows,
 * a small head, three short legs a side. Tucked, head and legs go in and the shell drops to the ground.
 * Texture (64x64) from the export: prickleshell.png.
 */
public class PrickleshellModel extends HierarchicalModel<Prickleshell> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("prickleshell"), "main");
    private final ModelPart root;
    private final ModelPart shell;
    private final ModelPart head;
    private final ModelPart[] legs = new ModelPart[6];

    public PrickleshellModel(ModelPart root) {
        this.root = root;
        this.shell = root.getChild("shell");
        this.head = root.getChild("head");
        for (int i = 0; i < 6; i++) {
            legs[i] = root.getChild("leg" + i);
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition parts = mesh.getRoot();
        CubeListBuilder shell = CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -4, -5, 8, 3, 10)             // the dome
                .texOffs(0, 13).addBox(-5, -1.5f, -6, 10, 1, 12)        // the rim
                .texOffs(0, 32).addBox(-3, -5, -4, 6, 1, 8);           // the crown, so the dome rounds off
        // spines: three rows of thin spikes along the dome, the middle row tallest
        for (int row = -1; row <= 1; row++) {
            for (int k = 0; k < 4; k++) {
                int h = row == 0 ? 3 : 1 + (k % 2);
                float base = row == 0 ? -5 : -4;               // the middle row stands on the crown
                shell.texOffs(40, 0).addBox(row * 2.5f - 0.5f, base - h, -3.5f + k * 2.3f, 1, h, 1);
            }
        }
        parts.addOrReplaceChild("shell", shell, PartPose.offset(0, 22, 0));
        parts.addOrReplaceChild("head", CubeListBuilder.create().texOffs(44, 0).addBox(-1.5f, -1.5f, -3, 3, 2, 3),
                PartPose.offset(0, 21.5f, -5.5f));
        for (int i = 0; i < 6; i++) {
            boolean left = i % 2 == 0;
            float z = -3 + (i / 2) * 3;
            parts.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(0, 26).mirror(!left)
                    .addBox(left ? 0 : -3, -0.5f, -0.5f, 3, 1, 1),
                    PartPose.offsetAndRotation(left ? 4 : -4, 22.5f, z, 0, 0, left ? 0.5f : -0.5f));
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Prickleshell p, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        boolean tucked = p.tucked();
        head.visible = !tucked;
        for (ModelPart l : legs) {
            l.visible = !tucked;
        }
        if (tucked) {
            shell.y += 1.5f;
            return;
        }
        head.yRot = yaw * Mth.DEG_TO_RAD * 0.5f;
        for (int i = 0; i < 6; i++) {
            boolean left = i % 2 == 0;
            float phase = (i == 0 || i == 3 || i == 4) ? 0 : Mth.PI;
            legs[i].yRot = Mth.cos(limbSwing * 1.6f + phase) * 0.45f * limbSwingAmount * (left ? 1 : -1);
        }
    }
}
