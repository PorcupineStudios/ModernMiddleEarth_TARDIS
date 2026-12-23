package com.porcupinestudios.tardisrb.creature.kantrofarri.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.kantrofarri.dream.FatherChristmas;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class FatherChristmasRenderer extends MobRenderer<FatherChristmas, FatherChristmasRenderer.Model> {
    private static final ResourceLocation TEXTURE = TardisRB.id("textures/entity/kantrofarri/father_christmas.png");

    FatherChristmasRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(DreamClient.FATHER_CHRISTMAS)), 0.5F);
    }

    @Override
    protected void scale(FatherChristmas f, PoseStack stack, float partial) {
        stack.scale(0.5F, 0.5F, 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(FatherChristmas f) {
        return TEXTURE;
    }

    static final class Model extends HierarchicalModel<FatherChristmas> {
        private final ModelPart root;

        Model(ModelPart root) {
            this.root = root;
        }

        @Override
        public ModelPart root() {
            return root;
        }

        @Override
        public void setupAnim(FatherChristmas f, float swing, float amount, float age, float yaw, float pitch) {
            root.getAllParts().forEach(ModelPart::resetPose);
            ModelPart all = root.getChild("all");
            all.y = -24; // his feet are 48 model pixels under his neck, the ground is at 24
            ModelPart head = all.getChild("head");
            head.yRot = yaw * Mth.DEG_TO_RAD;
            head.xRot = pitch * Mth.DEG_TO_RAD;
            head.getChild("hat1").getChild("hat2").getChild("hat3").zRot += Mth.sin(age * 0.08F) * 0.08F
                    + Mth.sin(swing * 0.67F) * 0.2F * amount;
            all.getChild("right_arm").xRot = Mth.cos(swing * 0.67F + Mth.PI) * amount * 0.8F;
            all.getChild("left_arm").xRot = Mth.cos(swing * 0.67F) * amount * 0.8F;
            all.getChild("right_arm").zRot = 0.16F + Mth.sin(age * 0.06F) * 0.03F;
            all.getChild("left_arm").zRot = -0.16F - Mth.sin(age * 0.06F) * 0.03F;
            all.getChild("right_leg").xRot = Mth.cos(swing * 0.67F) * amount;
            all.getChild("left_leg").xRot = Mth.cos(swing * 0.67F + Mth.PI) * amount;
        }
    }
}
