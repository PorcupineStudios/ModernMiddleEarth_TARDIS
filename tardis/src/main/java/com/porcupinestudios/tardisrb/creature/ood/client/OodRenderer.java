package com.porcupinestudios.tardisrb.creature.ood.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

/** Draws an Ood in its role's look, and over it the glow of whatever looks out of its eyes. */
public final class OodRenderer extends MobRenderer<Ood, OodModel> {
    private static final ResourceLocation WILD = TardisRB.id("textures/entity/ood/wild.png");
    private static final ResourceLocation EYES = TardisRB.id("textures/entity/ood/eyes.png");
    /** The colour a singing Ood's eyes and sphere light with. */
    private static final int SONG = 0x9FD8E8;

    public OodRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new OodModel(ctx.bakeLayer(OodModel.LAYER)), 0.4f);
        addLayer(new RenderLayer<>(this) {
            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, Ood ood, float swing, float amount,
                    float partial, float age, float yaw, float pitch) {
                int colour = ood.possessed() ? ood.eyes() : ood.singing() ? SONG : -1;
                if (colour >= 0 && !ood.isInvisible()) {
                    getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(EYES)),
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, FastColor.ARGB32.opaque(colour));
                }
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(Ood ood) {
        ResourceLocation look = ood.look().isEmpty() ? null : ResourceLocation.tryParse(ood.look());
        return look == null ? WILD : look;
    }

    @Override
    protected void scale(Ood ood, PoseStack pose, float partial) {
        pose.scale(0.98f, 0.98f, 0.98f);
    }
}
