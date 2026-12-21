package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Mink;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class MinkRenderer extends MobRenderer<Mink, MinkModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/mink.png");

    public MinkRenderer(EntityRendererProvider.Context context) {
        super(context, new MinkModel(context.bakeLayer(MinkModel.LAYER)), 0.2f);
    }

    @Override
    public ResourceLocation getTextureLocation(Mink mink) {
        return TEXTURE;
    }
}
