package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Whitespine;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class WhitespineRenderer extends MobRenderer<Whitespine, WhitespineModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/whitespine.png");

    public WhitespineRenderer(EntityRendererProvider.Context context) {
        super(context, new WhitespineModel(context.bakeLayer(WhitespineModel.LAYER)), 0.8f);
    }

    @Override
    public ResourceLocation getTextureLocation(Whitespine w) {
        return TEXTURE;
    }
}
