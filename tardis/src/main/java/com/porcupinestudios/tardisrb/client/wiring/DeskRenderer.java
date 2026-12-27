package com.porcupinestudios.tardisrb.client.wiring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.tardisrb.wiring.Control;
import com.porcupinestudios.tardisrb.wiring.DeskBlock;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity;
import com.porcupinestudios.tardisrb.wiring.DeskBlockEntity.Fitted;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The controls fitted on a console, each on its own plate, and the labels a player wrote. The console itself is a block model. */
public final class DeskRenderer implements BlockEntityRenderer<DeskBlockEntity> {
    private static final double TEXT = 7;
    private static final int INK = 0xFFEFE6D6;
    private static final int DARK = 0xFF34303A;
    /** The strip at the foot of a control where its name is, in pixels. */
    private static final double NAME = 1.3;
    /** How far the trim along the near edge reaches up the surface, in pixels. */
    private static final double TRIM = 1.7;

    /** Where levers and needles are now, on their way to where they should be. */
    private static final Map<DeskBlockEntity, double[]> MOVING = new WeakHashMap<>();
    private static long last;
    private static double step;

    private final Font font;

    public DeskRenderer(BlockEntityRendererProvider.Context c) {
        font = c.getFont();
    }

    @Override
    public void render(DeskBlockEntity be, float partial, PoseStack stack, MultiBufferSource buffers, int light,
            int overlay) {
        if (be.controls().isEmpty() && be.labels().isEmpty()) {
            return;
        }
        BlockState s = be.getBlockState();
        Vec3 o = DeskBlock.point(s, 0, DeskBlock.TOP, 0);
        Easel e = new Easel(stack, buffers, font, light, o, DeskBlock.point(s, 16, DeskBlock.TOP, 0).subtract(o),
                DeskBlock.point(s, 0, DeskBlock.TOP + 16, 0).subtract(o));
        surface(e, be, null, null);
        e.done(be.getBlockPos().closerToCenterThan(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(),
                TEXT));
    }

    /** Everything on a console but what is in the player's hand in its editor. */
    static void surface(Easel e, DeskBlockEntity be, Fitted held, DeskBlockEntity.Label lifted) {
        long now = net.minecraft.Util.getMillis();
        if (now != last) {
            step = 1 - Math.exp(-(now - last) / 45.0);
            last = now;
        }
        double[] moving = MOVING.computeIfAbsent(be, k -> still());
        for (Fitted f : be.controls()) {
            double goal = Signal.none(f.value()) ? 0 : f.value();
            double at = moving[f.line()];
            at = Double.isNaN(at) || Math.abs(goal - at) < 1e-3 ? goal : Mth.lerp(step, at, goal);
            moving[f.line()] = at;
            if (f != held) {
                draw(e, f, at);
            }
        }
        for (DeskBlockEntity.Label l : be.labels()) {
            if (l != lifted) {
                double end = be.block().shape().length() - DeskBlock.TOP;
                label(e, l, be.at(l.x(), l.y()) != null || l.y() - l.size() / 2 < -0.2 || l.y() + l.size() / 2 > end
                        - TRIM);
            }
        }
    }

    /** Writing on the console itself, or on the plate of a control or the trim it lies over. */
    static void label(Easel e, DeskBlockEntity.Label l, boolean over) {
        e.text(l.text(), l.x(), l.y(), over ? 0.72 : 0.06, 32, l.size(), WireLook.pale(WireLook.rgb(l.color())), false);
    }

    private static double[] still() {
        double[] d = new double[com.porcupinestudios.ringbearer.api.logic.LogicTuning.LINES];
        java.util.Arrays.fill(d, Double.NaN);
        return d;
    }

