package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.porcupinestudios.tardisrb.creature.teselecta.Part;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaNet;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * What the systems panel shows: hull, power and shape on the left, its keys on the right. The record of whatever was
 * last scanned shows at every station. Also the tiles that close over a view ({@link #frame}).
 */
final class VisorHud {
    private static final int GLOW = 0xFF45E8D2;
    private static final int DIM = 0xD045E8D2;
    private static final int AMBER = 0xFFFFB347;
    private static final int RED = 0xFFFF5A4A;
    private static final int PANEL = 0xA00B1618;
    private static final int READ_TICKS = 260;

    private static List<Component> record = List.of();
    private static int recordAge = READ_TICKS;

    private VisorHud() {}

    static void show(TeselectaNet.Readout r) {
        record = r.lines();
        recordAge = 0;
    }

    static void tick() {
        recordAge++;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        TeselectaNet.Dials d = BridgeView.dials();
        if (d == null || mc.options.hideGui) {
            return;
        }
        Font f = mc.font;
        readout(g, f);
        if (!BridgeView.at(Part.SYSTEMS)) {
            return;
        }
        int x = 22;
        int y = g.guiHeight() / 2 - 34;
        backing(g, x, y, 84, 64);
        g.drawString(f, Component.translatable("teselecta.visor.title"), x, y, GLOW, false);
        gauge(g, f, x, y + 14, Component.translatable("teselecta.visor.hull"), d.hull(), d.hull() < 0.4F ? RED : GLOW);
        gauge(g, f, x, y + 34, Component.translatable("teselecta.visor.power"), d.power(),
                d.power() < 0.15F ? RED : AMBER);
        g.drawString(f, Component.translatable("teselecta.visor.shape", d.shape().getString().isEmpty()
                ? Component.translatable("teselecta.visor.own_form") : d.shape()), x, y + 56, GLOW, false);
        if (BridgeView.commands(Part.SYSTEMS)) {
            keys(g, f);
        }
    }

    /** Dark tiles round the edge, a few of them turning, thicker in the corners so the view is eye-shaped. */
    static void frame(GuiGraphics g, float age, float shut, boolean fromOpen) {
        int s = 10;
        int w = g.guiWidth();
        int h = g.guiHeight();
        for (int cx = 0; cx * s < w; cx++) {
            for (int cy = 0; cy * s < h; cy++) {
                float dx = (cx * s + s / 2F) / w * 2 - 1;
                float dy = (cy * s + s / 2F) / h * 2 - 1;
                // a rounded box's edge, brought in while the visor opens
                float d = (float) Math.pow(Math.pow(Math.abs(dx), 5) + Math.pow(Math.abs(dy), 5), 0.2);
                float n = TileFlip.noise(cx, cy, 9);
                float edge = d + n * 0.05F + shut * 1.1F - (fromOpen ? 0.2F * (1 - Math.min(1, shut)) : 0);
                if (edge < 0.97F) {
                    continue;
                }
                float turn = Mth.sin(age * 0.03F + n * 40);
                float show = Mth.clamp((edge - 0.97F) * 14, 0, 1) * (turn > 0.96F ? 0.45F : 1);
                int shade = 14 + (int) (n * 16);
                int inset = show < 0.7F ? 2 : 0;
                int x = cx * s + inset;
                int y = cy * s + inset;
                int x2 = cx * s + s - 1 - inset;
                int y2 = cy * s + s - 1 - inset;
                int a = (int) (show * 235) << 24;
                g.fill(x, y, x2, y2, a | shade << 16 | shade + 6 << 8 | shade + 8);
                g.fill(x, y, x2, y + 1, a / 2 & 0xFF000000 | 0x4A5E60);
            }
        }
    }

    private static void gauge(GuiGraphics g, Font f, int x, int y, Component name, float share, int colour) {
        g.drawString(f, name, x, y, colour, false);
        Component pc = Component.literal(Math.round(share * 100) + "%");
        g.drawString(f, pc, x + 83 - f.width(pc), y, colour, false);
        int cells = 14;
        for (int i = 0; i < cells; i++) {
            boolean on = i < Math.ceil(share * cells - 0.001);
            g.fill(x + i * 6, y + 10, x + i * 6 + 5, y + 14, on ? colour : 0x502A4144);
        }
    }

    private static void keys(GuiGraphics g, Font f) {
        int y = g.guiHeight() / 2 - 34;
        int wide = 0;
        for (KeyMapping k : TeselectaClient.KEYS) {
            wide = Math.max(wide, f.width(label(k)));
        }
        backing(g, g.guiWidth() - 22 - wide, y, wide, TeselectaClient.KEYS.size() * 11 - 3);
        for (KeyMapping k : TeselectaClient.KEYS) {
            Component c = label(k);
            g.drawString(f, c, g.guiWidth() - 22 - f.width(c), y, DIM, false);
            y += 11;
        }
    }

    private static Component label(KeyMapping k) {
        return Component.translatable("teselecta.visor.key", k.getTranslatedKeyMessage(),
                Component.translatable(k.getName()));
    }

    /** Dark glass behind writing, so it reads against a bright sky. */
    private static void backing(GuiGraphics g, int x, int y, int width, int height) {
        g.fill(x - 5, y - 4, x + width + 5, y + height + 4, PANEL);
    }

    private static void readout(GuiGraphics g, Font f) {
        if (record.isEmpty() || recordAge > READ_TICKS) {
            return;
        }
        int width = 0;
        List<FormattedCharSequence> lines = record.stream().flatMap(c -> f.split(c, 190).stream()).toList();
        for (FormattedCharSequence l : lines) {
            width = Math.max(width, f.width(l));
        }
        int x = (g.guiWidth() - width) / 2;
        int y = 20;
        int shown = Math.min(lines.size(), 1 + recordAge / 3); // read out line by line
        g.fill(x - 6, y - 5, x + width + 6, y + lines.size() * 10 + 3, PANEL);
        g.fill(x - 6, y - 5, x + width + 6, y - 4, GLOW);
        for (int i = 0; i < shown; i++) {
            g.drawString(f, lines.get(i), x, y + i * 10, 0xFFD6F5F0, false);
        }
    }
}
