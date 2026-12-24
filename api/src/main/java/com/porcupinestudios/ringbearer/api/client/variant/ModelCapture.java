package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.api.variant.skin.Facing;
import com.porcupinestudios.ringbearer.api.variant.skin.UvFace;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Reads a model's faces by rendering it into a {@link VertexConsumer} that keeps each quad's texture rectangle and
 * normal instead of drawing. Works for any model that renders quads, whatever mod made it. The head, if found, is
 * rendered again on its own with its rotation zeroed, so its faces are marked and its front is known.
 */
final class ModelCapture implements VertexConsumer {
    private record Quad(float u0, float v0, float u1, float v1, float nx, float ny, float nz, UvFace.Placement at) {}

    private final List<Quad> quads = new ArrayList<>();
    private int count;
    private float minU;
    private float minV;
    private float maxU;
    private float maxV;
    private float nx;
    private float ny;
    private float nz;
    private final float[] px = new float[4];
    private final float[] py = new float[4];
    private final float[] pz = new float[4];
    private final float[] pu = new float[4];

    ModelCapture() {}

    /** The faces of {@code model} (already posed for an entity) on a {@code width x height} texture. */
    static List<UvFace> faces(Consumer<VertexConsumer> draw, List<ModelPart> head, int width, int height) {
        Map<String, UvFace> out = new LinkedHashMap<>();
        head.stream().filter(h -> h.visible).forEach(h -> {
            ModelCapture capture = new ModelCapture();
            float x = h.xRot;
            float y = h.yRot;
            float z = h.zRot;
            h.xRot = 0;
            h.yRot = 0;
            h.zRot = 0;
            try {
                h.render(new PoseStack(), capture, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            } finally {
                h.xRot = x;
                h.yRot = y;
                h.zRot = z;
            }
            capture.collect(width, height, true, out);
        });
        ModelCapture capture = new ModelCapture();
        draw.accept(capture);
        capture.collect(width, height, false, out);
        return List.copyOf(out.values());
    }

    /** What this has read so far, as faces on a texture of this size; none of them the head's. */
    List<UvFace> faces(int width, int height) {
        Map<String, UvFace> out = new LinkedHashMap<>();
        collect(width, height, false, out);
        return List.copyOf(out.values());
    }

    private void collect(int width, int height, boolean head, Map<String, UvFace> out) {
        flush();
        for (Quad q : quads) {
            int x0 = Math.max(0, Math.round(q.u0 * width));
            int y0 = Math.max(0, Math.round(q.v0 * height));
            int x1 = Math.min(width, Math.round(q.u1 * width));
            int y1 = Math.min(height, Math.round(q.v1 * height));
            if (x1 <= x0 || y1 <= y0) {
                continue;
            }
            // model space has y pointing down: a face whose normal points to -y is a top face
            Facing facing = q.ny < -0.7f ? Facing.TOP : q.ny > 0.7f ? Facing.BOTTOM
                    : head && q.nz < -0.7f ? Facing.FRONT : Facing.SIDE;
            out.putIfAbsent(x0 + "," + y0 + "," + x1 + "," + y1,
                    new UvFace(x0, y0, x1, y1, facing, head, head ? q.at : null));
        }
    }

    private void flush() {
        if (count == 4) {
            float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len > 0) {
                quads.add(new Quad(minU, minV, maxU, maxV, nx / len, ny / len, nz / len, placement()));
            }
        }
        count = 0;
        minU = Float.MAX_VALUE;
        minV = Float.MAX_VALUE;
        maxU = -Float.MAX_VALUE;
        maxV = -Float.MAX_VALUE;
        nx = 0;
        ny = 0;
        nz = 0;
    }

    /** The quad's bounds, and whether its front-most corner (least z) is on its low-u edge. */
    private UvFace.Placement placement() {
        float x0 = Float.MAX_VALUE;
        float y0 = Float.MAX_VALUE;
        float z0 = Float.MAX_VALUE;
        float x1 = -Float.MAX_VALUE;
        float y1 = -Float.MAX_VALUE;
        float z1 = -Float.MAX_VALUE;
        int front = 0;
        for (int i = 0; i < 4; i++) {
            x0 = Math.min(x0, px[i]);
            y0 = Math.min(y0, py[i]);
            x1 = Math.max(x1, px[i]);
            y1 = Math.max(y1, py[i]);
            z1 = Math.max(z1, pz[i]);
            if (pz[i] < z0) {
                z0 = pz[i];
                front = i;
            }
        }
        boolean low = Math.abs(pu[front] - minU) <= Math.abs(pu[front] - maxU);
        return new UvFace.Placement(x0, y0, z0, x1, y1, z1, low);
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        if (count == 4 || count == 0) {
            flush();
        }
        px[count] = x;
        py[count] = y;
        pz[count] = z;
        pu[count] = 0;
        count++;
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        if (count > 0) {
            pu[count - 1] = u;
        }
        minU = Math.min(minU, u);
        minV = Math.min(minV, v);
        maxU = Math.max(maxU, u);
        maxV = Math.max(maxV, v);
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

    @Override
    public VertexConsumer setNormal(float normalX, float normalY, float normalZ) {
        nx += normalX;
        ny += normalY;
        nz += normalZ;
        return this;
    }
}
