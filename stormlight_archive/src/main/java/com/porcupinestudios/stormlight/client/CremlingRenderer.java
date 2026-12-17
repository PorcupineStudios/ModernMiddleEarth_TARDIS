package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Cremling;
import net.minecraft.client.model.EndermiteModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Cremlings on vanilla's segmented endermite body, smaller and flatter, in a reddish shell (export: cremling ramp). */
public class CremlingRenderer extends MobRenderer<Cremling, EndermiteModel<Cremling>> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/cremling.png");

    public CremlingRenderer(EntityRendererProvider.Context context) {
        super(context, new EndermiteModel<>(context.bakeLayer(ModelLayers.ENDERMITE)), 0.15f);
    }

    @Override
    protected float getFlipDegrees(Cremling cremling) {
        return 180.0f;
    }

    @Override
    protected void scale(Cremling cremling, PoseStack pose, float partialTick) {
        pose.scale(0.75f, 0.6f, 0.75f);
    }

    @Override
    public ResourceLocation getTextureLocation(Cremling cremling) {
        return TEXTURE;
    }
}
