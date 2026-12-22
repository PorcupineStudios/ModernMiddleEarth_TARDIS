package com.porcupinestudios.tardisrb.creature.silence.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.Confessor;
import com.porcupinestudios.tardisrb.creature.silence.SilentEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws a Silent: right way up or hanging, the glint in its sockets, and the lightning at its fingers. */
final class SilentRenderer extends MobRenderer<SilentEntity, SilentModel> {
    private static final ResourceLocation SKIN = TardisRB.id("textures/entity/silent/silent.png");
    private static final ResourceLocation CONFESSOR = TardisRB.id("textures/entity/silent/confessor.png");
    private static final RenderType EYES = RenderType.eyes(TardisRB.id("textures/entity/silent/silent_eyes.png"));
    private static final RenderType HANDS = RenderType.eyes(TardisRB.id("textures/entity/silent/silent_hands.png"));

    SilentRenderer(EntityRendererProvider.Context context) {
        super(context, new SilentModel(context.bakeLayer(SilentModel.LAYER)), 0.45F);
        addLayer(new Glow(this));
    }

    @Override
    public ResourceLocation getTextureLocation(SilentEntity e) {
        return e instanceof Confessor ? CONFESSOR : SKIN;
    }

    @Override
    protected void setupRotations(SilentEntity e, PoseStack pose, float bob, float yaw, float partial, float scale) {
        super.setupRotations(e, pose, bob, yaw, partial, scale);
        if (e.mode() == SilentEntity.Mode.ROOST) {
            pose.translate(0, e.getBbHeight() + 0.02F, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
        }
    }

    @Override
    protected float getFlipDegrees(SilentEntity e) {
        // it folds up where it stands instead of toppling like cattle
        return 0;
    }

    @Override
    protected void scale(SilentEntity e, PoseStack pose, float partial) {
        if (e instanceof Confessor) {
            pose.scale(1.2F, 1.2F, 1.2F);
        }
        if (e.deathTime > 0) {
            float t = Mth.clamp((e.deathTime + partial) / 20F, 0, 1);
            pose.scale(1 + 0.15F * t, 1 - 0.8F * t * t, 1 + 0.15F * t);
        }
    }

    @Override
    public void render(SilentEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(e, yaw, partial, pose, buffers, light);
        Entity to = e.struck();
        if (to == null) {
            return;
        }
        Vec3 at = e.getPosition(partial);
        Vec3 end = to.getPosition(partial).add(0, to.getBbHeight() * 0.6, 0).subtract(at);
        Vec3 look = end.multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-look.z, 0, look.x);
        Vector3f cam = entityRenderDispatcher.camera.getPosition().subtract(at).toVector3f();
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        for (int i = 0; i < 2; i++) {
            Vec3 from = look.scale(1.15).add(side.scale(i == 0 ? 0.3 : -0.3)).add(0, 1.85, 0);
            for (int k = 0; k < 3; k++) {
                Arcs.arc(vc, pose.last().pose(), cam, from.toVector3f(), end.toVector3f(),
                        e.getId() * 31L + e.tickCount * 7L + i * 101L + k, 0.28F, k == 0 ? 0.07F : 0.035F, 0.9F);
            }
        }
    }

    @Override
    public boolean shouldRender(SilentEntity e, net.minecraft.client.renderer.culling.Frustum frustum, double x,
            double y, double z) {
        return super.shouldRender(e, frustum, x, y, z) || e.struck() != null;
    }

    /** Eyes that catch no light but give a little, and hands that burn blue while it charges. */
    private static final class Glow extends RenderLayer<SilentEntity, SilentModel> {
        Glow(RenderLayerParent<SilentEntity, SilentModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, SilentEntity e, float swing,
                float amount, float partial, float age, float yaw, float pitch) {
            if (e.isInvisible()) {
                return;
            }
            getParentModel().renderToBuffer(pose, buffers.getBuffer(EYES), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY);
            boolean charging = e.mode() == SilentEntity.Mode.CHARGE;
            if (!charging && e.struck() == null) {
                return;
            }
            float power = charging ? Mth.clamp((e.modeTicks() + partial) / 40F, 0, 1) : 1;
            float flicker = power * (0.75F + 0.25F * Mth.sin(age * 1.9F));
            getParentModel().renderToBuffer(pose, buffers.getBuffer(HANDS), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, FastColor.ARGB32.colorFromFloat(1, flicker, flicker, flicker));
            // sparks jumping between its fingers
            VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
            for (int i = 0; i < 2; i++) {
                pose.pushPose();
                getParentModel().toFingers(i, pose);
                Matrix4f m = pose.last().pose();
                RandomSource r = RandomSource.create(e.getId() * 13L + e.tickCount / 2 * 91L + i);
                for (int k = 0; k < 1 + (int) (power * 4); k++) {
                    Vector3f a = new Vector3f(r.nextFloat() - 0.5F, r.nextFloat() * 0.6F - 0.5F, r.nextFloat() - 0.5F)
                            .mul(0.3F);
                    Vector3f b = new Vector3f(r.nextFloat() - 0.5F, r.nextFloat() - 0.4F, r.nextFloat() - 0.5F)
                            .mul(0.35F + 0.5F * power);
                    Arcs.arc(vc, m, new Vector3f(0, 0, -4), a, b, r.nextLong(), 0.07F, 0.018F, 0.8F * power);
                }
                pose.popPose();
            }
        }
    }
}
