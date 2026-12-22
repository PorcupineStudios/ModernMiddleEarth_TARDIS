package com.porcupinestudios.tardisrb.creature.vashta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.Shadowed;
import com.porcupinestudios.tardisrb.creature.vashta.SwarmSuit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The second shadow of a player who has one, and the shadow that a suit throws whatever the light: a person's outline
 * laid along the ground from their feet. It is drawn for your own player in first person too: look down and count.
 */
final class ExtraShadows {
    private static final ResourceLocation PERSON = TardisRB.id("textures/entity/vashta/person.png");
    private static final double RANGE = 48;

    private ExtraShadows() {}

    static void render(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || mc.level == null || mc.player == null) {
            return;
        }
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = e.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityShadow(PERSON);
        boolean any = false;
        for (Entity who : mc.level.entitiesForRendering()) {
            if (who.distanceToSqr(camera) > RANGE * RANGE || who.isInvisible() || who.isSpectator()) {
                continue;
            }
            Outline outline = null;
            float time = who.tickCount + partial;
            if (who instanceof Player p && !Shadowed.get(p).none()) {
                Shadowed.State s = Shadowed.get(p);
                int stage = Shadowed.stage(s);
                // it lengthens and darkens as it hungers, and from stage 2 it moves on its own
                float sway = stage < 2 ? 0 : (stage - 1) * 7F * Mth.sin(time * 0.045F);
                outline = new Outline((s.angle() + sway) * Mth.DEG_TO_RAD, 1.9F + 0.35F * stage, 1.1F,
                        0.45F + 0.13F * stage, stage >= 3 ? 0.07F : 0.02F, time);
            } else if (who instanceof SwarmSuit suit && suit.isAlive()) {
                // it reaches ahead of the suit
                outline = new Outline((suit.yBodyRot + 90) * Mth.DEG_TO_RAD, 2.6F, 1.3F, 0.9F, 0.06F, time);
            }
            if (outline == null) {
                continue;
            }
            Vec3 at = who.getPosition(partial);
            PoseStack pose = e.getPoseStack();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            SurfaceDecal.draw(pose.last(), buffers.getBuffer(type), mc.level, at, outline.length() + 0.3, 1.2, 4,
                    outline);
            pose.popPose();
            any = true;
        }
        if (any) {
            buffers.endBatch(type);
        }
    }

    /** A person lying along {@code angle} (radians, from the feet), its edges rippling by {@code ripple} blocks. */
    record Outline(float angle, float length, float width, float strength, float ripple, float time)
            implements SurfaceDecal.Paint {
        private double along(double dx, double dz) {
            return dx * Mth.cos(angle) + dz * Mth.sin(angle);
        }

        private double across(double dx, double dz) {
            double along = along(dx, dz);
            return -dx * Mth.sin(angle) + dz * Mth.cos(angle) + ripple * Mth.sin((float) along * 5 + time * 0.2F);
        }

        @Override
        public float alpha(double dx, double dy, double dz) {
            double a = along(dx, dz) / length, c = across(dx, dz) / width;
            // wide of the outline (beyond the texture's clear edge) nothing need be drawn
            return a < -0.2 || a > 1.2 || Math.abs(c) > 0.8 ? 0
                    : strength * Mth.clamp(1.2F - (float) Math.abs(dy) * 0.5F, 0, 1);
        }

        @Override
        public float u(double dx, double dz) {
            return (float) (across(dx, dz) / width + 0.5);
        }

        @Override
        public float v(double dx, double dz) {
            return (float) (1 - along(dx, dz) / length);
        }
    }
}
