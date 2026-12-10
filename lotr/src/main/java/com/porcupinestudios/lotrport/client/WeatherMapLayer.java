package com.porcupinestudios.lotrport.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.ringbearer.api.weather.WeatherNet;
import com.porcupinestudios.ringbearer.api.weather.Storm;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * The map screen's weather overlay (key V; docs/plans/weather.md, slice 2), a debug view of the simulated weather:
 * wind arrows coloured by speed (blue calm, green, yellow, red gale) on a grid that keeps its screen spacing at any
 * zoom, rain as a blue wash, Orodruin's ash as brown smoke, fog as pale grey, lows as "L" with their depth, their fronts in weather-chart colours (cold blue, warm red),
 * thunderstorms as yellow rings. The server sends the whole map's wind (every other model cell) on request, every two
 * seconds while the overlay is on.
 */
public final class WeatherMapLayer {
    private static boolean shown;
    private static WeatherNet.WindMap data;
    /** Screen pixels between arrows. */
    private static final float SPACING = 26;

    private WeatherMapLayer() {}

    public static void receive(WeatherNet.WindMap map) {
        data = map;
    }

    public static boolean shown() {
        return shown;
    }

    public static void toggle() {
        shown = !shown;
        if (shown) {
            request();
        }
    }

    public static void request() {
        PacketDistributor.sendToServer(new WeatherNet.MapRequest());
    }

