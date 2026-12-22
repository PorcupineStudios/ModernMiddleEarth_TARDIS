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
    private final RaceHeadLayer heads;

    public ColonistRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ColonistModel(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        this.wide = this.model;
        this.slim = new ColonistModel(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        // the armour a colonist is given in their inventory is worn
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
                new net.minecraft.client.model.HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new net.minecraft.client.model.HumanoidArmorModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()));
        this.heads = new RaceHeadLayer(this, ctx);
        addLayer(heads);
    }

    @Override
    public void render(ColonistEntity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffers,
            int light) {
        this.model = entity.slim() ? slim : wide;
        boolean ownHead = heads.replaces(entity.race());
        model.head.skipDraw = ownHead;
        model.hat.skipDraw = ownHead;
        super.render(entity, yaw, partialTicks, pose, buffers, light);
        // what the colonist is saying (sim/Barks), above the name
        net.minecraft.network.chat.Component said = portrait ? null : BarkBubbles.of(entity.getId());
        if (said != null) {
            pose.pushPose();
            pose.translate(0, shouldShowName(entity) ? 0.3 : 0, 0);
            super.renderNameTag(entity, said, pose, buffers, light, partialTicks);
            pose.popPose();
        }
    }

    /** A sitting colonist (off work at a seat, {@code body/OffWork}) is drawn lower, on the seat. */
    @Override
    public net.minecraft.world.phys.Vec3 getRenderOffset(ColonistEntity entity, float partialTicks) {
        return entity.sitting() ? new net.minecraft.world.phys.Vec3(0, -0.6 * entity.getScale(), 0)
                : super.getRenderOffset(entity, partialTicks);
    }

    @Override
    public ResourceLocation getTextureLocation(ColonistEntity entity) {
        ResourceLocation id = ResourceLocation.tryParse(entity.skin());
        return id == null || entity.skin().isEmpty() ? FALLBACK : id;
    }

    /** Set while a screen draws a colonist's portrait: no name over their head there. */
    public static boolean portrait;

    @Override
    protected boolean shouldShowName(ColonistEntity entity) {
        return !portrait && RRClientConfig.NAMES.get() && entity.hasCustomName() && super.shouldShowName(entity);
    }
}
