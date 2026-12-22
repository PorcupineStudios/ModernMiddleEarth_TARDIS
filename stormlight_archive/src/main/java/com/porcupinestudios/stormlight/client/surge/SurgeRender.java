package com.porcupinestudios.stormlight.client.surge;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.stormlight.surge.SurgeField;
import com.porcupinestudios.stormlight.surge.SurgeNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Vector3f;

/** Draws the Surges in the world: walls of light, what a Truthwatcher's sight shows, Stormlight on coated blocks. */
final class SurgeRender {
    private static final DustParticleOptions STORMLIGHT = new DustParticleOptions(new Vector3f(0.75f, 0.92f, 1f), 0.8f);
    private static final DustParticleOptions SHEEN = new DustParticleOptions(new Vector3f(0.55f, 0.85f, 0.95f), 0.5f);

    private SurgeRender() {}

    static void level(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        boolean seeing = ClientSurges.seen != null && ClientSurges.now() < ClientSurges.seenUntil;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            pose.pushPose();
            pose.translate(-cam.x, -cam.y, -cam.z);
            for (SurgeField f : ClientSurges.FIELDS.values()) {
                if (f.kind() != SurgeField.Kind.WALL || f.box().distanceToSqr(cam) > 128 * 128) {
                    continue;
                }
                if (seeing) { // a Truthwatcher sees through it
                    LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), f.box(), 0.8f, 0.5f, 1f, 1f);
                } else {
                    wall(mc.level, f, pose, buffers);
                }
            }
            pose.popPose();
            buffers.endBatch();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            pose.pushPose();
            pose.translate(-cam.x, -cam.y, -cam.z);
            float pulse = 0.2f + 0.06f * (float) Math.sin(ClientSurges.now() * 0.12);
            for (SurgeField f : ClientSurges.FIELDS.values()) {
                if (f.box().distanceToSqr(cam) > 64 * 64) {
                    continue;
                }
                if (f.kind() == SurgeField.Kind.STICK) {
                    film(pose, buffers, new AABB(f.pos()).inflate(0.004), 0.65f, 0.9f, 1f, pulse);
                } else if (f.kind() == SurgeField.Kind.SLICK) {
                    AABB b = f.box();
                    double y = f.pos().getY();
                    film(pose, buffers, new AABB(b.minX, y + 0.004, b.minZ, b.maxX, y + 0.02, b.maxZ), 0.55f, 0.85f, 0.95f, pulse);
                }
            }
            buffers.endBatch(RenderType.debugFilledBox());
            pose.popPose();
        } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && seeing) { // the camera's turn is undone by AFTER_LEVEL
            pose.pushPose();
            pose.translate(-cam.x, -cam.y, -cam.z);
            // over everything: what is shown is hidden behind something
            buffers.endBatch();
            VertexConsumer lines = buffers.getBuffer(SurgeRenderTypes.THROUGH);
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            for (SurgeNet.Seen.Mark m : ClientSurges.seen.marks()) {
                AABB box = box(mc.level, m, partial);
                if (box != null) {
                    switch (m.kind()) {
                        case INVISIBLE -> LevelRenderer.renderLineBox(pose, lines, box, 0.75f, 0.95f, 1f, 1f);
                        case WEAK_POINT -> LevelRenderer.renderLineBox(pose, lines, box, 1f, 0.35f, 0.25f, 1f);
                        case ILLUSION -> LevelRenderer.renderLineBox(pose, lines, box, 0.8f, 0.5f, 1f, 1f);
                    }
                }
            }
            for (BlockPos p : ClientSurges.seen.loot()) {
                LevelRenderer.renderLineBox(pose, lines, new AABB(p).deflate(0.05), 1f, 0.85f, 0.3f, 1f);
            }
            buffers.endBatch(SurgeRenderTypes.THROUGH);
            pose.popPose();
        }
    }

    /** A thin film of Stormlight over a box. */
    private static void film(PoseStack pose, MultiBufferSource buffers, AABB b, float red, float green, float blue, float alpha) {
        LevelRenderer.addChainedFilledBoxVertices(pose, buffers.getBuffer(RenderType.debugFilledBox()), b.minX, b.minY, b.minZ,
                b.maxX, b.maxY, b.maxZ, red, green, blue, alpha);
    }

    private static AABB box(ClientLevel level, SurgeNet.Seen.Mark m, float partial) {
        Entity e = level.getEntity(m.entity());
        if (e != null && m.part() >= 0) {
            var parts = e.getParts();
            e = parts != null && m.part() < parts.length ? parts[m.part()] : null;
        }
        if (e == null) {
            return null;
        }
        return e.getBoundingBox().move(e.getPosition(partial).subtract(e.position()));
    }

    private static void wall(ClientLevel level, SurgeField f, PoseStack pose, MultiBufferSource buffers) {
        AABB b = f.box();
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY, b.minZ),
                BlockPos.containing(b.maxX - 0.01, b.maxY - 0.01, b.maxZ - 0.01))) {
            if (!level.getBlockState(p).canBeReplaced()) {
                continue; // something real stands there
            }
            pose.pushPose();
            pose.translate(p.getX(), p.getY(), p.getZ());
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(f.look(), pose, buffers,
                    LevelRenderer.getLightColor(level, p), OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    /** Stormlight drifting off coated blocks, slick ground, pulls, and players moved by a Surge. */
    static void particles(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        long now = ClientSurges.now();
        ClientSurges.TUMBLED.values().removeIf(until -> until <= now);
        RandomSource rnd = mc.level.random;
        for (SurgeField f : ClientSurges.FIELDS.values()) {
            AABB b = f.box();
            if (b.distanceToSqr(mc.player.position()) > 48 * 48) {
                continue;
            }
            switch (f.kind()) {
                case STICK -> {
                    if (rnd.nextInt(3) == 0) {
                        // on one of its faces
                        double[] at = {rnd.nextDouble(), rnd.nextDouble(), rnd.nextDouble()};
                        at[rnd.nextInt(3)] = rnd.nextBoolean() ? 1.02 : -0.02;
                        mc.level.addParticle(STORMLIGHT, f.pos().getX() + at[0], f.pos().getY() + at[1],
                                f.pos().getZ() + at[2], 0, 0.02, 0);
                    }
                }
                case SLICK -> {
                    for (int i = 0; i < 3; i++) {
                        double x = b.minX + rnd.nextDouble() * b.getXsize();
                        double z = b.minZ + rnd.nextDouble() * b.getZsize();
                        mc.level.addParticle(SHEEN, x, f.pos().getY() + 0.05, z, 0, 0, 0);
                    }
                }
                case PULL -> {
                    Vec3 c = Vec3.atCenterOf(f.pos());
                    double r = b.getXsize() / 2;
                    Vec3 o = new Vec3(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian()).normalize().scale(r * 0.7);
                    mc.level.addParticle(ParticleTypes.END_ROD, c.x + o.x, c.y + o.y, c.z + o.z, -o.x * 0.08, -o.y * 0.08,
                            -o.z * 0.08);
                }
                default -> { }
            }
        }
        for (var p : mc.level.players()) {
            SurgeNet.Active a = ClientSurges.of(p);
            if ((a.lashings() > 0 || a.sliding()) && (p != mc.player || !mc.options.getCameraType().isFirstPerson())) {
                mc.level.addParticle(STORMLIGHT, p.getRandomX(0.6), a.sliding() ? p.getY() + 0.05 : p.getRandomY(),
                        p.getRandomZ(0.6), 0, 0.01, 0);
            }
        }
    }

    /** A creature that slipped is drawn on its side. */
    static void tumbleBegin(RenderLivingEvent.Pre<?, ?> e) {
        if (ClientSurges.TUMBLED.containsKey(e.getEntity().getId())) {
            PoseStack pose = e.getPoseStack();
            pose.pushPose();
            pose.translate(0, e.getEntity().getBbWidth() / 2, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-e.getEntity().getYRot()));
            pose.mulPose(Axis.ZP.rotationDegrees(85));
            pose.mulPose(Axis.YP.rotationDegrees(e.getEntity().getYRot()));
        }
    }

    static void tumbleEnd(RenderLivingEvent.Post<?, ?> e) {
        if (ClientSurges.TUMBLED.containsKey(e.getEntity().getId())) {
            e.getPoseStack().popPose();
        }
    }
}
