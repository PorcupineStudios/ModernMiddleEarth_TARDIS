package com.porcupinestudios.tardisrb.client.time;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;

/**
 * The look shared by every time screen and HUD (redesigned 2026-12-02 from the 1.7.10 ones: the same gold for the
 * playhead, violet for trips, red for markers, now on quiet dark panels with rounded corners, segmented meters and
 * drawn icons). Shapes are drawn with {@link RenderType#gui()} quads so they stay in order with the screen's fills.
 */
public final class TimeUi {
    // ------------------------------------------------------------------ palette
    public static final int PANEL = 0xEA0F1218;
    public static final int PANEL_SOFT = 0xD00B0E13;
    public static final int RAISED = 0xFF1A1F29;
    public static final int RAISED_HOVER = 0xFF232A37;
    public static final int EDGE = 0xFF2C3444;
    public static final int EDGE_SOFT = 0xFF222936;
    public static final int SHINE = 0x22FFFFFF;
    public static final int TEXT = 0xFFE9ECF2;
    public static final int DIM = 0xFF8E98AA;
    public static final int FAINT = 0xFF586174;
    /** The playhead and the moment (the 1.7.10 readout's gold). */
    public static final int GOLD = 0xFFE8C860;
    public static final int GOLD_DEEP = 0xFFA8873A;
    /** Trips through time (the 1.7.10 timeline's violet). */
    public static final int VIOLET = 0xFFB98CFF;
    /** Markers (the 1.7.10 timeline's red). */
    public static final int MARK = 0xFFFF7A7A;
    /** Time energy. */
    public static final int CYAN = 0xFF5FD4F4;
    /** The paradox stages: steady, unease, fraying, unravelling, collapse coming, collapse. */
    public static final int[] STAGE = {0xFF6FD08C, 0xFFD9CF62, 0xFFF0A050, 0xFFF06464, 0xFFC070FF, 0xFFFFFFFF};
    /** Players' rows on the timeline. */
    public static final int[] PLAYERS = {0xFF4FC3F7, 0xFFFFB74D, 0xFF81C784, 0xFFE57373, 0xFFBA68C8, 0xFFFFF176,
        0xFF4DB6AC, 0xFFF06292};

    private TimeUi() {}

    public static int alpha(int argb, float a) {
        int base = argb >>> 24;
        return (Math.round(base * Math.max(0, Math.min(1, a))) << 24) | (argb & 0xFFFFFF);
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int ra = a >> 16 & 255;
        int ga = a >> 8 & 255;
        int ba = a & 255;
        int aa = a >>> 24;
        int r = Math.round(ra + ((b >> 16 & 255) - ra) * t);
        int g = Math.round(ga + ((b >> 8 & 255) - ga) * t);
        int bl = Math.round(ba + ((b & 255) - ba) * t);
        int al = Math.round(aa + ((b >>> 24) - aa) * t);
        return al << 24 | r << 16 | g << 8 | bl;
    }

    // ------------------------------------------------------------------ panels and bars

    /** How far each row of a rounded corner is cut in, by radius (0-3). */
    private static final int[][] CUTS = {{}, {1}, {2, 1}, {3, 1, 1}};

    /** A rectangle with rounded corners of radius {@code r} (0-3 pixels). */
    public static void round(GuiGraphics g, int x0, int y0, int x1, int y1, int r, int color) {
        r = Math.max(0, Math.min(3, Math.min(r, Math.min((x1 - x0) / 2, (y1 - y0) / 2))));
        g.fill(x0, y0 + r, x1, y1 - r, color);
        for (int i = 0; i < r; i++) {
            int cut = CUTS[r][i];
            g.fill(x0 + cut, y0 + i, x1 - cut, y0 + i + 1, color);
            g.fill(x0 + cut, y1 - i - 1, x1 - cut, y1 - i, color);
        }
    }

