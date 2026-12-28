package com.porcupinestudios.tardisrb.client.wiring;

import com.porcupinestudios.ringbearer.api.logic.PartType;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;

/**
 * How each kind of strand looks, the same in the world, on the panel and on the breadboard screen: on/off is dark with
 * coloured pixels that light up, a level is one plain colour, a number is bright all along with paler pixels.
 */
public final class WireLook {
    /** Colours for new wires on a board, easily told apart first. */
    static final int[] ORDER = {1, 3, 5, 4, 2, 14, 9, 10, 6, 0, 11, 13};
    static final int DARK = 0xFF2B282F;
    private static final int WIDTH = 4;

    private WireLook() {}

    /** A dye's colour as a cable, opaque. */
    public static int rgb(int dye) {
        return switch (DyeColor.byId(dye)) {
            case BLACK -> 0xFF4A4650;
            case WHITE -> 0xFFECE8E0;
            default -> 0xFF000000 | DyeColor.byId(dye).getTextureDiffuseColor();
        };
    }

    static int shade(int rgb, double by) {
        return FastColor.ARGB32.color(FastColor.ARGB32.alpha(rgb), Mth.clamp((int) (FastColor.ARGB32.red(rgb) * by), 0, 255),
                Mth.clamp((int) (FastColor.ARGB32.green(rgb) * by), 0, 255),
                Mth.clamp((int) (FastColor.ARGB32.blue(rgb) * by), 0, 255));
    }

    static int pale(int rgb) {
        return FastColor.ARGB32.lerp(0.45F, rgb, 0xFFFFFFFF);
    }

    /** The colour of the run of pixels number {@code run} along a strand (runs are 2 pixels; numbers alternate). */
    static int run(int dye, Signal kind, int run, boolean lit) {
        int c = rgb(dye);
        boolean odd = (run & 1) == 1;
        return switch (kind) {
            case SWITCH -> odd ? lit ? pale(c) : shade(c, 0.42) : DARK;
            case NUMBER -> odd ? pale(c) : c;
            default -> c;
        };
    }

    static void shadow(GuiGraphics g, double[] a, double[] b) {
        rect(g, a, b, WIDTH / 2, 2, 0x55000000);
    }

    static void glow(GuiGraphics g, double[] a, double[] b, int color) {
        rect(g, a, b, WIDTH / 2 + 1, 0, color);
    }

    private static void rect(GuiGraphics g, double[] a, double[] b, int half, int off, int color) {
        int x0 = (int) Math.min(a[0], b[0]) - half + off;
        int y0 = (int) Math.min(a[1], b[1]) - half + off;
        int x1 = (int) Math.max(a[0], b[0]) + half + off;
        int y1 = (int) Math.max(a[1], b[1]) + half + off;
        g.fill(x0, y0, x1, y1, color);
    }

    /** One straight stretch on the screen: a square cable seen from above, lit from the top left. */
    static void flat(GuiGraphics g, double[] a, double[] b, int dye, Signal kind, double value, double along,
            boolean faint) {
        int h = WIDTH / 2;
        boolean across = Math.abs(a[0] - b[0]) >= Math.abs(a[1] - b[1]);
        int alpha = faint ? 0x90 : 0xFF;
        boolean lit = kind == Signal.SWITCH && Signal.on(value);
        boolean dead = Signal.none(value) && !faint;
        int x0 = (int) Math.min(a[0], b[0]) - h;
        int y0 = (int) Math.min(a[1], b[1]) - h;
        int x1 = (int) Math.max(a[0], b[0]) + h;
        int y1 = (int) Math.max(a[1], b[1]) + h;
        int step = kind == Signal.LEVEL ? 4096 : 4;
        int from = across ? x0 : y0;
        int to = across ? x1 : y1;
        for (int p = Math.floorDiv(from, step) * step; p < to; p += step) {
            int c = run(dye, kind, Math.floorDiv(p, step), lit);
            if (dead) {
                c = shade(c, 0.55);
            }
            c = FastColor.ARGB32.color(alpha, c);
            int s = Math.max(p, from);
            int e = Math.min(p + step, to);
            if (across) {
                g.fill(s, y0, e, y1, c);
                g.fill(s, y0, e, y0 + 1, FastColor.ARGB32.color(alpha, shade(pale(c), 1)));
                g.fill(s, y1 - 1, e, y1, FastColor.ARGB32.color(alpha, shade(c, 0.55)));
            } else {
                g.fill(x0, s, x1, e, c);
                g.fill(x0, s, x0 + 1, e, FastColor.ARGB32.color(alpha, shade(pale(c), 1)));
                g.fill(x1 - 1, s, x1, e, FastColor.ARGB32.color(alpha, shade(c, 0.55)));
            }
        }
    }

    /** The dark edge that lifts a wire going down over one it crosses. */
    static void sleeve(GuiGraphics g, double x, double y) {
        g.fill((int) x - 3, (int) y - 3, (int) x + 3, (int) y + 3, 0xFF17151A);
    }

    /** Where one output's wires part: a tied joint. */
    static void knot(GuiGraphics g, double x, double y, int dye) {
        int cx = (int) x;
        int cy = (int) y;
        g.fill(cx - 4, cy - 3, cx + 4, cy + 3, 0xFF17151A);
        g.fill(cx - 3, cy - 4, cx + 3, cy + 4, 0xFF17151A);
        g.fill(cx - 3, cy - 3, cx + 3, cy + 3, rgb(dye));
        g.fill(cx - 3, cy - 3, cx + 3, cy - 2, pale(rgb(dye)));
        g.fill(cx - 3, cy + 2, cx + 3, cy + 3, shade(rgb(dye), 0.55));
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFF17151A);
    }

    /** The brass plug at a wire's end: {@code x} is the node's edge, and it stands out to the right or the left of it. */
    static void plug(GuiGraphics g, int x, int y, boolean right, int dye) {
        int a = right ? x : x - 4;
        int b = right ? x + 4 : x;
        g.fill(a + 2, y - 2, b + 2, y + 6, 0x40000000);
        g.fill(right ? a : a - 1, y - 4, right ? b + 1 : b, y + 4, 0xFF17151A);
        g.fill(a, y - 3, b, y + 3, 0xFFC79A54);
        g.fill(a, y - 3, b, y - 2, 0xFFF0CF8C);
        g.fill(a, y + 2, b, y + 3, 0xFF7C5728);
        int band = right ? b - 1 : a;
        g.fill(band, y - 3, band + 1, y + 3, rgb(dye));
    }

    /** The colour of a node's kind; a custom node has its own. */
    static int tint(PartType t) {
        return switch (t.group()) {
            case LOGIC -> 0xFFD6A03C;
            case COMPARE -> 0xFFD2633F;
            case ROUTE -> 0xFF4FA3A5;
            case MATH -> 0xFF6E8FD8;
            case TIME -> 0xFF8DB255;
            case MEMORY -> 0xFFA875CE;
            case CUSTOM -> rgb(t.custom().color());
        };
    }
}
