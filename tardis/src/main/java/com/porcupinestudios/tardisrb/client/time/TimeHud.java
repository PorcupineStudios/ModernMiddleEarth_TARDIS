package com.porcupinestudios.tardisrb.client.time;

import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.gear.TimeText;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;

/**
 * The time HUD (redesigned from 1.7.10's paradox bar, trip clock and playhead readout):
 * <ul>
 * <li>in a past: a chip at the top with the moment's clock (running on, as the past does), how long ago it is, and
 * the paradox meter in bands of its stages' colours, glitching from Fraying on;</li>
 * <li>through the Chrono-Glasses: the transport (rewind, pause, fast-forward), the playhead's clock and speed, a
 * scrubber from the world's first tick to now (squeezed towards now), the keys, and a faint gold edge on the
 * screen so the past never passes for the present.</li>
 * </ul>
 */
public final class TimeHud {
    private static final String[] STAGES = {"steady", "unease", "fraying", "unravelling", "collapse_coming",
        "collapse"};
    private static final String[] STAGE_TEXT = {"Steady", "Unease", "Fraying", "Unravelling", "Collapse coming",
        "Collapse"};
    private static final RandomSource RANDOM = RandomSource.create();

    private TimeHud() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || mc.screen instanceof TimelineScreen
                || mc.screen instanceof WatchScreen || TransitFx.active()) {
            return; // those screens show all of it themselves
        }
        if (TimeClient.view.active()) {
            glasses(g, mc.font, TimeClient.view, g.guiWidth());
        } else if (TimeClient.status.inPast()) {
            past(g, mc.font, TimeClient.status, g.guiWidth());
        }
    }

    public static Component stageName(int stage) {
        int s = Math.max(0, Math.min(5, stage));
        return Component.translatableWithFallback("tardis_rb.paradox.name." + STAGES[s], STAGE_TEXT[s]);
    }

    // ------------------------------------------------------------------ in a past

    static void past(GuiGraphics g, Font font, TimeNet.Status s, int screenW) {
        long run = TimeClient.ticks - TimeClient.statusAt;
        long moment = s.moment() + run;
        long now = s.now() + run;
        Component stamp = TimeText.stamp(s.momentDay() + run);
        Component ago = TimeText.ago(moment, now);
        int w = Math.max(184, font.width(stamp) + font.width(ago) + 44);
        int x = (screenW - w) / 2;
        int y = 6;
        TimeUi.panel(g, x, y, x + w, y + (s.safe() ? 44 : 34));
        TimeUi.iconHourglass(g, x + 8, y + 6, TimeUi.GOLD);
        g.drawString(font, stamp, x + 20, y + 6, TimeUi.TEXT, false);
        g.drawString(font, ago, x + w - 8 - font.width(ago), y + 6, TimeUi.DIM, false);
        meter(g, font, x + 8, y + 21, w - 16, s.paradox(), s.max(), s.stages(), s.stage());
        if (s.safe()) {
            String text = Component.translatableWithFallback("tardis_rb.hud.safe",
                    "SAFE TRAVEL: the past will let you go").getString();
            TimeUi.small(g, font, text, x + (w - TimeUi.smallWidth(font, text)) / 2F, y + 32, TimeUi.STAGE[0]);
        }
    }

    /**
     * The paradox meter: a label, the track with a notch where each stage starts, the fill in bands of the stages'
     * colours up to the meter, and the stage's name. From Fraying on the fill's end jitters and splits.
     */
    static void meter(GuiGraphics g, Font font, int x, int y, int w, float value, float max, float[] stages,
            int stage) {
        String label = Component.translatableWithFallback("tardis_rb.hud.paradox", "PARADOX").getString();
        Component name = stageName(stage);
        int labelW = TimeUi.smallWidth(font, label);
        int nameW = TimeUi.smallWidth(font, name.getString().toUpperCase());
        TimeUi.small(g, font, label, x, y + 1, TimeUi.FAINT);
        TimeUi.small(g, font, name.getString().toUpperCase(), x + w - nameW, y + 1,
                TimeUi.STAGE[Math.max(0, Math.min(5, stage))]);
        int bx = x + labelW + 6;
        int bw = w - labelW - nameW - 12;
        int h = 5;
        TimeUi.round(g, bx, y, bx + bw, y + h, 1, 0xFF07090C);
        float frac = Math.max(0, Math.min(1, value / Math.max(1, max)));
        int end = Math.round(bw * frac);
        if (stage >= 2 && end > 0) {
            end = Math.max(1, Math.min(bw, end + RANDOM.nextInt(3) - 1));
        }
        float[] edges = {0, stages[0] / max, stages[1] / max, stages[2] / max, stages[3] / max, 1};
        for (int i = 0; i < 5; i++) {
            int a = bx + Math.round(bw * edges[i]);
            int b = Math.min(bx + end, bx + Math.round(bw * edges[i + 1]));
            if (b > a) {
                g.fill(a, y, b, y + h, TimeUi.STAGE[i]);
                g.fill(a, y, b, y + 1, 0x40FFFFFF);
            }
        }
        if (stage >= 2 && end > 2 && RANDOM.nextInt(stage >= 3 ? 3 : 6) == 0) {
            int off = RANDOM.nextInt(3) + 1;
            g.fill(bx + end - 6, y - 1, bx + end + off, y + 1, TimeUi.alpha(TimeUi.VIOLET, 0.7F));
            g.fill(bx + end - 4, y + h - 1, bx + end + off + 1, y + h + 1, TimeUi.alpha(TimeUi.CYAN, 0.5F));
        }
        for (int i = 0; i < 4; i++) {
            int nx = bx + Math.round(bw * edges[i + 1]);
            g.fill(nx, y - 1, nx + 1, y + h + 1, 0xC0000000);
        }
    }

    // ------------------------------------------------------------------ the glasses

    static void glasses(GuiGraphics g, Font font, TimeNet.View v, int screenW) {
        vignette(g, g.guiWidth(), g.guiHeight(), 1);
        long run = TimeClient.ticks - TimeClient.viewAt;
        long now = v.now() + run;
        long head = Math.max(0, Math.min(now, v.head() + (long) v.speed() * run));
        long headDay = v.headDay() + (head - v.head());
        // what the keys do, or how much of the past is worked out
        String hint;
        if (v.loaded() < 1) {
            int dots = (int) (TimeClient.ticks / 6 % 4);
            hint = Component.translatableWithFallback("tardis_rb.hud.reading", "Reading the past").getString()
                    + ".".repeat(dots) + "  " + Math.round(v.loaded() * 100) + "%";
        } else {
            hint = Component.translatableWithFallback("tardis_rb.hud.keys",
                    "%s rewind    %s pause    %s fast-forward    %s timeline",
                    TimeClient.REWIND.getTranslatedKeyMessage(), TimeClient.PAUSE.getTranslatedKeyMessage(),
                    TimeClient.FORWARD.getTranslatedKeyMessage(), TimeClient.TIMELINE.getTranslatedKeyMessage())
                    .getString();
        }
        readout(g, font, screenW, head, headDay, now, v.speed(), speedText(v.speed()), hint);
    }

    /**
     * The playhead readout (the glasses' and the timelapse's on the way through time): the transport, the playhead's
     * clock, how long ago it is and its speed, the scrubber, and a line of {@code hint} under it.
     */
    static void readout(GuiGraphics g, Font font, int screenW, long head, long headDay, long now, long speed,
            Component speedLabel, String hint) {
        Component stamp = TimeText.stamp(headDay);
        Component ago = TimeText.ago(head, now);
        int w = Math.max(236, font.width(stamp) + font.width(ago) + font.width(speedLabel) + 84);
        int x = (screenW - w) / 2;
        int y = 6;
        TimeUi.panel(g, x, y, x + w, y + 44);
        // the transport: rewind, pause / play, fast-forward; the one in use lit
        int ix = x + 8;
        int on = TimeUi.GOLD;
        int off = TimeUi.FAINT;
        TimeUi.iconFast(g, ix, y + 7, -1, speed < 0 ? on : off);
        if (speed == 0) {
            TimeUi.iconPlay(g, ix + 14, y + 7, 1, TimeUi.TEXT);
        } else {
            TimeUi.iconPause(g, ix + 14, y + 7, off);
        }
        TimeUi.iconFast(g, ix + 25, y + 7, 1, speed > 1 ? on : off);
        int tx = ix + 42;
        g.drawString(font, stamp, tx, y + 7, TimeUi.GOLD, false);
        g.drawString(font, ago, tx + font.width(stamp) + 6, y + 7, TimeUi.DIM, false);
        g.drawString(font, speedLabel, x + w - 8 - font.width(speedLabel), y + 7, speed == 0 ? TimeUi.DIM
                : TimeUi.TEXT, false);
        // the scrubber: the world's first tick on the left, now on the right, squeezed towards now
        int sx = x + 8;
        int sw = w - 16;
        int sy = y + 22;
        TimeUi.round(g, sx, sy, sx + sw, sy + 3, 1, 0xFF07090C);
        float f = scrub(head, now);
        int hx = sx + Math.round(sw * f);
        g.fill(sx, sy, hx, sy + 3, TimeUi.GOLD_DEEP);
        TimeUi.disc(g, hx + 0.5F, sy + 1.5F, 3.5F, TimeUi.GOLD);
        TimeUi.disc(g, hx + 0.5F, sy + 1.5F, 1.5F, 0xFF1A1408);
        TimeUi.small(g, font, hint, x + (w - TimeUi.smallWidth(font, hint)) / 2F, y + 32, TimeUi.FAINT);
    }

    /** Where a moment sits on the scrubber: 0 the first tick, 1 now; the last hours get most of the room. */
    static float scrub(long head, long now) {
        if (now <= 0) {
            return 1;
        }
        double back = Math.max(0, now - head);
        return (float) (1 - Math.log1p(back / 200.0) / Math.log1p(now / 200.0));
    }

    static Component speedText(long speed) {
        if (speed == 0) {
            return Component.translatableWithFallback("tardis_rb.hud.paused", "Paused");
        }
        if (speed == 1) {
            return Component.translatableWithFallback("tardis_rb.hud.playing", "Playing");
        }
        return Component.literal((speed < 0 ? "◀ " : "▶ ") + Math.abs(speed) + "×");
    }

    /** A faint gold edge round the screen ({@code strength} 0-1): what you see is the past. */
    static void vignette(GuiGraphics g, int w, int h, float strength) {
        int steps = 10;
        for (int i = 0; i < steps; i++) {
            int c = TimeUi.alpha(0xFFE8C860, 0.10F * strength * (1 - i / (float) steps));
            g.fill(i * 2, i * 2, w - i * 2, i * 2 + 2, c);
            g.fill(i * 2, h - i * 2 - 2, w - i * 2, h - i * 2, c);
            g.fill(i * 2, i * 2 + 2, i * 2 + 2, h - i * 2 - 2, c);
            g.fill(w - i * 2 - 2, i * 2 + 2, w - i * 2, h - i * 2 - 2, c);
        }
    }
}
