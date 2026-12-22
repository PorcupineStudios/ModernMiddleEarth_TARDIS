package com.porcupinestudios.tardisrb.creature.ood.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.tardisrb.creature.ood.Ood;
import com.porcupinestudios.tardisrb.creature.ood.OodContent;
import com.porcupinestudios.tardisrb.creature.ood.OodData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Song sight: every mind near is a soft light where its head is, seen through walls. Blue-white for the Ood, warm for
 * people and animals, red for what means harm; it beats a little, faster for those in a hurry.
 */
final class MindLights {
    private static final int STEPS = 20;

    private MindLights() {}

    static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || mc.player == null || mc.level == null
                || !mc.player.hasEffect(OodContent.SONG_SIGHT)) {
            return;
        }
        double range = OodData.tuning().life().sight();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition();
        float fade = Mth.clamp(mc.player.getEffect(OodContent.SONG_SIGHT).getDuration() / 200f, 0, 1);
        BufferBuilder buffer = null;
        PoseStack pose = event.getPoseStack();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity mind) || e == mc.player || !mind.isAlive() || e instanceof ArmorStand
                    || e.distanceToSqr(mc.player) > range * range) {
                continue;
            }
            Vec3 at = e.getEyePosition(partial).subtract(eye);
            float far = (float) at.length();
            float near = Mth.clamp(far / 6, 0, 1); // fades out up close, where the body itself is seen
            float beat = 0.8f + 0.2f * Mth.sin((e.tickCount + partial) * (0.1f + (float) e.getDeltaMovement().length()));
            float alpha = fade * near * beat * (1 - (float) (far / range) * 0.6f) * 0.75f;
            if (alpha < 0.01f) {
                continue;
            }
            if (buffer == null) {
                buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            }
            int rgb = e instanceof Ood o ? o.possessed() ? o.eyes() : 0xA8E4F5 : e instanceof Enemy ? 0xFF5040 : 0xFFD9A0;
            pose.pushPose();
            pose.translate(at.x, at.y, at.z);
            pose.mulPose(event.getCamera().rotation());
            disc(buffer, pose.last().pose(), (0.3f + e.getBbWidth() * 0.35f) * (1 + far * 0.012f), rgb, alpha);
            pose.popPose();
        }
        if (buffer == null) {
            return;
        }
        MeshData mesh = buffer.build();
        if (mesh == null) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** A light with a bright heart: full in the middle, a third at half its radius, nothing at the rim. */
    private static void disc(BufferBuilder b, Matrix4f m, float r, int rgb, float alpha) {
        float cr = (rgb >> 16 & 255) / 255f, cg = (rgb >> 8 & 255) / 255f, cb = (rgb & 255) / 255f;
        for (int i = 0; i < STEPS; i++) {
            float a = Mth.TWO_PI * i / STEPS, z = Mth.TWO_PI * (i + 1) / STEPS;
            float ax = Mth.cos(a) * r, ay = Mth.sin(a) * r, zx = Mth.cos(z) * r, zy = Mth.sin(z) * r;
            float half = alpha * 0.3f;
            b.addVertex(m, 0, 0, 0).setColor(Math.min(1, cr + 0.3f), Math.min(1, cg + 0.3f), Math.min(1, cb + 0.3f), alpha);
            b.addVertex(m, ax * 0.4f, ay * 0.4f, 0).setColor(cr, cg, cb, half);
            b.addVertex(m, zx * 0.4f, zy * 0.4f, 0).setColor(cr, cg, cb, half);
            b.addVertex(m, ax * 0.4f, ay * 0.4f, 0).setColor(cr, cg, cb, half);
            b.addVertex(m, ax, ay, 0).setColor(cr, cg, cb, 0);
            b.addVertex(m, zx, zy, 0).setColor(cr, cg, cb, 0);
            b.addVertex(m, ax * 0.4f, ay * 0.4f, 0).setColor(cr, cg, cb, half);
            b.addVertex(m, zx, zy, 0).setColor(cr, cg, cb, 0);
            b.addVertex(m, zx * 0.4f, zy * 0.4f, 0).setColor(cr, cg, cb, half);
        }
    }
}
