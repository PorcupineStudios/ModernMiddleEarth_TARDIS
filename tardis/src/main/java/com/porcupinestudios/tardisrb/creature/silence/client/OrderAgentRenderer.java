package com.porcupinestudios.tardisrb.creature.silence.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.OrderAgent;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws an agent of the Order: a person like any player, one of several faces, sidearm up when it takes aim. */
final class OrderAgentRenderer extends HumanoidMobRenderer<OrderAgent, OrderAgentRenderer.Model> {
    /** How many skins {@code tools/silence_art.py} paints (its AGENTS table). */
    private static final int FACES = 4;
    private static final ResourceLocation[] SKINS = new ResourceLocation[FACES];

    static {
        for (int i = 0; i < FACES; i++) {
            SKINS[i] = TardisRB.id("textures/entity/silent/agent_" + i + ".png");
        }
    }

    OrderAgentRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(OrderAgent e) {
        return SKINS[(int) Math.floorMod(e.getUUID().getLeastSignificantBits(), (long) FACES)];
    }

    static final class Model extends PlayerModel<OrderAgent> {
        Model(ModelPart root) {
            super(root, false);
        }

        @Override
        public void setupAnim(OrderAgent e, float swing, float amount, float age, float yaw, float pitch) {
            super.setupAnim(e, swing, amount, age, yaw, pitch);
            if (e.aiming()) {
                rightArm.xRot = -Mth.HALF_PI + head.xRot;
                rightArm.yRot = head.yRot - 0.06F;
                rightArm.zRot = 0;
                leftArm.xRot = -1.35F + head.xRot;
                leftArm.yRot = head.yRot + 0.72F;
                leftArm.zRot = 0;
            } else {
                // hands low and still: people drilled to stand and wait
                rightArm.zRot += 0.05F;
                leftArm.zRot -= 0.05F;
            }
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
        }
    }
}
