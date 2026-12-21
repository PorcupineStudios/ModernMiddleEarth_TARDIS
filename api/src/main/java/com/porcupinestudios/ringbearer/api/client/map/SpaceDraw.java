package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.ringbearer.api.map.ink.GlobeCamera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/** Drawing globes, discs and orbits in a screen: shared by the globe and star-system views. */
public final class SpaceDraw {
    private static final int LAT_STEPS = 36;
    private static final int LON_STEPS = 72;

    private SpaceDraw() {}

    /**
     * A lit globe through the camera: the texture wrapped round it (whole surface, equirectangular) or, without one,
     * {@code color}. Light comes from {@code light} (a direction in screen space: x right, y up, z towards the
     * viewer); the night side keeps {@code ambient}.
     */
    public static void globe(GuiGraphics g, GlobeCamera cam, ResourceLocation texture, int color, double[] light,
            float ambient) {
        Matrix4f m = g.pose().last().pose();
        float cr = ((color >> 16) & 0xFF) / 255f;
        float cg = ((color >> 8) & 0xFF) / 255f;
        float cb = (color & 0xFF) / 255f;
        BufferBuilder b;
        if (texture != null) {
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        double len = Math.sqrt(light[0] * light[0] + light[1] * light[1] + light[2] * light[2]);
        double lx = light[0] / len;
        double ly = light[1] / len;
        double lz = light[2] / len;
        boolean any = false;
        double[][] p = new double[4][];
        double[][] uv = new double[4][];
        for (int i = 0; i < LAT_STEPS; i++) {
            double v0 = i / (double) LAT_STEPS;
            double v1 = (i + 1) / (double) LAT_STEPS;
            for (int j = 0; j < LON_STEPS; j++) {
                double u0 = j / (double) LON_STEPS;
                double u1 = (j + 1) / (double) LON_STEPS;
                uv[0] = new double[] {u0, v0};
                uv[1] = new double[] {u0, v1};
                uv[2] = new double[] {u1, v1};
                uv[3] = new double[] {u1, v0};
                double maxDepth = -1;
                for (int k = 0; k < 4; k++) {
                    double lon = uv[k][0] * 2 * Math.PI - Math.PI;
                    double lat = Math.PI / 2 - uv[k][1] * Math.PI;
                    p[k] = cam.project(lon, lat);
                    maxDepth = Math.max(maxDepth, p[k][2]);
                }
                if (maxDepth <= 0) {
                    continue;
                }
                for (int k = 0; k < 4; k++) {
                    // the normal on screen: x right, y up, z = depth
                    double nx = (p[k][0] - cam.centerX) / cam.radius;
                    double ny = (cam.centerY - p[k][1]) / cam.radius;
                    double nz = Math.max(0, p[k][2]);
                    double lit = Math.max(0, nx * lx + ny * ly + nz * lz);
                    float f = (float) (ambient + (1 - ambient) * lit);
                    // rim fade so the edge reads as a round ink line rather than a jagged one
                    float a = (float) Math.min(1, Math.max(0, p[k][2]) * 12 + 0.15);
                    if (texture != null) {
                        b.addVertex(m, (float) p[k][0], (float) p[k][1], 0).setUv((float) uv[k][0], (float) uv[k][1])
                                .setColor(f, f, f, a);
                    } else {
                        b.addVertex(m, (float) p[k][0], (float) p[k][1], 0).setColor(cr * f, cg * f, cb * f, a);
                    }
                }
                any = true;
            }
        }
        if (any) {
            BufferUploader.drawWithShader(b.buildOrThrow());
        } else {
            b.build();
        }
        RenderSystem.enableCull();
    }

    /** Lines of longitude every 30 degrees and latitude every 30, on the near side. */
    public static void graticule(GuiGraphics g, GlobeCamera cam, int color, float strength) {
        if (strength <= 0) {
            return;
        }
        int c = (Math.round(strength * 255) << 24) | (color & 0xFFFFFF);
        for (int lonDeg = -180; lonDeg < 180; lonDeg += 30) {
            for (int s = -88; s <= 88; s += 2) {
                dotOn(g, cam, Math.toRadians(lonDeg), Math.toRadians(s), c);
            }
        }
        for (int latDeg = -60; latDeg <= 60; latDeg += 30) {
            for (int s = -180; s < 180; s += 2) {
                dotOn(g, cam, Math.toRadians(s), Math.toRadians(latDeg), c);
            }
        }
    }

    private static void dotOn(GuiGraphics g, GlobeCamera cam, double lon, double lat, int c) {
        double[] p = cam.project(lon, lat);
        if (p[2] > 0.02) {
            int x = (int) Math.floor(p[0]);
            int y = (int) Math.floor(p[1]);
            g.fill(x, y, x + 1, y + 1, c);
        }
    }

    /** The globe's rim, inked. */
    public static void rim(GuiGraphics g, double cx, double cy, double r, int color) {
        int steps = Math.max(24, (int) (r * 0.8));
        for (int k = 0; k < steps; k++) {
            double a = k * 2 * Math.PI / steps;
            int x = (int) Math.floor(cx + Math.cos(a) * r);
            int y = (int) Math.floor(cy + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    /** A filled disc with a soft halo (a star). */
    public static void disc(GuiGraphics g, double cx, double cy, double r, int color, float halo) {
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        float cr = ((color >> 16) & 0xFF) / 255f;
        float cg = ((color >> 8) & 0xFF) / 255f;
        float cb = (color & 0xFF) / 255f;
        int steps = Math.max(16, (int) r);
        if (halo > 0) {
            BufferBuilder h = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            h.addVertex(m, (float) cx, (float) cy, 0).setColor(cr, cg, cb, halo);
            for (int k = 0; k <= steps; k++) {
                double a = -k * 2 * Math.PI / steps;
                h.addVertex(m, (float) (cx + Math.cos(a) * r * 2.2), (float) (cy + Math.sin(a) * r * 2.2), 0)
                        .setColor(cr, cg, cb, 0f);
            }
            BufferUploader.drawWithShader(h.buildOrThrow());
        }
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(m, (float) cx, (float) cy, 0).setColor(cr, cg, cb, 1f);
        for (int k = 0; k <= steps; k++) {
            double a = -k * 2 * Math.PI / steps;
            b.addVertex(m, (float) (cx + Math.cos(a) * r), (float) (cy + Math.sin(a) * r), 0).setColor(cr, cg, cb, 1f);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
    }

    /** A dotted ink circle (an orbit, as on an orrery drawing). */
    public static void orbit(GuiGraphics g, double cx, double cy, double r, int color) {
        int steps = Math.max(32, (int) (r * 2 * Math.PI / 4));
        for (int k = 0; k < steps; k++) {
            double a = k * 2 * Math.PI / steps;
            int x = (int) Math.floor(cx + Math.cos(a) * r);
            int y = (int) Math.floor(cy + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }
}
