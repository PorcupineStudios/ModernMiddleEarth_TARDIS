package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Sarpenthyn;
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
 * A small sarpenthyn (canon: a lump of flesh, two bulging eyes, four long tentacles): a round body, two eye domes on
 * top, and four tentacles of three segments each trailing behind as it swims; anchored, they splay out and grip the
 * bed. Texture 64x32: sarpenthyn.png.
 */
public class SarpenthynModel extends HierarchicalModel<Sarpenthyn> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("sarpenthyn"), "main");
    private static final int SEGMENTS = 3;
    private final ModelPart root, body;
    private final ModelPart[][] arms = new ModelPart[4][SEGMENTS];

    public SarpenthynModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        for (int a = 0; a < 4; a++) {
            ModelPart part = body;
            for (int s = 0; s < SEGMENTS; s++) {
                part = part.getChild("arm" + a + "_" + s);
                arms[a][s] = part;
            }
        }
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition body = mesh.getRoot().addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.5f, -3, -3.5f, 7, 6, 7)
                .texOffs(28, 0).addBox(-3, -5, -3, 2, 2, 2).addBox(1, -5, -3, 2, 2, 2),
                PartPose.offset(0, 20, 0));
        for (int a = 0; a < 4; a++) {
            float x = a % 2 == 0 ? -2 : 2, y = a < 2 ? 2 : 0.5f;
            PartDefinition parent = body;
            for (int s = 0; s < SEGMENTS; s++) {
                float len = 4 - s;
                parent = parent.addOrReplaceChild("arm" + a + "_" + s, CubeListBuilder.create()
                        .texOffs(0, 14 + s * 5).addBox(-0.75f, -0.75f, 0, 1.5f, 1.5f, len),
                        s == 0 ? PartPose.offset(x, y, 3) : PartPose.offset(0, 0, 5 - s));
            }
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Sarpenthyn s, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        if (s.anchored()) {
            // splayed out and down onto the bed, the tips curled under to grip
            for (int a = 0; a < 4; a++) {
                arms[a][0].yRot = (a % 2 == 0 ? 1 : -1) * (a < 2 ? 0.5f : 2.4f);
                arms[a][0].xRot = 0.5f;
                arms[a][1].xRot = 0.3f;
                arms[a][2].xRot = 0.6f;
            }
            body.y += 1.5f;
            return;
        }
        float pulse = age * 0.25f;
        for (int a = 0; a < 4; a++) {
            float phase = pulse + a * 0.9f;
            for (int seg = 0; seg < SEGMENTS; seg++) {
                arms[a][seg].yRot = Mth.sin(phase - seg * 0.8f) * 0.35f;
                arms[a][seg].xRot = Mth.cos(phase - seg * 0.8f) * 0.25f;
            }
        }
        body.xRot = Mth.sin(pulse) * 0.06f;
    }
}