    static void draw(Easel e, Fitted f, double at) {
        Control c = f.control();
        double g = DeskBlock.GAP;
        double x0 = f.x() * DeskBlock.WIDE + g;
        double y0 = f.y() * DeskBlock.HIGH + g;
        double x1 = (f.x() + c.w) * DeskBlock.WIDE - g;
        double y1 = (f.y() + c.h) * DeskBlock.HIGH - g;
        double foot = y1 - NAME; // where the name starts
        double mx = (x0 + x1) / 2;
        double my = (y0 + foot) / 2;
        int rgb = WireLook.rgb(f.color());
        boolean on = Signal.on(f.value());
        boolean dead = Signal.none(f.value());
        e.box(Boxes.Skin.BACK, x0, y0, x1, y1, 0, 0.5, 0xFFFFFFFF);
        e.box(Boxes.Skin.PLAIN, x0, foot, x1, y1, 0.5, 0.65, WireLook.shade(rgb, 0.45));
        if (!c.gives) { // only what takes a value in has a label; a control's line is named, not the control
            e.text(f.name(), mx, foot + NAME / 2, 0.68, x1 - x0 - 0.3, NAME - 0.35, INK, false);
        }
        switch (c) {
            case SWITCH -> {
                e.box(Boxes.Skin.BRACKET, mx - 0.9, my - 0.75, mx + 0.9, my + 1.35, 0.5, 0.9, -1);
                e.box(Boxes.Skin.PLAIN, mx - 0.35, my - 0.3, mx + 0.35, my + 0.9, 0.9, 0.95, DARK);
                e.tilted(mx, my + 0.3, 0.8, 35 - 70 * Mth.clamp(at, 0, 1), () -> {
                    e.box(Boxes.Skin.CASE, -0.25, -0.25, 0.25, 0.25, 0, 1.5, 0xFFE8E0D4);
                    e.box(Boxes.Skin.KNOB, -0.4, -0.4, 0.4, 0.4, 1.3, 2.1, rgb);
                });
                e.box(Boxes.Skin.PLAIN, mx - 0.35, y0 + 0.2, mx + 0.35, y0 + 0.75, 0.5, 0.85,
                        on ? WireLook.pale(rgb) : WireLook.shade(rgb, 0.35), on);
            }
            case BUTTON -> {
                double h = 1.6 - 0.75 * Mth.clamp(at, 0, 1);
                e.box(Boxes.Skin.BRACKET, mx - 1.3, my - 1.3, mx + 1.3, my + 1.3, 0.5, 0.95, -1);
                e.round(Boxes.Skin.KNOB, mx, my, 1.05, 0.95, h, 0, on ? WireLook.pale(rgb) : rgb, on);
            }
            case LEVER -> {
                double h = c.h * DeskBlock.HIGH;
                double top = f.y() * DeskBlock.HIGH + 0.12 * h;
                double low = f.y() * DeskBlock.HIGH + 0.88 * h;
                e.box(Boxes.Skin.PLAIN, mx - 0.3, top - 0.4, mx + 0.3, low - 0.1, 0.5, 0.55, DARK);
                for (int i = 0; i <= 15; i++) {
                    double y = low + (top - low) * i / 15;
                    double w = i % 5 == 0 ? 0.55 : 0.3;
                    boolean lit = !dead && i <= Math.round(at) && i > 0;
                    for (int side = -1; side <= 1; side += 2) {
                        double x = mx + side * 0.95;
                        e.box(Boxes.Skin.PLAIN, x - w / 2, y - 0.1, x + w / 2, y + 0.1, 0.5, 0.6,
                                lit ? WireLook.pale(rgb) : 0xFFA79E93, lit);
                    }
                }
                double y = Math.min(low + (top - low) * at / 15, foot - 0.45);
                e.box(Boxes.Skin.CASE, mx - 0.25, y - 0.25, mx + 0.25, y + 0.25, 0.5, 2.2, 0xFFE8E0D4);
                e.box(Boxes.Skin.KNOB, mx - 1.1, y - 0.4, mx + 1.1, y + 0.4, 2, 2.8, rgb);
            }
            case DIAL, GAUGE -> dial(e, c, mx, my, rgb, at, dead, x0, x1, y0, foot, f.value());
            case DRUM -> {
                long v = dead ? 0 : (long) f.value();
                String digits = String.format("%0" + Control.DIGITS + "d", Math.abs(v));
                double w = c.w * DeskBlock.WIDE / (Control.DIGITS + 1);
                double left = f.x() * DeskBlock.WIDE;
                for (int i = 0; i <= Control.DIGITS; i++) {
                    double a = Math.max(x0 + 0.15, left + i * w + 0.12);
                    double b = Math.min(x1 - 0.15, left + (i + 1) * w - 0.12);
                    double m = (a + b) / 2;
                    e.box(Boxes.Skin.PLAIN, a, y0 + 0.35, b, foot - 0.25, 0.5, 0.9, i == 0 ? 0xFF8A8078 : 0xFFD8D0C0);
                    e.box(Boxes.Skin.PLAIN, a, y0 + 0.95, b, foot - 0.85, 0.9, 1.25, i == 0 ? 0xFF9C9288 : 0xFFF2ECDE);
                    e.text(i == 0 ? v < 0 ? "-" : "+" : digits.substring(i - 1, i), m, (y0 + foot) / 2, 1.28, b - a - 0.4,
                            1.7, 0xFF2A2430, false);
                }
                e.box(Boxes.Skin.CASE, x0, y0, x1, y0 + 0.3, 0.5, 1.1, 0xFFC79A66);
                e.box(Boxes.Skin.CASE, x0, foot - 0.2, x1, foot, 0.5, 1.1, 0xFFC79A66);
            }
            case LAMP -> {
                e.box(Boxes.Skin.BRACKET, mx - 1.3, my - 1.3, mx + 1.3, my + 1.3, 0.5, 0.95, -1);
                e.round(Boxes.Skin.GLASS, mx, my, 1.1, 0.95, 1.5, 0, on ? WireLook.pale(rgb)
                        : WireLook.shade(rgb, dead ? 0.25 : 0.4), on);
                e.round(Boxes.Skin.GLASS, mx, my, 0.7, 1.5, 1.85, 0, on ? 0xFFFFFFFF
                        : WireLook.shade(rgb, dead ? 0.3 : 0.5), on);
            }
            case READOUT -> {
                e.box(Boxes.Skin.CASE, x0, y0, x1, foot - 0.1, 0.5, 0.9, 0xFFC79A66);
                e.box(Boxes.Skin.PLAIN, x0 + 0.4, y0 + 0.4, x1 - 0.4, foot - 0.5, 0.9, 0.95, 0xFF17131C);
                e.text(dead ? "- - -" : f.control().kind.show(f.value()), mx, my, 0.98, x1 - x0 - 1.6, 1.9,
                        dead ? 0xFF6A6472 : WireLook.pale(rgb), true);
            }
        }
    }

