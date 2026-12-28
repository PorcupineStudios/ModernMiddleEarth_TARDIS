package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What an {@link Easel} drew, kept to be drawn again without working it out: only the sides that can be seen from in front,
 * and those that face the reader apart from the thin edges, which don't show from further off. All of it glows, so it
 * doesn't depend on the light.
 */
final class Mesh implements VertexConsumer {
    /** For each corner: its place, its place on the texture and the way its side faces. */
    private static final int STEP = 8;

    private static final class Sides {
        private float[] at = new float[STEP * 64];
        private int[] colors = new int[64];
        private int size;

        void add(float[] corner, int color) {
            if (size == colors.length) {
                at = java.util.Arrays.copyOf(at, at.length * 2);
                colors = java.util.Arrays.copyOf(colors, size * 2);
            }
            System.arraycopy(corner, 0, at, size * STEP, STEP);
            colors[size++] = color;
        }

        void trim() {
            at = java.util.Arrays.copyOf(at, size * STEP);
            colors = java.util.Arrays.copyOf(colors, size);
        }

        void draw(VertexConsumer out, Matrix4f m) {
            for (int i = 0, k = 0; i < size; i++, k += STEP) {
                float x = at[k];
                float y = at[k + 1];
                float z = at[k + 2];
                float a = at[k + 5];
                float b = at[k + 6];
                float c = at[k + 7];
                out.addVertex(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(),
                        m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
                        m.m02() * x + m.m12() * y + m.m22() * z + m.m32(), colors[i], at[k + 3], at[k + 4],
                        OverlayTexture.NO_OVERLAY, Boxes.BRIGHT, m.m00() * a + m.m10() * b + m.m20() * c,
                        m.m01() * a + m.m11() * b + m.m21() * c, m.m02() * a + m.m12() * b + m.m22() * c);
            }
        }
    }

    private final Sides front = new Sides();
    private final Sides edges = new Sides();
    private final float[] corner = new float[STEP];
    private int color;
    private List<Easel.Words> words = List.of();

    /** Keeps what {@code draw} draws. */
    static Mesh of(Font font, java.util.function.Consumer<Easel> draw) {
        Mesh m = new Mesh();
        Easel e = new Easel(new PoseStack(), t -> m, font, Boxes.BRIGHT, Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(0, -1, 0));
        draw.accept(e);
        m.words = e.words();
        m.front.trim();
        m.edges.trim();
        return m;
    }

    /** @param pose the surface's top left corner, x right and y up in blocks, z out of it */
    void draw(VertexConsumer out, Matrix4f pose, boolean close) {
        front.draw(out, pose);
        if (close) {
            edges.draw(out, pose);
        }
    }

    /** The writing that is at least {@code least} blocks high. */
    void write(PoseStack stack, MultiBufferSource buffers, Font font, double least) {
        for (Easel.Words w : words) {
            if (w.scale() * 7 / 16 >= least) {
                w.draw(stack, buffers, font);
            }
        }
    }

    // ------------------------------------------------------------------ taking down what is drawn

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        corner[0] = x;
        corner[1] = y;
        corner[2] = z;
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        color = a << 24 | r << 16 | g << 8 | b;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        corner[3] = u;
        corner[4] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return this;
    }

    /** The last thing said of a corner. */
    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        corner[5] = x;
        corner[6] = y;
        corner[7] = z;
        if (z > -0.5F) {
            (z > 0.5F ? front : edges).add(corner, color);
        }
        return this;
    }

    /** Where a point of the surface is from the eye. */
    static Vector3f from(Matrix4f pose, double x, double y) {
        return pose.transformPosition(new Vector3f((float) x, (float) y, 0));
    }
}
