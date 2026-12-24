package com.porcupinestudios.tardisrb.creature.silurian.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silurian.Silurian;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Draws Silurians: the skin by caste, eyes that shine in the dark, folded up on the ground when torpid. */
public final class SilurianRenderer extends HumanoidMobRenderer<Silurian, SilurianModel> {
    private static final Map<ResourceLocation, ResourceLocation> SKINS = new HashMap<>();
    private static final RenderType EYES = RenderType.eyes(TardisRB.id("textures/entity/silurian/eyes.png"));

    public SilurianRenderer(EntityRendererProvider.Context context) {
        super(context, new SilurianModel(context.bakeLayer(SilurianModel.LAYER)), 0.5F);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return EYES;
            }

            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light, Silurian s, float swing, float amount,
                    float partial, float age, float yaw, float pitch) {
                if (!s.torpid() && !s.isInvisible()) {
                    getParentModel().renderToBuffer(pose, buffers.getBuffer(EYES), 15728640, OverlayTexture.NO_OVERLAY);
                }
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(Silurian s) {
        return SKINS.computeIfAbsent(s.casteId(), id -> id.withPath(p -> "textures/entity/silurian/" + p + ".png"));
    }

    @Override
    protected void setupRotations(Silurian s, PoseStack pose, float age, float yaw, float partial, float scale) {
        super.setupRotations(s, pose, age, yaw, partial, scale);
        pose.translate(0, -0.6F * Mth.lerp(partial, s.foldO, s.fold), 0);
    }
}
