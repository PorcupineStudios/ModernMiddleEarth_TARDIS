package com.porcupinestudios.tardisengine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisengine.block.FaceBlock;
import com.porcupinestudios.tardisengine.block.SensorBlockEntity;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** The number a sensor reads, on its screen. Never a word like "danger": what a number means is for the player to know. */
public final class SensorRenderer implements BlockEntityRenderer<SensorBlockEntity> {
    private static final int INK = 0xFF7BE8D2;
    private final Font font;

    public SensorRenderer(BlockEntityRendererProvider.Context c) {
        font = c.getFont();
    }

    @Override
    public void render(SensorBlockEntity b, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        String reads = b.reads();
        if (reads.isEmpty()) {
            return;
        }
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        Direction f = b.getBlockState().getValue(FaceBlock.FACING);
        if (f.getAxis().isHorizontal()) {
            pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot()));
        } else {
            pose.mulPose(Axis.XP.rotationDegrees(f == Direction.UP ? -90 : 90));
        }
        // the body is a quarter block thick, against the wall behind
        pose.translate(0, 0, -0.244);
        String number = Float.isNaN(b.reading) ? "--" : figures(b.reading);
        line(pose, buffers, number, -0.14f, Math.min(1 / 42f, 0.56f / font.width(number)));
        String unit = Component.translatable("tardis_engine.unit." + reads).getString();
        line(pose, buffers, unit, 0.13f, Math.min(1 / 80f, 0.56f / font.width(unit)));
        pose.popPose();
    }

    private void line(PoseStack pose, MultiBufferSource buffers, String s, float down, float scale) {
        pose.pushPose();
        pose.translate(0, -down, 0);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(s, -font.width(s) / 2f, -font.lineHeight / 2f, INK, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0,
                LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static String figures(float v) {
        float a = Math.abs(v);
        return String.format(Locale.ROOT, a >= 100 ? "%.0f" : a >= 10 ? "%.1f" : "%.2f", v);
    }
}
