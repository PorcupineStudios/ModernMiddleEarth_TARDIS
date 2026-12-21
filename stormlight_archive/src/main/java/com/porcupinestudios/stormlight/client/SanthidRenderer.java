package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Santhid;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class SanthidRenderer extends MobRenderer<Santhid, SanthidModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/santhid.png");

    public SanthidRenderer(EntityRendererProvider.Context context) {
        super(context, new SanthidModel(context.bakeLayer(SanthidModel.LAYER)), 2.0f);
    }

    @Override
    protected void scale(Santhid santhid, PoseStack pose, float partialTick) {
        pose.scale(3, 3, 3);
    }

    @Override
    public ResourceLocation getTextureLocation(Santhid santhid) {
        return TEXTURE;
    }
}
