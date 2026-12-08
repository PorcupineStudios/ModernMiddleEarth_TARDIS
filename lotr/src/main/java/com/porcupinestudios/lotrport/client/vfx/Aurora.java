package com.porcupinestudios.lotrport.client.vfx;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.client.Atmosphere;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The northern lights over Forodwaith and the far north: curtains of green fading to violet, waving and drifting
 * across the northern night sky. Drawn by Middle-earth's sky ({@code client/MiddleEarthSky}) with vanilla's textured
 * sky shader, so an Iris shader pack draws them with its sky program. How strong: the region's {@code vfx.aurora} or
 * the latitude (faint from about the latitude of Angmar, full in Forodwaith), whichever is more, at night, under clear
 * skies. Its texture is drawn here from noise (no art file). Client config {@code vfx.aurora}.
 */
public final class Aurora {
    private static ResourceLocation texture;
    /** Block z north of which the lights start, and the distance over which they come to full. */
    private static final double FROM_Z = -32000;
    private static final double OVER = 26000;

    private Aurora() {}

    /** 0..1: how strong the lights are for a player at this z, by region and latitude, before night and weather. */
    public static float strength(double z) {
        float lat = (float) Mth.clamp((FROM_Z - z) / OVER, 0, 1);
        return Math.max(Atmosphere.vfx().aurora(), lat * lat * (3 - 2 * lat) * 0.9f);
    }

    private static ResourceLocation texture() {
        if (texture == null) {
            int w = 128;
            int h = 64;
            NativeImage img = new NativeImage(w, h, false);
            java.util.Random r = new java.util.Random(0x4155524FL);
            float[] rays = rayProfile(w, 0x4155524FL);
            for (int y = 0; y < h; y++) {
                float v = y / (float) (h - 1); // 0 top, 1 bottom edge
                float body = Mth.sin(v * Mth.PI * 0.5f) * (1 - v * v * v * v * v * v); // soft at both edges
                for (int x = 0; x < w; x++) {
                    float a = body * rays[x];
                    img.setPixelRGBA(x, y, ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | 0xFFFFFF);
                }
            }
            DynamicTexture dyn = new DynamicTexture(img);
            dyn.setFilter(true, false); // smooth between texels
            texture = Minecraft.getInstance().getTextureManager().register(LotrPort.MOD_ID + "_aurora", dyn);
        }
        return texture;
    }

    /**
     * Brightness of each texture column, 0..1, wrapping round: soft swells with gentle contrast, blurred many times
     * so neighbouring columns differ only slightly (no hard spikes).
     */
    public static float[] rayProfile(int w, long seed) {
        java.util.Random r = new java.util.Random(seed);
        float[] rays = new float[w];
        for (int i = 0; i < w; i++) {
            rays[i] = 0.6f + 0.4f * r.nextFloat();
        }
        for (int pass = 0; pass < 12; pass++) {
            float[] s = new float[w];
            for (int x = 0; x < w; x++) {
                s[x] = (rays[(x + w - 2) % w] + 4 * rays[(x + w - 1) % w] + 6 * rays[x]
                        + 4 * rays[(x + 1) % w] + rays[(x + 2) % w]) / 16;
            }
            rays = s;
        }
        return rays;
    }

    /**
     * Draws the curtains in sky space (the camera's rotation only), additive. {@code stars} is the night's star
     * brightness with the rain taken out.
     */
    public static void render(ClientLevel level, Matrix4f sky, float partialTick, float stars) {
        Minecraft mc = Minecraft.getInstance();
        if (!LotrClientConfig.VFX_AURORA.get() || stars <= 0.01f || mc.player == null) {
            return;
        }
        float k = strength(mc.player.getZ()) * Math.min(1, stars * 2);
        if (k <= 0.01f) {
            return;
        }
        float t = (level.getGameTime() % 24000L + partialTick) / 20f;
        if (LotrClientConfig.ATMOSPHERE_REDUCE_MOTION.get()) {
            t = 0;
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, texture());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        int segments = 128;
        for (int c = 0; c < 3; c++) {
            float span = 1.25f - c * 0.2f; // radians either side of north
            float base = 22 + c * 12;
            float height = 42 + c * 10;
            float dist = 100 - c * 6;
            float a0 = k * (0.85f - c * 0.15f);
            // quads, not a triangle strip (#183): shader packs (Iris) handle quads, and each column is cut into
            // ROWS rows so colour and fade change a little per cell; one tall cell per column showed its two
            // triangles as hard diagonal seams
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_TEX_COLOR);
            float[][] col = new float[segments + 1][];
            for (int i = 0; i <= segments; i++) {
                float s = i / (float) segments;
                float ang = (s * 2 - 1) * span + 0.08f * Mth.sin(s * 9 + t * 0.21f + c * 2.1f)
                        + 0.04f * Mth.sin(s * 23 - t * 0.37f + c);
                float x = Mth.sin(ang) * dist;
                float z = -Mth.cos(ang) * dist;
                float y0 = base + 5 * Mth.sin(s * 7 + t * 0.15f + c);
                float y1 = y0 + height * (0.75f + 0.25f * Mth.sin(s * 5 - t * 0.11f + c * 1.7f));
                float edge = Mth.sin(s * Mth.PI); // fade at the ends of the curtain
                float pulse = 0.75f + 0.25f * Mth.sin(t * 0.5f + s * 13 + c * 3);
                float a = a0 * edge * pulse;
                float u = s * 1.5f + t * 0.01f * (c + 1);
                col[i] = new float[] {x, z, y0, y1, a, u};
            }
            for (int i = 0; i < segments; i++) {
                for (int r = 0; r < ROWS; r++) {
                    vertex(b, sky, col[i], r / (float) ROWS);
                    vertex(b, sky, col[i], (r + 1) / (float) ROWS);
                    vertex(b, sky, col[i + 1], (r + 1) / (float) ROWS);
                    vertex(b, sky, col[i + 1], r / (float) ROWS);
                }
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    /** Rows each curtain column is cut into, top to bottom. */
    private static final int ROWS = 8;

    /**
     * One corner of a curtain cell, {@code v} of the way down a column {x, z, y0, y1, alpha, u}: violet and faint at
     * the top, green and bright at the foot, the colour blended smoothly between.
     */
    private static void vertex(BufferBuilder b, Matrix4f sky, float[] col, float v) {
        float y = Mth.lerp(v, col[3], col[2]);
        float spread = Mth.lerp(v, 1f, 1.02f);
        float k = v * v * (3 - 2 * v); // smoothstep
        b.addVertex(sky, col[0] * spread, y, col[1] * spread).setUv(col[5], v)
                .setColor(Mth.lerp(k, 0.55f, 0.25f), Mth.lerp(k, 0.35f, 1f), Mth.lerp(k, 1f, 0.55f),
                        col[4] * Mth.lerp(k, 0.5f, 1f));
    }
}
