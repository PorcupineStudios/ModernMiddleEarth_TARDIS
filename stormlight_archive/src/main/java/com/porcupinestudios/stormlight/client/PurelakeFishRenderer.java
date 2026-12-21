package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.PurelakeFish;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class PurelakeFishRenderer extends MobRenderer<PurelakeFish, PurelakeFishModel> {
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[PurelakeFish.VARIANTS];

    static {
        for (int i = 0; i < TEXTURES.length; i++) {
            TEXTURES[i] = StormlightArchive.id("textures/entity/purelake_fish_" + i + ".png");
        }
    }

    public PurelakeFishRenderer(EntityRendererProvider.Context context) {
        super(context, new PurelakeFishModel(context.bakeLayer(PurelakeFishModel.LAYER)), 0.1f);
    }

    @Override
    public ResourceLocation getTextureLocation(PurelakeFish fish) {
        return TEXTURES[fish.variant()];
    }
}
