package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.MaratDisc;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class MaratDiscRenderer extends MobRenderer<MaratDisc, MaratDiscModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/marat_disc.png");

    public MaratDiscRenderer(EntityRendererProvider.Context context) {
        super(context, new MaratDiscModel(context.bakeLayer(MaratDiscModel.LAYER)), 0.3f);
    }

    @Override
    public ResourceLocation getTextureLocation(MaratDisc disc) {
        return TEXTURE;
    }
}
