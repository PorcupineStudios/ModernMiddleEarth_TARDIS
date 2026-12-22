package com.porcupinestudios.tardisrb.creature.vashta.client;

import com.porcupinestudios.tardisrb.creature.vashta.SwarmSuit;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The bones in the suit: vanilla's skeleton under whatever armour it died in, walking like something is working it. */
final class SuitRenderer extends HumanoidMobRenderer<SwarmSuit, SuitRenderer.Bones> {
    private static final ResourceLocation SKELETON =
            ResourceLocation.withDefaultNamespace("textures/entity/skeleton/skeleton.png");

    SuitRenderer(EntityRendererProvider.Context context) {
        super(context, new Bones(context.bakeLayer(ModelLayers.SKELETON)), 0.5F);
        addLayer(new HumanoidArmorLayer<>(this, new Bones(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new Bones(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(SwarmSuit suit) {
        return SKELETON;
    }

    static final class Bones extends HumanoidModel<SwarmSuit> {
        Bones(ModelPart root) {
            super(root);
        }

        @Override
        public void setupAnim(SwarmSuit suit, float walk, float speed, float age, float yaw, float pitch) {
            super.setupAnim(suit, walk, speed, age, yaw, pitch);
            // the head hangs and jerks up now and then; one arm reaches, one is dragged along
            float jerk = Mth.sin(age * 0.9F) * Math.max(0, Mth.sin(age * 0.07F) - 0.8F) * 2.5F;
            head.zRot = 0.18F + jerk * 0.3F;
            head.xRot += 0.15F - Math.abs(jerk) * 0.2F;
            hat.copyFrom(head);
            boolean hunting = suit.isAggressive();
            rightArm.xRot = hunting ? -1.35F + 0.08F * Mth.sin(age * 0.1F) : rightArm.xRot * 0.4F - 0.1F;
            rightArm.yRot = hunting ? -0.1F : 0;
            leftArm.xRot = leftArm.xRot * 0.3F + 0.05F * Mth.sin(age * 0.07F);
            leftArm.zRot = -0.12F;
            rightLeg.zRot = 0.03F;
        }
    }
}
