package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Finds where a model really puts a part, for models that move or scale it inside their own render (rabbits, llamas,
 * every young animal): the model is rendered into nothing, and the part's frame is noted as it goes by.
 */
public final class HeadProbe {
    /** The part looked for; null when nothing is being probed. Read by {@code ModelPartProbeMixin}. */
    public static ModelPart target;
    private static final List<Frame> FRAMES = new ArrayList<>();

    private record Frame(Matrix4f pose, Matrix3f normal) {}

    private HeadProbe() {}

    public static void found(PoseStack pose) {
        FRAMES.add(new Frame(new Matrix4f(pose.last().pose()), new Matrix3f(pose.last().normal())));
    }

    /** Runs {@code draw} in the part's frame, once for each time the model drew it; false if it never did. */
    static boolean at(EntityModel<?> model, ModelPart part, PoseStack pose, Runnable draw) {
        FRAMES.clear();
        target = part;
        try {
            model.renderToBuffer(pose, NOTHING, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1);
        } finally {
            target = null;
        }
        List<Frame> frames = List.copyOf(FRAMES);
        for (Frame f : frames) {
            pose.pushPose();
            pose.last().pose().set(f.pose());
            pose.last().normal().set(f.normal());
            draw.run();
            pose.popPose();
        }
        return !frames.isEmpty();
    }

    /** Takes vertices and draws none. */
    static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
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
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };
}
