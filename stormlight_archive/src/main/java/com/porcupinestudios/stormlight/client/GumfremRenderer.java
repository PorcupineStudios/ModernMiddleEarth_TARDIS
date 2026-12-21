package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Gumfrem;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class GumfremRenderer extends MobRenderer<Gumfrem, GumfremModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/gumfrem.png");

    public GumfremRenderer(EntityRendererProvider.Context context) {
        super(context, new GumfremModel(context.bakeLayer(GumfremModel.LAYER)), 0.6f);
    }

    @Override
    public ResourceLocation getTextureLocation(Gumfrem g) {
        return TEXTURE;
    }
}
