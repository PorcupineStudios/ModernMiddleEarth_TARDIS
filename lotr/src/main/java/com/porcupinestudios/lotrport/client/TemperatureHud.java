package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.survival.BodyTemperature;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The body temperature on screen (survival/BodyTemperature): a thermometer left of the hotbar (the core from 31 to
 * 41 C, blue through white to red, with an arrow while the felt temperature is outside the comfort band), frost
 * creeping in at the screen's edges as the body cools, and a red heat haze as it overheats.
 */
public final class TemperatureHud {
    private static BodyTemperature.Sync last;
    private static long heard;

    private TemperatureHud() {}

    static void init() {
        BodyTemperature.clientHandler = s -> {
            last = s;
            heard = System.currentTimeMillis();
        };
    }

    static void layers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, LotrPort.id("body_temperature"), TemperatureHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        BodyTemperature.Sync s = last;
        if (s == null || mc.options.hideGui || mc.player == null || mc.player.isCreative() || mc.player.isSpectator()
                || System.currentTimeMillis() - heard > 4000) {
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        // edges: frost as the body cools, heat haze as it overheats
        float cold = Mth.clamp((36.2f - s.core()) / 4f, 0, 1);
        float hot = Mth.clamp((s.core() - 37.9f) / 3f, 0, 1);
        if (cold > 0.01f) {
            edges(g, w, h, (int) (cold * 150), 0xD8E8FF);
        }
        if (hot > 0.01f) {
            edges(g, w, h, (int) (hot * 110), 0xFF5020);
        }
        // the thermometer
        int x = w / 2 - 91 - 12;
        int y = h - 22;
        g.fill(x - 1, y - 1, x + 6, y + 21, 0xA0000000);
        float k = Mth.clamp((s.core() - 31) / 10f, 0, 1);
        int fill = Math.round(20 * k);
        g.fill(x, y + 20 - fill, x + 5, y + 20, 0xFF000000 | colour(s.core()));
        g.fill(x, y + 20 - Math.round(20 * 0.6f), x + 5, y + 20 - Math.round(20 * 0.6f) + 1, 0x80FFFFFF); // 37 C
        String arrow = s.felt() < s.low() ? "▼" : s.felt() > s.high() ? "▲" : "";
        if (!arrow.isEmpty()) {
            g.drawString(mc.font, arrow, x - 1, y - 10, s.felt() < s.low() ? 0xFF9CC8FF : 0xFFFF9050, true);
        }
        if (s.wet() > 0.2f) {
            g.fill(x + 6, y + 20 - Math.round(20 * s.wet()), x + 8, y + 20, 0xC04080FF);
        }
    }

    private static int colour(float core) {
        if (core < 37) {
            float t = Mth.clamp((37 - core) / 5f, 0, 1);
            return lerp(0xF0F0F0, 0x3070FF, t);
        }
        float t = Mth.clamp((core - 37) / 3.5f, 0, 1);
        return lerp(0xF0F0F0, 0xFF3010, t);
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int gr = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | gr << 8 | bl;
    }

    private static void edges(GuiGraphics g, int w, int h, int alpha, int rgb) {
        int band = Math.max(8, h / 6);
        int c = Math.min(255, alpha) << 24 | rgb;
        int clear = rgb;
        g.fillGradient(0, 0, w, band, c, clear);
        g.fillGradient(0, h - band, w, h, clear, c);
        // sides: a few columns fading in
        for (int i = 0; i < band; i += 2) {
            int a = (int) (Math.min(255, alpha) * (1 - i / (float) band));
            g.fill(i, 0, i + 2, h, a << 24 | rgb);
            g.fill(w - i - 2, 0, w - i, h, a << 24 | rgb);
        }
    }
}
