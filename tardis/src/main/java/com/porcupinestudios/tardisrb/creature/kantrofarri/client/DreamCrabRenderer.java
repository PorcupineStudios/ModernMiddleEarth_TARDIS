package com.porcupinestudios.tardisrb.creature.kantrofarri.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.kantrofarri.DreamCrab;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

final class DreamCrabRenderer extends MobRenderer<DreamCrab, CrabModel> {
    static final ResourceLocation TEXTURE = TardisRB.id("textures/entity/kantrofarri/kantrofarri.png");

    DreamCrabRenderer(EntityRendererProvider.Context context) {
        super(context, new CrabModel(context.bakeLayer(DreamClient.CRAB)), 0.3F);
    }

    @Override
    public void render(DreamCrab crab, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        // on your own face it is what the screen shows, not something in front of the camera
        Minecraft mc = Minecraft.getInstance();
        if (crab.getVehicle() == mc.player && mc.player != null && mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        super.render(crab, yaw, partial, stack, buffers, light);
    }

    @Override
    protected void scale(DreamCrab crab, PoseStack stack, float partial) {
        stack.scale(0.5F, 0.5F, 0.5F);
    }

    @Override
    protected float getFlipDegrees(DreamCrab crab) {
        return 180;
    }

    @Override
    public ResourceLocation getTextureLocation(DreamCrab crab) {
        return TEXTURE;
    }
}
