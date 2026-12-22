package com.porcupinestudios.stormlight.client.spren;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

/**
 * Skins no texture can hold, laid over a model as it is drawn, with ordinary render types so shader packs cope: a
 * highspren's stars, which stay where they are as it moves, the oily sheen of an inkspren, a mistspren's drifting fog.
 * Vertices come in relative to the camera, along the world's axes.
 */
final class SprenSkins {
    private SprenSkins() {
    }

    /** A vertex consumer that is only ever given whole vertices, as model parts give them. */
    private abstract static class Skin implements VertexConsumer {
        final VertexConsumer to;

        Skin(VertexConsumer to) {
            this.to = to;
        }

        @Override
        public abstract void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                float nx, float ny, float nz);

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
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
    }

    /**
     * A hole with stars behind it: each vertex takes the piece of sky in its direction from the eye, so the stars stand
     * still while the figure moves across them. Lit evenly, so only the outline shows. Works on whole quads.
     */
    static final class Stars extends Skin {
        private static final float TILES = 4; // of the star texture round the horizon: whole, so the join is unseen
        private final float[] x = new float[4];
        private final float[] y = new float[4];
        private final float[] z = new float[4];
        private int n;

        Stars(VertexConsumer to) {
            super(to);
        }

        @Override
        public void addVertex(float vx, float vy, float vz, int color, float u, float v, int overlay, int light,
                float nx, float ny, float nz) {
            x[n] = vx;
            y[n] = vy;
            z[n] = vz;
            if (++n < 4) {
                return;
            }
            n = 0;
            float first = 0;
            for (int i = 0; i < 4; i++) {
                float around = (float) (Mth.atan2(z[i], x[i]) / (Math.PI * 2));
                if (i == 0) {
                    first = around;
                } else if (around - first > 0.5f) {
                    around -= 1;
                } else if (around - first < -0.5f) {
                    around += 1;
                }
                float up = (float) (Mth.atan2(y[i], Math.sqrt(x[i] * x[i] + z[i] * z[i])) / (Math.PI * 2));
                to.addVertex(x[i], y[i], z[i], -1, around * TILES, -up * TILES, OverlayTexture.NO_OVERLAY,
                        LightTexture.FULL_BRIGHT, 0, 1, 0);
            }
        }
    }

    /**
     * Colours that slide with the angle it is seen from: the whole rainbow for ink (oil on black marble), or one
     * colour's highlight for polished metal and glass.
     */
    static final class Sheen extends Skin {
        private final int tint; // 0: prismatic
        private final float strength;

        Sheen(VertexConsumer to, int tint, float strength) {
            super(to);
            this.tint = tint;
            this.strength = strength;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                float nx, float ny, float nz) {
            float d = Mth.sqrt(x * x + y * y + z * z);
            float facing = d < 1e-4f ? 1 : Math.abs((x * nx + y * ny + z * nz) / d);
            float edge = 1 - facing;
            int rgb;
            float a;
            if (tint == 0) {
                float hue = facing * 1.4f + (nx * 0.3f + ny * 0.5f + nz * 0.2f) + (x + z) / Math.max(d, 1) * 0.25f + y * 0.35f;
                rgb = Mth.hsvToRgb(hue - Mth.floor(hue), 0.62f, 1.0f);
                a = strength * (0.35f + 0.65f * edge);
            } else {
                float glint = (float) Math.pow(Math.abs(Mth.sin((facing + ny * 0.4f + y * 0.6f) * 5)), 6);
                rgb = tint;
                a = strength * glint;
            }
            to.addVertex(x, y, z, FastColor.ARGB32.color((int) (Mth.clamp(a, 0, 1) * 255), rgb & 0xFFFFFF), u * 8, v * 8,
                    overlay, light, nx, ny, nz);
        }
    }

    /** Fog: a cloud texture drifting over the shape, rising. */
    static final class Fog extends Skin {
        private final float drift;
        private final int color;

        Fog(VertexConsumer to, float drift, int color) {
            super(to);
            this.drift = drift;
            this.color = color;
        }

        @Override
        public void addVertex(float x, float y, float z, int c, float u, float v, int overlay, int light,
                float nx, float ny, float nz) {
            to.addVertex(x, y, z, color, u * 2 + drift * 0.6f, v * 1.5f + drift, overlay, light, nx, ny, nz);
        }
    }
}
