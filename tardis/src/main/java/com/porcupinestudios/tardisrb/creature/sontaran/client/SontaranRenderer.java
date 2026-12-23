package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/** Draws a Sontaran in its rank's skin, with its gear, and the vent glowing (dead while it is stunned). */
public final class SontaranRenderer extends MobRenderer<Sontaran, SontaranModel> {
    private static final Map<String, ResourceLocation> SKINS = new HashMap<>();

    public SontaranRenderer(EntityRendererProvider.Context context) {
        super(context, new SontaranModel(context.bakeLayer(SontaranModel.LAYER)), 0.55f);
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        addLayer(new Glow(this));
    }

    @Override
    public ResourceLocation getTextureLocation(Sontaran mob) {
        return SKINS.computeIfAbsent(mob.look(), look -> TardisRB.id("textures/entity/sontaran/" + look + ".png"));
    }

    private static final class Glow extends RenderLayer<Sontaran, SontaranModel> {
        private static final RenderType TYPE = RenderType.eyes(TardisRB.id("textures/entity/sontaran/glow.png"));

        Glow(RenderLayerParent<Sontaran, SontaranModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Sontaran mob, float swing,
                float amount, float partial, float age, float yaw, float pitch) {
            if (mob.isInvisible()) {
                return;
            }
            float shine = mob.isStunned() ? (mob.getRandom().nextInt(5) == 0 ? 0.9f : 0.08f)
                    : 0.75f + 0.25f * Mth.sin(age * 0.12f);
            int c = (int) (shine * 255);
            VertexConsumer out = buffers.getBuffer(TYPE);
            getParentModel().renderToBuffer(pose, out, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    FastColor.ARGB32.color(255, c, c, c));
        }
    }
}
