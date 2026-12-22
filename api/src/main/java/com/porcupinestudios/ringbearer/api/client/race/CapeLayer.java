package com.porcupinestudios.ringbearer.api.client.race;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.Items;

/**
 * A cape for race players (RaceRenderer draws them with a humanoid model, which has no cloak): the player's
 * cape texture (their own, or a cape a mod gives them) on a 10 x 16 x 1 cloak that swings as vanilla's does. Players
 * drawn by vanilla's renderer keep vanilla's cape layer.
 */
public class CapeLayer<M extends HumanoidModel<AbstractClientPlayer>> extends RenderLayer<AbstractClientPlayer, M> {
    private final ModelPart cloak;

    public CapeLayer(RenderLayerParent<AbstractClientPlayer, M> parent) {
        super(parent);
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("cloak", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-5.0f, 0.0f, -1.0f, 10.0f, 16.0f, 1.0f), PartPose.ZERO);
        cloak = LayerDefinition.create(mesh, 64, 32).bakeRoot().getChild("cloak");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw,
            float headPitch) {
        ResourceLocation texture = player.getSkin().capeTexture();
        if (texture == null || player.isInvisible() || !player.isModelPartShown(PlayerModelPart.CAPE)
                || player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            return;
        }
        pose.pushPose();
        pose.translate(0.0f, 0.0f, 0.125f);
        double dx = Mth.lerp(partialTick, player.xCloakO, player.xCloak) - Mth.lerp(partialTick, player.xo,
                player.getX());
        double dy = Mth.lerp(partialTick, player.yCloakO, player.yCloak) - Mth.lerp(partialTick, player.yo,
                player.getY());
        double dz = Mth.lerp(partialTick, player.zCloakO, player.zCloak) - Mth.lerp(partialTick, player.zo,
                player.getZ());
        float yaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yaw);
        double cos = -Mth.cos(yaw);
        float lift = Mth.clamp((float) dy * 10.0f, -6.0f, 32.0f);
        float back = Mth.clamp((float) (dx * sin + dz * cos) * 100.0f, 0.0f, 150.0f);
        float side = Mth.clamp((float) (dx * cos - dz * sin) * 100.0f, -20.0f, 20.0f);
        float bob = Mth.lerp(partialTick, player.oBob, player.bob);
        lift += Mth.sin(Mth.lerp(partialTick, player.walkDistO, player.walkDist) * 6.0f) * 32.0f * bob;
        if (player.isCrouching()) {
            lift += 25.0f;
        }
        pose.mulPose(Axis.XP.rotationDegrees(6.0f + back / 2.0f + lift));
        pose.mulPose(Axis.ZP.rotationDegrees(side / 2.0f));
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - side / 2.0f));
        cloak.render(pose, buffers.getBuffer(RenderType.entitySolid(texture)), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
