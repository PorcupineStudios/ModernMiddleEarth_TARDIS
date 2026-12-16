package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Skyeel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class SkyeelRenderer extends MobRenderer<Skyeel, SkyeelModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/skyeel.png");

    public SkyeelRenderer(EntityRendererProvider.Context context) {
        super(context, new SkyeelModel(context.bakeLayer(SkyeelModel.LAYER)), 0.3f);
    }

    @Override
    public ResourceLocation getTextureLocation(Skyeel skyeel) {
        return TEXTURE;
    }
}
