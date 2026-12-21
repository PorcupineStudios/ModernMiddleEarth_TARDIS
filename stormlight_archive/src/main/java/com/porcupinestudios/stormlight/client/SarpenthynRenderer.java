package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Sarpenthyn;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class SarpenthynRenderer extends MobRenderer<Sarpenthyn, SarpenthynModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/sarpenthyn.png");

    public SarpenthynRenderer(EntityRendererProvider.Context context) {
        super(context, new SarpenthynModel(context.bakeLayer(SarpenthynModel.LAYER)), 0.3f);
    }

    @Override
    public ResourceLocation getTextureLocation(Sarpenthyn s) {
        return TEXTURE;
    }
}
