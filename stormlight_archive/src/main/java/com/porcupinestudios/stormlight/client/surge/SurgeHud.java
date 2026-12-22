package com.porcupinestudios.stormlight.client.surge;

import com.porcupinestudios.stormlight.surge.SurgeNet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.PacketDistributor;

/** The Surges on the screen: which are at hand and in which mode, Soulcasting's rhythm, and a vision of the storm. */
final class SurgeHud {
    private static final int LIGHT = 0xFFBFE9FF;
    private static final int DIM = 0xFF7FA4B8;
    /** How long a vision lasts. */
    private static final long VISION_MS = 7000;

    private static SurgeNet.Rhythm rhythm;
    private static long began;
    private static final List<Integer> taps = new ArrayList<>();
    private static SurgeNet.Foresight vision;
    private static long visionAt;

    private SurgeHud() {}

    static void reset() {
        rhythm = null;
        vision = null;
    }

    static void play(SurgeNet.Rhythm p) {
        rhythm = p;
        began = System.nanoTime();
        taps.clear();
    }

    static void foresee(SurgeNet.Foresight p) {
        vision = p;
        visionAt = System.currentTimeMillis();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.5f, 0.35f));
    }

    /** Ticks since the rhythm began. */
    private static double beatTime() {
        return (System.nanoTime() - began) / 50e6;
    }

    /** A Surge key went down: if it plays the rhythm, counts it as a tap and says so. */
    static boolean tap(int slot) {
        if (rhythm == null || rhythm.slot() != slot) {
            return false;
        }
        int at = (int) Math.round(beatTime() * 10);
        taps.add(at);
        boolean hit = rhythm.beats().stream().anyMatch(b -> Math.abs(b * 10 - at) <= rhythm.window() * 10);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(
                hit ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_BLOCK_HIT, hit ? 1.4f : 0.6f, 1));
        return true;
    }

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (rhythm != null) {
            rhythm(g, mc);
        }
        if (vision != null) {
            vision(g, mc);
        }
        if (mc.options.hideGui || mc.player.isSpectator()) {
            return;
        }
        int y = g.guiHeight() - 12 * ClientSurges.loadout.size() - 42; // clear of the hotbar, the food and the Stormlight bar
        for (int i = 0; i < ClientSurges.loadout.size() && i < SurgeKeys.SURGE.length; i++) {
            ClientSurges.Held h = ClientSurges.loadout.get(i);
            Component line = Component.translatable("surge.stormlight_archive.hud",
                    SurgeKeys.SURGE[i].getTranslatedKeyMessage(),
                    Component.translatable("surge.stormlight_archive." + h.surge().key),
                    Component.translatable("surge.stormlight_archive.mode." + h.mode()));
            g.drawString(mc.font, line, g.guiWidth() - mc.font.width(line) - 6, y + 12 * i, i == 0 ? LIGHT : DIM);
        }
    }

    /** The beats run in from the right to a mark at the middle. */
    private static void rhythm(GuiGraphics g, Minecraft mc) {
        double t = beatTime();
        List<Integer> beats = rhythm.beats();
        if (t > beats.get(beats.size() - 1) + rhythm.window() + 4) {
            PacketDistributor.sendToServer(new SurgeNet.Taps(rhythm.session(), List.copyOf(taps)));
            rhythm = null;
            return;
        }
        int cx = g.guiWidth() / 2;
        int y = g.guiHeight() / 2 + 40;
        double px = 3; // GUI pixels a tick
        int w = (int) Math.max(1, rhythm.window() * px);
        g.fill(cx - 100, y - 9, cx + 100, y + 9, 0x80101820);
        g.fill(cx - w, y - 9, cx + w, y + 9, 0x504FC3F7);
        g.fill(cx, y - 11, cx + 1, y + 11, 0xFFFFFFFF);
        for (int b : beats) {
            int x = (int) Math.round(cx + (b - t) * px);
            if (x > cx - 98 && x < cx + 98) {
                boolean played = taps.stream().anyMatch(a -> Math.abs(b * 10 - a) <= rhythm.window() * 10);
                g.fill(x - 2, y - 6, x + 2, y + 6, played ? 0xFFFFFFFF : LIGHT);
            }
        }
        g.drawCenteredString(mc.font, Component.translatable("surge.stormlight_archive.rhythm",
                SurgeKeys.SURGE[Math.min(rhythm.slot(), 1)].getTranslatedKeyMessage()), cx, y - 22, LIGHT);
    }

    /** The world dims to the storm's slate; the wall stands across it, taller the nearer it is. */
    private static void vision(GuiGraphics g, Minecraft mc) {
        long age = System.currentTimeMillis() - visionAt;
        if (age > VISION_MS) {
            vision = null;
            return;
        }
        double fade = Math.min(1, Math.min(age, VISION_MS - age) / 900.0);
        int w = g.guiWidth();
        int h = g.guiHeight();
        g.fill(0, 0, w, h, (int) (fade * 0xC0) << 24 | 0x141B26);
        double days = vision.ticks() / 24000;
        double near = 1 / (1 + days);
        int top = (int) (h * (0.62 - 0.42 * near * (0.5 + 0.5 * vision.strength())));
        for (int x = 0; x < w; x += 6) { // the wall's ragged crest, rolling
            double roll = Math.sin(x * 0.045 + age * 0.0011) + 0.6 * Math.sin(x * 0.11 - age * 0.0017);
            int crest = top + (int) (roll * 7);
            g.fillGradient(x, crest, x + 6, h, (int) (fade * 0xE0) << 24 | 0x2B3442, (int) (fade * 0xF0) << 24 | 0x0B0F16);
        }
        if (vision.strength() > 0.2 && age % 1900 < 90) {
            g.fill(0, 0, w, h, (int) (fade * 90) << 24 | 0x9FD0FF);
        }
        int text = Math.max(8, (int) (fade * 255)) << 24 | 0xE6F6FF;
        String how = vision.strength() > 0.75 ? "great" : vision.strength() > 0.4 ? "strong" : "weak";
        Component when = vision.ticks() <= 0 ? Component.translatable("surge.stormlight_archive.storm_now")
                : days >= 1 ? Component.translatable("surge.stormlight_archive.storm_days", String.format("%.1f", days))
                : Component.translatable("surge.stormlight_archive.storm_hours", String.format("%.1f", days * 24));
        g.drawCenteredString(mc.font, when, w / 2, h / 3, text);
        g.drawCenteredString(mc.font, Component.translatable("surge.stormlight_archive.storm_" + how), w / 2, h / 3 + 14, text);
    }
}
