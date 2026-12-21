package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Kurl;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class KurlRenderer extends MobRenderer<Kurl, KurlModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/kurl.png");

    public KurlRenderer(EntityRendererProvider.Context context) {
        super(context, new KurlModel(context.bakeLayer(KurlModel.LAYER)), 0.45f);
    }

    @Override
    protected void scale(Kurl kurl, PoseStack pose, float partialTick) {
        if (kurl.isBaby()) {
            pose.scale(0.4f, 0.4f, 0.4f);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(Kurl kurl) {
        return TEXTURE;
    }
}
