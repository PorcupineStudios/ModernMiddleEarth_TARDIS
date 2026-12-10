package com.porcupinestudios.tardisrb.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The players' blocks in the Regenerator's way, outlined red (Kayla 2026-12-10: "it should be highlighted red so
 * players know which block to move"): a red box round each with a faint red fill, until the
 * time runs out, the next answer from the Regenerator replaces them or the block is gone. Vanilla render types only.
 */
public final class RegenHighlights {
    private static List<BlockPos> shown = List.of();
    private static long until;

    private RegenHighlights() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
                render(e.getPoseStack(), e.getCamera().getPosition());
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> shown = List.of());
    }

    public static void show(List<BlockPos> blocks, int seconds) {
        shown = List.copyOf(blocks);
        until = System.currentTimeMillis() + seconds * 1000L;
    }

    public static List<BlockPos> shown() {
        return System.currentTimeMillis() < until ? shown : List.of();
    }

    private static void render(PoseStack pose, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        if (shown.isEmpty() || mc.level == null) {
            return;
        }
        if (System.currentTimeMillis() > until) {
            shown = List.of();
            return;
        }
        float pulse = 0.75F + 0.25F * (float) Math.sin(System.currentTimeMillis() / 180.0);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        VertexConsumer fill = buffers.getBuffer(RenderType.debugFilledBox());
        for (BlockPos p : shown) {
            if (!mc.level.getBlockState(p).isAir()) {
                AABB b = new AABB(p).inflate(0.004);
                LevelRenderer.addChainedFilledBoxVertices(pose, fill, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ,
                        1F, 0.1F, 0.1F, 0.28F * pulse);
            }
        }
        buffers.endBatch(RenderType.debugFilledBox());
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (BlockPos p : shown) {
            if (!mc.level.getBlockState(p).isAir()) {
                LevelRenderer.renderLineBox(pose, lines, new AABB(p).inflate(0.01), 1F, 0.15F, 0.1F, pulse);
            }
        }
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }
}
