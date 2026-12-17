package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Lurg;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class LurgRenderer extends MobRenderer<Lurg, LurgModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/lurg.png");

    public LurgRenderer(EntityRendererProvider.Context context) {
        super(context, new LurgModel(context.bakeLayer(LurgModel.LAYER)), 0.2f);
    }

    @Override
    public ResourceLocation getTextureLocation(Lurg lurg) {
        return TEXTURE;
    }
}
