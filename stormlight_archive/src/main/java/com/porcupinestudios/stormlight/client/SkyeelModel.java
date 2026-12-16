package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Skyeel;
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
 * A skyeel: a head and four body segments chained nose to tail (about 22 px, some four and a half feet), a pair of
 * broad wing fins behind the head over the gas pouches, a dorsal fin and a tail fin (canon: a fin pattern on its sides
 * and top). The body swims through the air in a wave; the wings beat while it is inflated and fold flat when it crawls.
 */
public class SkyeelModel extends HierarchicalModel<Skyeel> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(StormlightArchive.id("skyeel"), "main");
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart[] segments = new ModelPart[4];
    private final ModelPart leftWing;
    private final ModelPart rightWing;

    public SkyeelModel(ModelPart root) {
        this.root = root;
        head = root.getChild("head");
        ModelPart p = head;
        for (int i = 0; i < 4; i++) {
            p = p.getChild("seg" + i);
            segments[i] = p;
        }
        leftWing = segments[0].getChild("left_wing");
        rightWing = segments[0].getChild("right_wing");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition head = mesh.getRoot().addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -1.5f, -4.0f, 3, 3, 4), PartPose.offset(0, 20.0f, -9.0f));
        int[][] uv = {{16, 0}, {32, 0}, {48, 0}, {0, 8}};
        PartDefinition parent = head;
        for (int i = 0; i < 4; i++) {
            float w = 3.0f - i * 0.4f;
            PartDefinition seg = parent.addOrReplaceChild("seg" + i, CubeListBuilder.create().texOffs(uv[i][0], uv[i][1])
                    .addBox(-w / 2, -w / 2, 0, w, w, 5), PartPose.offset(0, 0, i == 0 ? 0 : 5.0f));
            if (i == 0) {
                seg.addOrReplaceChild("left_wing", CubeListBuilder.create().texOffs(24, 8).addBox(0, 0, 0, 6, 0, 4),
                        PartPose.offset(1.5f, 0, 0.5f));
                seg.addOrReplaceChild("right_wing", CubeListBuilder.create().texOffs(24, 8).mirror().addBox(-6, 0, 0, 6, 0, 4),
                        PartPose.offset(-1.5f, 0, 0.5f));
            }
            if (i == 1) {
                seg.addOrReplaceChild("dorsal", CubeListBuilder.create().texOffs(44, 8).addBox(0, -2, 0, 0, 2, 4),
                        PartPose.offset(0, -w / 2, 0.5f));
            }
            if (i == 3) {
                seg.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(16, 8).addBox(0, -2, 0, 0, 4, 4),
                        PartPose.offset(0, 0, 5.0f));
            }
            parent = seg;
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Skyeel eel, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch) {
        boolean up = eel.inflated();
        float speed = up ? 0.25f : 0.5f, amp = up ? 0.22f : 0.35f;
        head.yRot = yaw * Mth.DEG_TO_RAD * 0.5f;
        head.xRot = pitch * Mth.DEG_TO_RAD * 0.5f;
        for (int i = 0; i < 4; i++) {
            segments[i].yRot = Mth.sin(age * speed - i * 0.9f) * amp;
            segments[i].xRot = up ? Mth.sin(age * speed * 0.5f - i * 0.6f) * 0.06f : 0;
        }
        float beat = up ? 0.15f + Mth.sin(age * 0.35f) * 0.4f : 0.05f;
        leftWing.zRot = beat;
        rightWing.zRot = -beat;
        leftWing.yRot = up ? 0 : -0.5f;
        rightWing.yRot = up ? 0 : 0.5f;
        head.y = up ? 20.0f : 22.5f;
    }
}
