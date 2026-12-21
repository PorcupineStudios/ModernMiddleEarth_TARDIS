package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Prickleshell;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class PrickleshellRenderer extends MobRenderer<Prickleshell, PrickleshellModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/prickleshell.png");

    public PrickleshellRenderer(EntityRendererProvider.Context context) {
        super(context, new PrickleshellModel(context.bakeLayer(PrickleshellModel.LAYER)), 0.35f);
    }

    @Override
    protected void scale(Prickleshell p, PoseStack pose, float partialTick) {
        if (p.isBaby()) {
            pose.scale(0.5f, 0.5f, 0.5f);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(Prickleshell p) {
        return TEXTURE;
    }
}
