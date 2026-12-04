package com.porcupinestudios.ringrealms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringrealms.RRClientConfig;
import com.porcupinestudios.ringrealms.body.ColonistEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Colonists drawn with the player model (wide or slim arms), their race's skin and their work animation. */
public class ColonistRenderer extends HumanoidMobRenderer<ColonistEntity, PlayerModel<ColonistEntity>> {
    private static final ResourceLocation FALLBACK =
            ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private final PlayerModel<ColonistEntity> wide;
    private final PlayerModel<ColonistEntity> slim;

    public ColonistRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ColonistModel(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        this.wide = this.model;
        this.slim = new ColonistModel(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public void render(ColonistEntity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers,
            int light) {
        this.model = entity.slim() ? slim : wide;
        super.render(entity, yaw, partialTicks, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(ColonistEntity entity) {
        ResourceLocation id = ResourceLocation.tryParse(entity.skin());
        return id == null || entity.skin().isEmpty() ? FALLBACK : id;
    }

    @Override
    protected boolean shouldShowName(ColonistEntity entity) {
        return RRClientConfig.NAMES.get() && entity.hasCustomName() && super.shouldShowName(entity);
    }
}