    /** The standard panel: dark, rounded, a thin edge and a faint shine along the top. */
    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1) {
        panel(g, x0, y0, x1, y1, PANEL, EDGE);
    }

    /** A panel in other colours: a rounded fill and a one-pixel edge round it (outside the box). */
    public static void panel(GuiGraphics g, int x0, int y0, int x1, int y1, int fill, int edge) {
        g.fill(x0 + 1, y0 - 1, x1 - 1, y0, edge);
        g.fill(x0 + 1, y1, x1 - 1, y1 + 1, edge);
        g.fill(x0 - 1, y0 + 1, x0, y1 - 1, edge);
        g.fill(x1, y0 + 1, x1 + 1, y1 - 1, edge);
        g.fill(x0, y0, x0 + 1, y0 + 1, edge);
        g.fill(x1 - 1, y0, x1, y0 + 1, edge);
        g.fill(x0, y1 - 1, x0 + 1, y1, edge);
        g.fill(x1 - 1, y1 - 1, x1, y1, edge);
        round(g, x0, y0, x1, y1, 1, fill);
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, SHINE);
    }

    /** A lighter box inside a panel (a field, a card). */
    public static void card(GuiGraphics g, int x0, int y0, int x1, int y1, boolean hover) {
        round(g, x0, y0, x1, y1, 2, hover ? RAISED_HOVER : RAISED);
        g.fill(x0 + 2, y0, x1 - 2, y0 + 1, SHINE);
    }

    /** A thin progress bar: a dark track and a fill. */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, float frac, int color) {
        round(g, x, y, x + w, y + h, 1, 0xFF0A0C10);
        int f = Math.round(w * Math.max(0, Math.min(1, frac)));
        if (f > 0) {
            round(g, x, y, x + f, y + h, 1, color);
            g.fill(x + 1, y, x + f - 1, y + 1, 0x30FFFFFF);
        }
    }

    /** A small coloured label in a rounded pill; gives its width. */
    public static int pill(GuiGraphics g, Font font, int x, int y, Component text, int fg, int bg) {
        int w = font.width(text) + 8;
        round(g, x, y, x + w, y + 11, 2, bg);
        g.drawString(font, text, x + 4, y + 2, fg, false);
        return w;
    }

    /** A thin rule. */
    public static void rule(GuiGraphics g, int x0, int x1, int y) {
        g.fill(x0, y, x1, y + 1, EDGE_SOFT);
    }

    // ------------------------------------------------------------------ shapes (gui quads)

    private static VertexConsumer buf(GuiGraphics g) {
        return g.bufferSource().getBuffer(RenderType.gui());
    }

    /** A quad in any winding (turned to the GUI's so it is never culled). */
    public static void quad(GuiGraphics g, float ax, float ay, float bx, float by, float cx, float cy, float dx,
            float dy, int color) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer v = buf(g);
        float area = (ax * by - bx * ay) + (bx * cy - cx * by) + (cx * dy - dx * cy) + (dx * ay - ax * dy);
        if (area > 0) {
            v.addVertex(m, dx, dy, 0).setColor(color);
            v.addVertex(m, cx, cy, 0).setColor(color);
            v.addVertex(m, bx, by, 0).setColor(color);
            v.addVertex(m, ax, ay, 0).setColor(color);
        } else {
            v.addVertex(m, ax, ay, 0).setColor(color);
            v.addVertex(m, bx, by, 0).setColor(color);
            v.addVertex(m, cx, cy, 0).setColor(color);
            v.addVertex(m, dx, dy, 0).setColor(color);
        }
    }

    public static void triangle(GuiGraphics g, float ax, float ay, float bx, float by, float cx, float cy,
            int color) {
        quad(g, ax, ay, bx, by, cx, cy, cx, cy, color);
    }

    /** A line {@code w} wide. */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float w, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-3) {
            return;
        }
        float nx = -dy / len * w / 2;
        float ny = dx / len * w / 2;
        quad(g, x0 + nx, y0 + ny, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x0 - nx, y0 - ny, color);
    }

    /**
     * A ring from {@code r0} to {@code r1} between two angles (radians, 0 = up, clockwise), in {@code steps} pieces
     * per full turn. {@code r0 = 0} gives a pie slice; a full turn and {@code r0 = 0}, a disc.
     */
    public static void arc(GuiGraphics g, float cx, float cy, float r0, float r1, double a0, double a1, int color) {
        int steps = Math.max(2, (int) Math.ceil(Math.abs(a1 - a0) / (Math.PI * 2) * 96));
        for (int i = 0; i < steps; i++) {
            double s = a0 + (a1 - a0) * i / steps;
            double e = a0 + (a1 - a0) * (i + 1) / steps;
            float sx = (float) Math.sin(s);
            float sy = (float) -Math.cos(s);
            float ex = (float) Math.sin(e);
            float ey = (float) -Math.cos(e);
            quad(g, cx + sx * r0, cy + sy * r0, cx + sx * r1, cy + sy * r1, cx + ex * r1, cy + ey * r1,
                    cx + ex * r0, cy + ey * r0, color);
        }
    }

    /** A full ring shading from {@code inner} at {@code r0} to {@code outer} at {@code r1} (a soft vignette). */
    public static void glow(GuiGraphics g, float cx, float cy, float r0, float r1, int inner, int outer) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer v = buf(g);
        int steps = 96;
        for (int i = 0; i < steps; i++) {
            double s = Math.PI * 2 * i / steps;
            double e = Math.PI * 2 * (i + 1) / steps;
            float sx = (float) Math.sin(s);
            float sy = (float) -Math.cos(s);
            float ex = (float) Math.sin(e);
            float ey = (float) -Math.cos(e);
            float[] x = {cx + sx * r0, cx + ex * r0, cx + ex * r1, cx + sx * r1};
            float[] y = {cy + sy * r0, cy + ey * r0, cy + ey * r1, cy + sy * r1};
            int[] c = {inner, inner, outer, outer};
            float area = 0;
            for (int k = 0; k < 4; k++) {
                area += x[k] * y[(k + 1) % 4] - x[(k + 1) % 4] * y[k];
            }
            for (int k = 0; k < 4; k++) {
                int j = area > 0 ? 3 - k : k; // the GUI's winding, as quad() turns it
                v.addVertex(m, x[j], y[j], 0).setColor(c[j]);
            }
        }
    }

    public static void disc(GuiGraphics g, float cx, float cy, float r, int color) {
        arc(g, cx, cy, 0, r, 0, Math.PI * 2, color);
    }

    /** A ring whose colour runs from {@code c0} at {@code a0} to {@code c1} at {@code a1}. */
    public static void arcFade(GuiGraphics g, float cx, float cy, float r0, float r1, double a0, double a1, int c0,
            int c1) {
        int steps = Math.max(2, (int) Math.ceil(Math.abs(a1 - a0) / (Math.PI * 2) * 96));
        for (int i = 0; i < steps; i++) {
            double s = a0 + (a1 - a0) * i / steps;
            double e = a0 + (a1 - a0) * (i + 1) / steps;
            int c = mix(c0, c1, (i + 0.5F) / steps);
            float sx = (float) Math.sin(s);
            float sy = (float) -Math.cos(s);
            float ex = (float) Math.sin(e);
            float ey = (float) -Math.cos(e);
            quad(g, cx + sx * r0, cy + sy * r0, cx + sx * r1, cy + sy * r1, cx + ex * r1, cy + ey * r1,
                    cx + ex * r0, cy + ey * r0, c);
        }
    }

    // ------------------------------------------------------------------ icons (drawn, about 7x7)

    /** Play (dir 1) or rewind-play (dir -1): one triangle. */
    public static void iconPlay(GuiGraphics g, int x, int y, int dir, int color) {
        if (dir > 0) {
            triangle(g, x + 1, y, x + 1, y + 8, x + 7, y + 4, color);
        } else {
            triangle(g, x + 6, y, x + 6, y + 8, x, y + 4, color);
        }
    }

    /** Fast-forward (dir 1) or rewind (dir -1): two triangles. */
    public static void iconFast(GuiGraphics g, int x, int y, int dir, int color) {
        if (dir > 0) {
            triangle(g, x, y, x, y + 8, x + 4.5F, y + 4, color);
            triangle(g, x + 4.5F, y, x + 4.5F, y + 8, x + 9, y + 4, color);
        } else {
            triangle(g, x + 9, y, x + 9, y + 8, x + 4.5F, y + 4, color);
            triangle(g, x + 4.5F, y, x + 4.5F, y + 8, x, y + 4, color);
        }
    }

    public static void iconPause(GuiGraphics g, int x, int y, int color) {
        g.fill(x + 1, y, x + 3, y + 8, color);
        g.fill(x + 5, y, x + 7, y + 8, color);
    }

    /** An hourglass. */
    public static void iconHourglass(GuiGraphics g, int x, int y, int color) {
        g.fill(x, y, x + 7, y + 1, color);
        g.fill(x, y + 8, x + 7, y + 9, color);
        triangle(g, x + 1, y + 1, x + 6, y + 1, x + 3.5F, y + 4.5F, color);
        triangle(g, x + 3.5F, y + 4.5F, x + 6, y + 8, x + 1, y + 8, alpha(color, 0.55F));
    }

    /** A map pin, its point at ({@code x}, {@code y}). */
    public static void iconPin(GuiGraphics g, float x, float y, int color) {
        disc(g, x, y - 6, 3, color);
        triangle(g, x - 2.2F, y - 4.5F, x + 2.2F, y - 4.5F, x, y, color);
        disc(g, x, y - 6, 1.1F, 0xFF101318);
    }

    // ------------------------------------------------------------------ text

    /** Text cut to a width with an ellipsis. */
    public static String fit(Font font, String s, int w) {
        if (font.width(s) <= w) {
            return s;
        }
        String dots = "…";
        return font.plainSubstrByWidth(s, Math.max(0, w - font.width(dots))) + dots;
    }

    /** Draws a line of text scaled (labels in small caps size: 0.75). */
    public static void small(GuiGraphics g, Font font, String s, float x, float y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75F, 0.75F, 1);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    public static int smallWidth(Font font, String s) {
        return (int) Math.ceil(font.width(s) * 0.75F);
    }
}
