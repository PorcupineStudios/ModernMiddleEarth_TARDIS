package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Larkin;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class LarkinRenderer extends MobRenderer<Larkin, LarkinModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/larkin.png");

    public LarkinRenderer(EntityRendererProvider.Context context) {
        super(context, new LarkinModel(context.bakeLayer(LarkinModel.LAYER)), 0.15f);
    }

    @Override
    public ResourceLocation getTextureLocation(Larkin larkin) {
        return TEXTURE;
    }
}
