package com.porcupinestudios.ringbearer.api.client.disguise;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/**
 * Hands every quad a model draws to {@link Effect} before it reaches the real buffer, so an effect can cut up, move
 * or drop any mob's faces without knowing its model. Anything that isn't drawn in quads passes through.
 */
public final class QuadBuffers implements MultiBufferSource {
    /** One corner of a quad, as the model wrote it. */
    public static final class Corner {
        public float x;
        public float y;
        public float z;
        public float u;
        public float v;
        public float nx;
        public float ny;
        public float nz;
        public int colour = -1;
        public int overlay;
        public int light;

        void set(Corner o) {
            x = o.x;
            y = o.y;
            z = o.z;
            u = o.u;
            v = o.v;
            nx = o.nx;
            ny = o.ny;
            nz = o.nz;
            colour = o.colour;
            overlay = o.overlay;
            light = o.light;
        }

        /** Writes this corner at another place. */
        public void emit(VertexConsumer out, float px, float py, float pz, float pu, float pv) {
            out.addVertex(px, py, pz, colour, pu, pv, overlay, light, nx, ny, nz);
        }
    }

    @FunctionalInterface
    public interface Effect {
        /** Draws the quad (corners in order round it) however it likes, or not at all. */
        void quad(Corner[] quad, VertexConsumer out);
    }

    private final MultiBufferSource target;
    private final Effect effect;

    public QuadBuffers(MultiBufferSource target, Effect effect) {
        this.target = target;
        this.effect = effect;
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        VertexConsumer out = target.getBuffer(type);
        return type.mode() == VertexFormat.Mode.QUADS ? new Catcher(out, effect) : out;
    }

    private static final class Catcher implements VertexConsumer {
        private final VertexConsumer out;
        private final Effect effect;
        private final Corner[] quad = {new Corner(), new Corner(), new Corner(), new Corner()};
        private int at = -1;
        private Corner now = quad[0];

        Catcher(VertexConsumer out, Effect effect) {
            this.out = out;
            this.effect = effect;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            at = (at + 1) & 3;
            now = quad[at];
            now.x = x;
            now.y = y;
            now.z = z;
            now.colour = -1;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            now.colour = a << 24 | r << 16 | g << 8 | b;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            now.u = u;
            now.v = v;
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            now.overlay = u & 0xFFFF | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            now.light = u & 0xFFFF | v << 16;
            return this;
        }

        /** Every entity format ends with the normal, so the quad is whole when its fourth corner's normal is set. */
        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            now.nx = x;
            now.ny = y;
            now.nz = z;
            if (at == 3) {
                effect.quad(quad, out);
            }
            return this;
        }
    }
}
