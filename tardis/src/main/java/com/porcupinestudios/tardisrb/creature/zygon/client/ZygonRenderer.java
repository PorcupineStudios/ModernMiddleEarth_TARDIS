package com.porcupinestudios.tardisrb.creature.zygon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.zygon.Zygon;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/** Draws a Zygon in its own body: the texture of its caste, and the light in its hands as it charges. */
public class ZygonRenderer extends MobRenderer<Zygon, ZygonModel> {
    /** The model stands 37 pixels tall; the creature 2.05 blocks. */
    private static final float SIZE = 0.9f;
    private static final ResourceLocation GLOW = TardisRB.id("textures/entity/zygon/charge.png");

    public ZygonRenderer(EntityRendererProvider.Context context) {
        super(context, new ZygonModel(BoxModels.load(context.getResourceManager(),
                TardisRB.id("zygon/model/zygon.json"))), 0.5f);
        addLayer(new Charge(this));
    }

    @Override
    public ResourceLocation getTextureLocation(Zygon z) {
        return z.caste().withPath(p -> "textures/entity/zygon/" + p + ".png");
    }

    @Override
    protected void scale(Zygon z, PoseStack pose, float partial) {
        pose.scale(SIZE, SIZE, SIZE);
    }

    private static final class Charge extends RenderLayer<Zygon, ZygonModel> {
        Charge(ZygonRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Zygon z, float swing, float amount,
                float partial, float age, float yaw, float pitch) {
            float charge = z.charge();
            if (charge <= 0 || z.isInvisible()) {
                return;
            }
            float flicker = 0.8f + 0.2f * Mth.sin(age * 3.1f) * Mth.sin(age * 1.7f);
            int a = (int) (255 * Mth.clamp(charge * flicker, 0, 1));
            getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, FastColor.ARGB32.color(255, a, a, a)); // additive: dark is clear
        }
    }
}
