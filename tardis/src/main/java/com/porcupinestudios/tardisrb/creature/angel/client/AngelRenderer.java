package com.porcupinestudios.tardisrb.creature.angel.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.angel.WeepingAngel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Draws an angel, or a statue of one, in the stone its hunger and its wounds have left it. */
final class AngelRenderer extends MobRenderer<WeepingAngel, AngelModel> {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(TardisRB.id("weeping_angel"), "main");
    private static final ResourceLocation WHOLE = TardisRB.id("textures/entity/weeping_angel/whole.png");
    private static final ResourceLocation WEATHERED = TardisRB.id("textures/entity/weeping_angel/weathered.png");
    private static final ResourceLocation ERODED = TardisRB.id("textures/entity/weeping_angel/eroded.png");

    AngelRenderer(EntityRendererProvider.Context context) {
        super(context, new AngelModel(context.bakeLayer(LAYER)), 0.55F);
    }

    @Override
    public ResourceLocation getTextureLocation(WeepingAngel a) {
        float whole = a.fed() * (0.4F + 0.6F * a.getHealth() / a.getMaxHealth());
        return whole < 0.2F ? ERODED : whole < 0.55F ? WEATHERED : WHOLE;
    }

    /** The model is sculpted at twice a mob's size, for twice the detail. */
    @Override
    protected void scale(WeepingAngel a, PoseStack pose, float partialTick) {
        pose.scale(0.5F, 0.5F, 0.5F);
    }

    @Override
    protected float getFlipDegrees(WeepingAngel a) {
        return 0;
    }
}