    /**
     * Draws the overlay over the map window {@code x0..x1, y0..y1}, whose centre {@code cx, cy} shows map pixel
     * {@code vx, vz} at {@code scale} screen pixels a map pixel.
     */
    public static void draw(GuiGraphics g, Font font, MiddleEarthMap map, float vx, float vz, float scale, float cx,
            float cy, int x0, int y0, int x1, int y1) {
        if (!shown) {
            return;
        }
        if (data == null) {
            g.drawString(font, Component.literal("Weather: waiting for the server (Middle-earth only)"), x0 + 6, y0 + 6,
                    0xFFFFFF, true);
            return;
        }
        double bpp = map.blocksPerPixel();
        double ox = map.pixelX(0);
        double oz = map.pixelZ(0);
        // rain: a wash over each grid cell that rains
        float cellPx = (float) (data.cell() / bpp * scale);
        for (int j = 0; j < data.nz(); j++) {
            float sy = (float) (cy + ((data.z0() + j * data.cell()) / bpp + oz - vz) * scale);
            if (sy + cellPx < y0 || sy - cellPx > y1) {
                continue;
            }
            for (int i = 0; i < data.nx(); i++) {
                int k = j * data.nx() + i;
                int r = data.rain()[k] & 0xFF;
                int ash = data.ash()[k] & 0xFF;
                int fog = data.fog()[k] & 0xFF;
                if (r < 3 && ash < 5 && fog < 40) {
                    continue;
                }
                float sx = (float) (cx + ((data.x0() + i * data.cell()) / bpp + ox - vx) * scale);
                if (sx + cellPx < x0 || sx - cellPx > x1) {
                    continue;
                }
                int ax = Math.round(sx - cellPx / 2), ay = Math.round(sy - cellPx / 2);
                int bx = Math.round(sx + cellPx / 2), by = Math.round(sy + cellPx / 2);
                if (fog >= 40) { // fog: pale grey
                    g.fill(ax, ay, bx, by, Math.min(140, fog / 2) << 24 | 0xD8DCE0);
                }
                if (ash >= 5) { // Orodruin's ash: smoke brown, darker the thicker (1.0 = a heavy fall)
                    g.fill(ax, ay, bx, by, Math.min(200, 30 + ash * 2) << 24 | 0x3A2418);
                }
                if (r >= 3) {
                    g.fill(ax, ay, bx, by, Math.min(170, 40 + r * 3) << 24 | 0x2050E0);
                }
            }
        }
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        // wind arrows on a screen grid
        for (float sy = y0 + SPACING / 2; sy < y1; sy += SPACING) {
            for (float sx = x0 + SPACING / 2; sx < x1; sx += SPACING) {
                double bx = ((vx + (sx - cx) / scale) - ox) * bpp;
                double bz = ((vz + (sy - cy) / scale) - oz) * bpp;
                float[] w = wind(bx, bz);
                if (w == null) {
                    continue;
                }
                float speed = (float) Math.hypot(w[0], w[1]);
                if (speed < 0.3f) {
                    continue;
                }
                float len = Math.min(SPACING * 0.45f, 3 + speed * 0.9f);
                float dx = w[0] / speed * len;
                float dz = w[1] / speed * len;
                int c = colour(speed);
                float tx = sx + dx / 2;
                float tz = sy + dz / 2;
                line(b, m, sx - dx / 2, sy - dz / 2, tx, tz, c);
                float hx = -dx * 0.35f;
                float hz = -dz * 0.35f;
                line(b, m, tx, tz, tx + hx - hz * 0.6f, tz + hz + hx * 0.6f, c);
                line(b, m, tx, tz, tx + hx + hz * 0.6f, tz + hz - hx * 0.6f, c);
            }
        }
        // storms: fronts and rings
        for (WeatherNet.StormView v : data.storms()) {
            Storm st = v.storm();
            float sx = (float) (cx + (st.x / bpp + ox - vx) * scale);
            float sy = (float) (cy + (st.z / bpp + oz - vz) * scale);
            float rad = (float) (st.radius / bpp * scale);
            if (sx + 2 * rad < x0 || sx - 2 * rad > x1 || sy + 2 * rad < y0 || sy - 2 * rad > y1) {
                continue;
            }
            if (st.kind == Storm.THUNDERSTORM) {
                ring(b, m, sx, sy, Math.max(3, rad * 0.6f), 0xFFFFE040);
                continue;
            }
            ring(b, m, sx, sy, rad, 0x80FFFFFF);
            front(b, m, st.frontPoints(true, 9), bpp, ox, oz, vx, vz, scale, cx, cy, sx, sy, 0xFF3070FF);
            front(b, m, st.frontPoints(false, 6), bpp, ox, oz, vx, vz, scale, cx, cy, sx, sy, 0xFFFF4040);
        }
        MeshData mesh = b.build();
        if (mesh != null) {
            RenderSystem.lineWidth(2);
            BufferUploader.drawWithShader(mesh);
            RenderSystem.lineWidth(1);
        }
        for (WeatherNet.StormView v : data.storms()) {
            float sx = (float) (cx + (v.x() / bpp + ox - vx) * scale);
            float sy = (float) (cy + (v.z() / bpp + oz - vz) * scale);
            if (sx < x0 || sx > x1 || sy < y0 || sy > y1) {
                continue;
            }
            if (v.kind() == Storm.CYCLONE) {
                String t = "L " + Math.round(v.depth()) + " hPa";
                g.drawString(font, t, Math.round(sx - font.width(t) / 2f), Math.round(sy - 4), 0xFFFF6060, true);
            } else {
                g.drawString(font, "T", Math.round(sx - 2), Math.round(sy - 4), 0xFFFFE040, true);
            }
        }
        String legend = "Wind (V): blue calm, green 5, yellow 10, red 15+ m/s | blue wash: rain | brown: ash | grey: fog | L lows, fronts cold "
                + "blue, warm red | T thunderstorms";
        g.pose().pushPose();
        g.pose().translate(x0 + 4, y1 - 8, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.fill(-2, -2, font.width(legend) + 2, font.lineHeight, 0x90000000);
        g.drawString(font, legend, 0, 0, 0xFFFFFFFF, false);
        g.pose().popPose();
    }

    /** The wind (m/s east, south) at a block position, bilinear from the grid; null off it. */
    private static float[] wind(double bx, double bz) {
        double fx = (bx - data.x0()) / data.cell();
        double fz = (bz - data.z0()) / data.cell();
        if (fx < 0 || fz < 0 || fx > data.nx() - 1 || fz > data.nz() - 1) {
            return null;
        }
        int i = (int) fx;
        int j = (int) fz;
        float tx = (float) (fx - i);
        float tz = (float) (fz - j);
        return new float[] { bilinear(data.u(), i, j, tx, tz) / 100f, bilinear(data.v(), i, j, tx, tz) / 100f };
    }

    private static float bilinear(short[] f, int i, int j, float tx, float tz) {
        int nx = data.nx();
        int i1 = Math.min(i + 1, nx - 1);
        int j1 = Math.min(j + 1, data.nz() - 1);
        float a = f[j * nx + i] + (f[j * nx + i1] - f[j * nx + i]) * tx;
        float c = f[j1 * nx + i] + (f[j1 * nx + i1] - f[j1 * nx + i]) * tx;
        return a + (c - a) * tz;
    }

    private static int colour(float speed) {
        float t = Math.min(1, speed / 15);
        int r = (int) (255 * Math.clamp(t * 2 - 0.6, 0, 1));
        int gr = (int) (255 * Math.clamp(t < 0.66 ? t * 2 : (1 - t) * 3, 0, 1));
        int bl = (int) (255 * Math.clamp(1 - t * 2, 0, 1));
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    private static void line(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, int c) {
        b.addVertex(m, x0, y0, 0).setColor(c);
        b.addVertex(m, x1, y1, 0).setColor(c);
    }

    private static void ring(BufferBuilder b, Matrix4f m, float x, float y, float r, int c) {
        int n = 24;
        for (int k = 0; k < n; k++) {
            double a0 = 2 * Math.PI * k / n;
            double a1 = 2 * Math.PI * (k + 1) / n;
            line(b, m, (float) (x + Math.cos(a0) * r), (float) (y + Math.sin(a0) * r), (float) (x + Math.cos(a1) * r),
                    (float) (y + Math.sin(a1) * r), c);
        }
    }

    private static void front(BufferBuilder b, Matrix4f m, double[][] pts, double bpp, double ox, double oz, float vx,
            float vz, float scale, float cx, float cy, float sx, float sy, int c) {
        float px = sx;
        float py = sy;
        for (double[] p : pts) {
            float x = (float) (cx + (p[0] / bpp + ox - vx) * scale);
            float y = (float) (cy + (p[1] / bpp + oz - vz) * scale);
            line(b, m, px, py, x, y, c);
            px = x;
            py = y;
        }
    }
}
