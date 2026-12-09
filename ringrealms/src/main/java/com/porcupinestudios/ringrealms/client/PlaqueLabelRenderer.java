package com.porcupinestudios.ringrealms.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringrealms.RRClientConfig;
import com.porcupinestudios.ringrealms.net.PlaqueLabels;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * Draws plaque labels in the world, like name tags: the plaque the player looks at shows its name, what it is and
 * who is there, and its problem; any plaque with a problem shows a red "!" from {@code problem_marks} blocks away.
 */
public final class PlaqueLabelRenderer {
    private static final int TITLE = 0xFFFFFFFF;
    private static final int LINE = 0xFFD0D0D0;
    private static final int BAD = 0xFFFF6060;
    private static final int GREY = 0xFFA0A0A0;
    private static List<PlaqueLabels.Label> labels = List.of();

    private PlaqueLabelRenderer() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(PlaqueLabelRenderer::render);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> labels = List.of());
    }

    static void accept(PlaqueLabels.Payload p) {
        labels = List.copyOf(p.labels());
    }

    private static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || labels.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        BlockPos looked = mc.hitResult instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK
                ? bh.getBlockPos() : null;
        Camera cam = e.getCamera();
        Vec3 eye = cam.getPosition();
        int marks = RRClientConfig.PROBLEM_MARKS.get();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = e.getPoseStack();
        for (PlaqueLabels.Label l : labels) {
            Vec3 at = Vec3.atCenterOf(l.pos()).add(0, 0.85, 0);
            if (l.pos().equals(looked) && RRClientConfig.PLAQUE_LABELS.get()) {
                Component title = Component.literal(l.title());
                Component line = Component.literal(l.line());
                Component state = l.problem().isEmpty()
                        ? (l.closed() ? Component.translatable("ringrealms.label.closed") : null)
                        : Component.translatable("ringrealms.label.problem", l.problem());
                int rows = state == null ? 2 : 3;
                draw(pose, buffers, cam, at, title, TITLE, -rows * 10 + 0f, true);
                draw(pose, buffers, cam, at, line, LINE, -rows * 10 + 10f, true);
                if (state != null) {
                    draw(pose, buffers, cam, at, state, l.problem().isEmpty() ? GREY : BAD, -rows * 10 + 20f, true);
                }
            } else if (!l.problem().isEmpty() && marks > 0 && at.distanceToSqr(eye) <= (double) marks * marks) {
                draw(pose, buffers, cam, at, Component.literal("!"), BAD, -10f, false);
            }
        }
        buffers.endBatch();
    }

    /** One line of text facing the camera at {@code at}, {@code y} font pixels down from it. */
    private static void draw(PoseStack pose, MultiBufferSource buffers, Camera cam, Vec3 at, Component text,
            int colour, float y, boolean back) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Vec3 eye = cam.getPosition();
        pose.pushPose();
        pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
        pose.mulPose(cam.rotation());
        // far marks stay readable: they grow with distance
        float scale = 0.025f * (back ? 1f : Math.max(1f, (float) at.distanceTo(eye) / 12f));
        pose.scale(scale, -scale, scale);
        Matrix4f m = pose.last().pose();
        float x = -font.width(text) / 2f;
        int bg = back ? (int) (mc.options.getBackgroundOpacity(0.25f) * 255f) << 24 : 0;
        font.drawInBatch(text, x, y, colour, false, m, buffers, Font.DisplayMode.SEE_THROUGH, bg,
                LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
