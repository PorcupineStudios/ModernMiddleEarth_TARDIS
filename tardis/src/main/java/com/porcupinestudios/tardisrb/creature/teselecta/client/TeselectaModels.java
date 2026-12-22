package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.teselecta.Antibody;
import com.porcupinestudios.tardisrb.creature.teselecta.Teselecta;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** The machine in its own form and its antibodies. The textures are drawn to these boxes by tools/teselecta.py. */
public final class TeselectaModels {
    public static final ModelLayerLocation MACHINE = new ModelLayerLocation(TardisRB.id("teselecta"), "main");
    public static final ModelLayerLocation ANTIBODY = new ModelLayerLocation(TardisRB.id("teselecta_antibody"),
            "main");

    private TeselectaModels() {}

    /** A person of plates: jointed limbs with collars, a seamed chest, a hatch at the back, a visor for eyes. */
    static LayerDefinition machine() {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0);
        PartDefinition root = mesh.getRoot();
        CubeDeformation in = new CubeDeformation(-0.25F);
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8, in)
                .texOffs(32, 0).addBox(-4.25F, -8.25F, -4.25F, 8.5F, 3, 8.5F) // brow plate
                .texOffs(68, 0).addBox(-3.5F, -2, -4.6F, 7, 2, 2) // jaw
                .texOffs(88, 0).addBox(-5, -5.5F, -1.5F, 1, 3, 3) // ears
                .texOffs(88, 0).mirror().addBox(4, -5.5F, -1.5F, 1, 3, 3).mirror(false), PartPose.ZERO);
        head.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(100, 0).addBox(-2, -0.5F, -2, 4, 2, 4),
                PartPose.ZERO);
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 18).addBox(-4, 0, -2, 8, 12, 4, in)
                .texOffs(26, 18).addBox(-4.4F, 0.4F, -2.7F, 4.2F, 5, 1.2F) // breast plates
                .texOffs(26, 18).mirror().addBox(0.2F, 0.4F, -2.7F, 4.2F, 5, 1.2F).mirror(false)
                .texOffs(40, 18).addBox(-2.5F, 6, -2.4F, 5, 4, 1) // belly
                .texOffs(54, 18).addBox(-3.5F, 1, 1.6F, 7, 8, 1.4F) // hatch
                .texOffs(74, 18).addBox(-4.2F, 10.4F, -2.3F, 8.4F, 1.8F, 4.6F), PartPose.ZERO); // belt
        for (boolean left : new boolean[] {false, true}) {
            CubeListBuilder arm = CubeListBuilder.create().mirror(left)
                    .texOffs(0, 36).addBox(left ? -1 : -3, -2, -2, 4, 12, 4, in)
                    .texOffs(18, 36).addBox(left ? -0.6F : -3.9F, -2.7F, -2.5F, 4.5F, 3.6F, 5) // shoulder
                    .texOffs(38, 36).addBox(left ? -1.3F : -3.3F, 5, -2.3F, 4.6F, 3.5F, 4.6F); // cuff
            root.addOrReplaceChild(left ? "left_arm" : "right_arm", arm, PartPose.offset(left ? 5 : -5, 2, 0));
            CubeListBuilder leg = CubeListBuilder.create().mirror(left)
                    .texOffs(58, 36).addBox(-2, 0, -2, 4, 12, 4, in)
                    .texOffs(76, 36).addBox(-2.2F, 4.4F, -2.7F, 4.4F, 2.6F, 1.6F) // knee
                    .texOffs(90, 36).addBox(-2.3F, 9, -3, 4.6F, 3, 5.4F); // boot
            root.addOrReplaceChild(left ? "left_leg" : "right_leg", leg,
                    PartPose.offset(left ? 1.9F : -1.9F, 12, 0));
        }
        return LayerDefinition.create(mesh, 128, 64);
    }

    /** Stiff: a machine walking as a person does. */
    static final class Machine extends HumanoidModel<Teselecta> {
        Machine(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(Teselecta m, float swing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(m, swing, amount * 0.75F, 0, yaw, pitch);
            if (m.offline()) {
                head.xRot = 0.55F;
                head.yRot = 0.15F;
                rightArm.xRot = -0.12F;
                leftArm.xRot = -0.05F;
                rightArm.zRot = 0.06F;
                leftArm.zRot = -0.06F;
            } else if (m.beamTarget() != null) {
                rightArm.zRot = 0.35F;
                leftArm.zRot = -0.35F;
            }
        }
    }

    static LayerDefinition antibody() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4, -4, -4, 8, 7, 8)
                .texOffs(32, 0).addBox(-3, -5.5F, -3, 6, 2, 6)
                .texOffs(0, 15).addBox(-5, -1.5F, -5, 10, 1.5F, 10) // the ring round it
                .texOffs(40, 15).addBox(-2, -2.6F, -4.8F, 4, 4, 1) // its eye
                .texOffs(50, 8).addBox(-2, 3, -2, 4, 1.5F, 4), PartPose.offset(0, 12, 0));
        for (int i = 0; i < 6; i++) {
            float a = i * Mth.TWO_PI / 6;
            PartDefinition upper = body.addOrReplaceChild("arm" + i, CubeListBuilder.create().texOffs(0, 27)
                            .addBox(-0.5F, 0, -0.5F, 1, 5, 1),
                    PartPose.offsetAndRotation(Mth.sin(a) * 2.6F, 3, Mth.cos(a) * 2.6F, 0, a, 0));
            upper.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(6, 27).addBox(-0.5F, 0, -0.5F, 1, 5, 1,
                    new CubeDeformation(-0.12F)), PartPose.offset(0, 5, 0));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    static final class AntibodyModel extends HierarchicalModel<Antibody> {
        private final ModelPart root;
        private final ModelPart body;
        private final ModelPart[] arms = new ModelPart[6];

        AntibodyModel(ModelPart root) {
            this.root = root;
            body = root.getChild("body");
            for (int i = 0; i < arms.length; i++) {
                arms[i] = body.getChild("arm" + i);
            }
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(Antibody a, float swing, float amount, float age, float yaw, float pitch) {
            body.yRot = yaw * Mth.DEG_TO_RAD;
            body.xRot = pitch * Mth.DEG_TO_RAD * 0.5F;
            body.y = 12 + Mth.sin(age * 0.09F) * 0.8F;
            float reach = a.killing() ? 0.9F : a.intruder() != null ? 0.55F : 0.2F;
            for (int i = 0; i < arms.length; i++) {
                float wave = Mth.sin(age * (a.killing() ? 0.5F : 0.12F) + i * 1.05F);
                arms[i].xRot = reach + wave * 0.12F;
                arms[i].getChild("tip").xRot = -reach * 0.8F + wave * 0.2F;
            }
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, int colour) {
            root.render(pose, out, light, overlay, colour);
        }
    }
}
