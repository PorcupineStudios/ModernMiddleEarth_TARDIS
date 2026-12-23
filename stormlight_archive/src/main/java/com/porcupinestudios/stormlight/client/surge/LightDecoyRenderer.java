package com.porcupinestudios.stormlight.client.surge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.stormlight.surge.LightDecoy;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

/** A Lightweaver's double: drawn exactly as the player it copies. */
final class LightDecoyRenderer extends HumanoidMobRenderer<LightDecoy, PlayerModel<LightDecoy>> {
    private final PlayerModel<LightDecoy> wide;
    private final PlayerModel<LightDecoy> slim;

    LightDecoyRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        wide = model;
        slim = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), ctx.getModelManager()));
    }

    private static PlayerSkin skin(LightDecoy decoy) {
        UUID of = decoy.likeness() == null ? decoy.getUUID() : decoy.likeness();
        var connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(of);
        return info == null ? DefaultPlayerSkin.get(of) : info.getSkin();
    }

    @Override
    public void render(LightDecoy decoy, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        model = skin(decoy).model() == PlayerSkin.Model.SLIM ? slim : wide;
        super.render(decoy, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(LightDecoy decoy) {
        return skin(decoy).texture();
    }
}