    /** A round scale from 0 to 15 over three quarters of a turn, with a knob to turn or a needle to read. */
    private static void dial(Easel e, Control c, double mx, double my, int rgb, double at, boolean dead, double x0,
            double x1, double y0, double foot, double value) {
        boolean knob = c == Control.DIAL;
        double r = (foot - y0) / 2 - 0.15;
        e.round(knob ? Boxes.Skin.CASE : Boxes.Skin.PLAIN, mx, my, r * 1.12, 0.5, 0.8, 0, knob ? 0xFF8E7252 : 0xFFE9E1CF,
                false);
        for (int i = 0; i <= 15; i++) {
            boolean lit = !dead && i <= Math.round(at) && i > 0;
            int n = i;
            e.turned(mx, my, -135 + 18 * i, () -> e.box(Boxes.Skin.PLAIN, -0.09, -r * 1.12, 0.09, -r * (n % 5 == 0 ? 0.8
                    : 0.94), 0.8, 0.95, lit && knob ? WireLook.pale(rgb) : knob ? 0xFF4A4038 : n > 12 ? 0xFFC03A2C
                    : 0xFF3A342E, lit && knob));
        }
        if (knob) {
            e.round(Boxes.Skin.KNOB, mx, my, r * 0.62, 0.8, 2, -135 + 18 * at, rgb, false);
            e.turned(mx, my, -135 + 18 * at, () -> e.box(Boxes.Skin.PLAIN, -0.14, -r * 0.62, 0.14, -0.1, 2, 2.2, 0xFFF6F0E2));
            e.text("-", x0 + 0.7, my, 0.55, 0.9, 1.6, INK, false);
            e.text("+", x1 - 0.7, my, 0.55, 0.9, 1.6, INK, false);
        } else {
            e.turned(mx, my, -135 + 18 * at, () -> e.box(Boxes.Skin.PLAIN, -0.11, -r * 0.85, 0.11, 0.3, 1, 1.15,
                    dead ? 0xFF8A8480 : 0xFFC03A2C));
            e.box(Boxes.Skin.BRACKET, mx - 0.3, my - 0.3, mx + 0.3, my + 0.3, 0.8, 1.35, -1);
            e.text(dead ? "-" : c.kind.show(value), mx, my + r * 0.62, 0.86, 1.4, 1, 0xFF3A342E, false);
        }
    }
}
