package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * A flat surface somewhere in the world to build on in pixels: x to the reader's right and y down from its top left
 * corner, z out of it. Boxes are drawn at once, writing after them. For consoles' controls and screens.
 */
final class Easel {
    /** Sides as they are lit on a surface that faces the reader: down, up, back, front, left, right. */
    private static final float[] LYING = {0.62F, 0.9F, 0.5F, 1, 0.75F, 0.75F};

    /** A line of writing round x, y; {@code scale} is pixels of the surface to one of the font. */
    record Words(String text, double x, double y, double z, int width, float scale, int color, int light) {
        void draw(PoseStack stack, MultiBufferSource buffers, Font font) {
            stack.pushPose();
            stack.translate(x, -y, z);
            stack.scale(scale, -scale, scale);
            font.drawInBatch(text, -width / 2F, -3.5F, color, false, stack.last().pose(), buffers,
                    Font.DisplayMode.POLYGON_OFFSET, 0, light);
            stack.popPose();
        }
    }

    private final PoseStack stack;
    private final MultiBufferSource buffers;
    private final VertexConsumer out;
    private final Font font;
    private final int light;
    private final List<Words> words = new ArrayList<>();

    /** @param origin its top left corner, {@code right} and {@code down} the ways its x and y go, one block long */
    Easel(PoseStack stack, MultiBufferSource buffers, Font font, int light, Vec3 origin, Vec3 right, Vec3 down) {
        this.stack = stack;
        this.buffers = buffers;
        this.font = font;
        this.light = light;
        out = buffers.getBuffer(RenderType.solid());
        Vec3 front = down.cross(right);
        stack.pushPose();
        stack.mulPose(new Matrix4f((float) right.x, (float) right.y, (float) right.z, 0,
                (float) -down.x, (float) -down.y, (float) -down.z, 0,
                (float) front.x, (float) front.y, (float) front.z, 0,
                (float) origin.x, (float) origin.y, (float) origin.z, 1));
        stack.scale(1 / 16F, 1 / 16F, 1 / 16F);
    }

    /** A box from the upper left to the lower right corner, from {@code z0} to {@code z1} off the surface. */
    void box(Boxes.Skin skin, double x0, double y0, double x1, double y1, double z0, double z1, int argb) {
        box(skin, x0, y0, x1, y1, z0, z1, argb, false);
    }

    void box(Boxes.Skin skin, double x0, double y0, double x1, double y1, double z0, double z1, int argb,
            boolean glows) {
        // the textures are laid on 16 pixels to a block
        stack.pushPose();
        stack.scale(16, 16, 16);
        Boxes.skin(out, stack.last(), skin.sprite(), x0 / 16, -y1 / 16, z0 / 16, x1 / 16, -y0 / 16, z1 / 16, argb,
                glows ? Boxes.BRIGHT : light, glows, LYING);
        stack.popPose();
    }

    /** A flat round (eight-sided) piece, {@code r} from its middle to its sides. */
    void round(Boxes.Skin skin, double x, double y, double r, double z0, double z1, double degrees, int argb,
            boolean glows) {
        double side = r * 0.4142;
        for (int i = 0; i < 4; i++) {
            double top = z1 + 0.004 * i;
            turned(x, y, degrees + 45 * i, () -> box(skin, -r, -side, r, side, z0, top, argb, glows));
        }
    }

    /** What {@code draw} adds is turned {@code degrees} clockwise round a point. */
    void turned(double x, double y, double degrees, Runnable draw) {
        stack.pushPose();
        stack.translate(x, -y, 0);
        stack.mulPose(Axis.ZP.rotationDegrees((float) -degrees));
        draw.run();
        stack.popPose();
    }

    /** The same, but leaning back about a line across the surface. */
    void tilted(double x, double y, double z, double degrees, Runnable draw) {
        stack.pushPose();
        stack.translate(x, -y, z);
        stack.mulPose(Axis.XP.rotationDegrees((float) degrees));
        draw.run();
        stack.popPose();
    }

    /** Writing in the middle of a place, as big as fits. */
    void text(String text, double x, double y, double z, double wide, double high, int color, boolean glows) {
        int width = Math.max(1, font.width(text) - 1);
        words.add(new Words(text, x, y, z, width, (float) Math.min(wide / width, high / 7), color,
                glows ? Boxes.BRIGHT : light));
    }

    List<Words> words() {
        return List.copyOf(words);
    }

    void done(boolean writing) {
        if (writing) {
            words.forEach(w -> w.draw(stack, buffers, font));
        }
        stack.popPose();
    }
}
