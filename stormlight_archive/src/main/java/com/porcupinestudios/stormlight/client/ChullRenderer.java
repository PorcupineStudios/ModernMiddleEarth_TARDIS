package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.Chull;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Draws the chull; young chulls at half size. */
public class ChullRenderer extends MobRenderer<Chull, ChullModel> {
    private static final ResourceLocation TEXTURE = StormlightArchive.id("textures/entity/chull.png");

    public ChullRenderer(EntityRendererProvider.Context context) {
        super(context, new ChullModel(context.bakeLayer(ChullModel.LAYER)), 1.1f);
    }

    /** A big chull is drawn on its rig; a small one with the plain model. */
    @Override
    public void render(Chull chull, float yaw, float partialTick, PoseStack pose,
                       net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
        if (com.porcupinestudios.ringbearer.api.client.rig.RigRenderer.draw(chull, TEXTURE, partialTick, pose, buffers,
                light)) {
            return;
        }
        super.render(chull, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Chull chull) {
        return TEXTURE;
    }

    @Override
    protected void scale(Chull chull, PoseStack pose, float partialTick) {
        if (chull.isBaby()) {
            pose.scale(0.5f, 0.5f, 0.5f);
        }
    }
}
