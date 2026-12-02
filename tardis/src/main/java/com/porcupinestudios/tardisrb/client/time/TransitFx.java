package com.porcupinestudios.tardisrb.client.time;

import com.porcupinestudios.tardisrb.net.TimeNet;
import com.porcupinestudios.tardisrb.time.gear.TimeText;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The passage through time on foot, as the traveller sees it (the server side is {@code time/gear/TimeTransit}),
 * made so the past being built never shows as a loading screen:
 * <ol>
 * <li><b>Unwinding</b>: the world dims and widens, a ghostly clock face swells over it with its hands spinning ever
 * faster backwards (forwards on the way home), ticking, and the view starts to roll;</li>
 * <li><b>the vortex</b>: the clock is swallowed by a tunnel of broken rings and streaks rushing past. At its heart a
 * date counter runs from the moment left to the moment reached, as fast as the landing place is made, so the wait is
 * the journey. The game's own "loading terrain" screen, if it opens, is drawn as the same tunnel;</li>
 * <li><b>arrival</b>: once the landing place is drawn, a flash, and the tunnel opens from the middle onto the past,
 * which comes in with a fading tint while the view settles.</li>
 * </ol>
 * Called off, the tunnel just fades. Animated in real time (smooth at any frame rate, and not stopped by the server
 * not ticking while the past is made).
 */
public final class TransitFx {
    private enum Phase { NONE, FALLING, ARRIVING, FADING }

    private static final int BG = 0xFF07040F;
    private static final float ARRIVE_SECONDS = 1.7F;
    private static final float FADE_SECONDS = 0.7F;
    /** Longest to wait for the landing place to be drawn once the server says the traveller is there. */
    private static final float DRAW_WAIT_SECONDS = 4;

    private static Phase phase = Phase.NONE;
    private static boolean back = true;
    private static long fromDay;
    private static long toDay;
    private static float ready;
    private static float shown;
    private static float minSeconds = 3;
    private static long startNs;
    private static long phaseNs;
    private static boolean arrived;
    private static long arrivedNs;
    private static float coverAtFade;
    private static int ticksPlayed;

    private TransitFx() {}

    static void init() {
        TimeNet.transitHandler = TransitFx::receive;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener(TransitFx::fov);
        NeoForge.EVENT_BUS.addListener(TransitFx::angles);
        NeoForge.EVENT_BUS.addListener(TransitFx::input);
        // the game's own loading screen, while the traveller changes worlds, is part of the fall
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Pre e) -> {
            if (phase != Phase.NONE && e.getScreen() instanceof ReceivingLevelScreen) {
                draw(e.getGuiGraphics(), true);
                e.setCanceled(true);
            }
        });
    }

    /** Whether the transition covers the screen enough that the HUD should step aside. */
    static boolean active() {
        return phase != Phase.NONE;
    }

    /** For {@link UiPreview}: the phase's name and how long it has run. */
    static String phaseName() {
        return phase.name();
    }

    static float phaseSeconds() {
        return seconds(phaseNs);
    }

    // ------------------------------------------------------------------ what the server says

    static void receive(TimeNet.Transit t) {
        Minecraft mc = Minecraft.getInstance();
        switch (t.stage()) {
            case TimeNet.Transit.START -> {
                phase = Phase.FALLING;
                back = t.back();
                fromDay = t.fromDay();
                toDay = t.toDay();
                ready = t.ready();
                shown = 0;
                minSeconds = Math.max(0.5F, t.minTicks() / 20F);
                startNs = System.nanoTime();
                phaseNs = startNs;
                arrived = false;
                ticksPlayed = 0;
                if (mc.screen instanceof WatchScreen || mc.screen instanceof TimelineScreen) {
                    mc.setScreen(null);
                }
                play(SoundEvents.BEACON_POWER_SELECT, back ? 0.55F : 1.3F, 0.7F);
                play(SoundEvents.PORTAL_TRIGGER, back ? 1.6F : 2F, 0.25F);
            }
            case TimeNet.Transit.PROGRESS -> ready = Math.max(ready, t.ready());
            case TimeNet.Transit.ARRIVE -> {
                ready = 1;
                arrived = true;
                arrivedNs = System.nanoTime();
            }
            case TimeNet.Transit.ABORT -> {
                if (phase != Phase.NONE) {
                    coverAtFade = cover(seconds(startNs));
                    phase = Phase.FADING;
                    phaseNs = System.nanoTime();
                    play(SoundEvents.BEACON_DEACTIVATE, 0.7F, 0.6F);
                }
                if (!t.message().isEmpty() && mc.player != null) {
                    mc.player.displayClientMessage(Component.literal(t.message()), true);
                }
            }
            default -> { }
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (phase == Phase.FALLING) {
            float s = seconds(startNs);
            // the counter eases towards how far the journey may have got: by time, and by the landing place made
            float target = arrived ? 1 : Math.min(Math.min(1, s / minSeconds), ready);
            shown += (target - shown) * (arrived ? 0.35F : 0.15F);
            // the clock's ticks, faster and faster while it unwinds
            float unwind = unwindSeconds();
            if (s < unwind) {
                int due = (int) (Math.pow(s / unwind, 2) * 18);
                if (due > ticksPlayed) {
                    ticksPlayed = due;
                    play(SoundEvents.NOTE_BLOCK_HAT.value(), (back ? 1.6F : 1.9F) - ticksPlayed * 0.02F, 0.35F);
                }
            }
            // through when the server put us there and the land under our feet is drawn (or we've waited enough)
            if (arrived && mc.level != null && mc.player != null && !(mc.screen instanceof ReceivingLevelScreen)
                    && (landDrawn(mc) || seconds(arrivedNs) > DRAW_WAIT_SECONDS)) {
                phase = Phase.ARRIVING;
                phaseNs = System.nanoTime();
                play(SoundEvents.ENDERMAN_TELEPORT, back ? 0.6F : 0.9F, 0.8F);
                play(SoundEvents.AMETHYST_BLOCK_RESONATE, back ? 0.5F : 0.8F, 1F);
            }
        } else if (phase == Phase.ARRIVING && seconds(phaseNs) > ARRIVE_SECONDS) {
            phase = Phase.NONE;
        } else if (phase == Phase.FADING && seconds(phaseNs) > FADE_SECONDS) {
            phase = Phase.NONE;
        }
    }

    /** The chunks round the traveller have come and the one underfoot is drawn. */
    private static boolean landDrawn(Minecraft mc) {
        int cx = mc.player.getBlockX() >> 4;
        int cz = mc.player.getBlockZ() >> 4;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!mc.level.hasChunk(cx + dx, cz + dz)) {
                    return false;
                }
            }
        }
        return mc.levelRenderer.isSectionCompiled(mc.player.blockPosition().below());
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        // UI sounds: not tied to a place, so they carry on across the change of worlds
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    // ------------------------------------------------------------------ timing

    private static float seconds(long since) {
        return (System.nanoTime() - since) / 1e9F;
    }

    private static float unwindSeconds() {
        return Math.max(0.6F, Math.min(2.2F, minSeconds * 0.45F));
    }

    /** How much of the screen the vortex covers, 0-1, while falling. */
    private static float cover(float s) {
        float u = s / unwindSeconds();
        return smooth((u - 0.45F) / 0.55F);
    }

    private static float smooth(float x) {
        float t = Math.max(0, Math.min(1, x));
        return t * t * (3 - 2 * t);
    }

    private static float easeOut(float x) {
        float t = Math.max(0, Math.min(1, x));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    /** How strongly the view is pulled (wider field of view, roll): 0-1. */
    private static float pull() {
        return switch (phase) {
            case FALLING -> smooth(seconds(startNs) / unwindSeconds());
            case ARRIVING -> 1 - easeOut(seconds(phaseNs) / ARRIVE_SECONDS);
            case FADING -> coverAtFade * (1 - seconds(phaseNs) / FADE_SECONDS);
            default -> 0;
        };
    }

    // ------------------------------------------------------------------ the view

    private static void fov(ViewportEvent.ComputeFov e) {
        float p = pull();
        if (p > 0) {
            e.setFOV(e.getFOV() * (1 + 0.32 * p));
        }
    }

    private static void angles(ViewportEvent.ComputeCameraAngles e) {
        float p = pull();
        if (p > 0) {
            float s = seconds(startNs);
            e.setRoll(e.getRoll() + (float) Math.sin(s * 1.7) * 7 * p * (back ? 1 : -1));
        }
    }

    /** Between times you don't walk. */
    private static void input(MovementInputUpdateEvent e) {
        if (phase == Phase.FALLING) {
            var in = e.getInput();
            in.forwardImpulse = 0;
            in.leftImpulse = 0;
            in.up = false;
            in.down = false;
            in.left = false;
            in.right = false;
            in.jumping = false;
            in.shiftKeyDown = false;
        }
    }

    // ------------------------------------------------------------------ drawing

    /** The GUI layer (above everything). */
    static void render(GuiGraphics g, DeltaTracker delta) {
        if (phase != Phase.NONE) {
            draw(g, false);
        }
    }

    private static void draw(GuiGraphics g, boolean loadingScreen) {
        int w = g.guiWidth();
        int h = g.guiHeight();
        float cx = w / 2F;
        float cy = h / 2F;
        float big = (float) Math.sqrt(w * w + h * h) / 2 + 4;
        float s = seconds(startNs);
        float cover;
        float hole = 0;
        float flash = 0;
        float tint = 0;
        switch (phase) {
            case FALLING -> cover = loadingScreen ? 1 : cover(s);
            case ARRIVING -> {
                float t = seconds(phaseNs) / ARRIVE_SECONDS;
                cover = 1;
                hole = easeOut(t / 0.75F) * big * 1.05F;
                flash = Math.max(0, 1 - t / 0.18F) * 0.85F;
                tint = (1 - smooth(t)) * 0.45F;
            }
            case FADING -> cover = coverAtFade * (1 - smooth(seconds(phaseNs) / FADE_SECONDS));
            default -> cover = 0;
        }
        float frame = Math.min(1, s / 0.12F);
        // the past is near: the world dims under a violet (gold, going home) veil
        if (phase == Phase.FALLING || phase == Phase.FADING) {
            float veil = Math.max(cover, 0.35F * smooth(s / unwindSeconds())) * frame;
            if (phase == Phase.FADING) {
                veil = cover;
            }
            g.fill(0, 0, w, h, TimeUi.alpha(BG, Math.min(1, veil)));
        } else if (hole < big) {
            TimeUi.arc(g, cx, cy, hole, big, 0, Math.PI * 2, BG);
        }
        vortex(g, cx, cy, big, s, cover, hole);
        if (phase == Phase.FALLING) {
            clock(g, cx, cy, Math.min(w, h), s, cover);
        }
        if (phase == Phase.FALLING || phase == Phase.FADING) {
            counter(g, cx, cy, s, cover);
        }
        if (tint > 0) {
            g.fill(0, 0, w, h, TimeUi.alpha(back ? 0xFFB48CFF : 0xFFE8C860, tint * 0.5F));
        }
        if (flash > 0) {
            g.fill(0, 0, w, h, TimeUi.alpha(0xFFF4ECFF, flash));
        }
    }

    private static int ink(int i) {
        float f = (float) (Math.sin(i * 1.31) + 1) / 2;
        return back ? TimeUi.mix(TimeUi.VIOLET, TimeUi.CYAN, f) : TimeUi.mix(TimeUi.GOLD, TimeUi.CYAN, f * 0.7F);
    }

    private static float hash(int i) {
        double v = Math.sin(i * 12.9898 + 78.233) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    /** The tunnel: broken rings and streaks rushing out of the middle (in towards it, going home). */
    private static void vortex(GuiGraphics g, float cx, float cy, float big, float s, float cover, float hole) {
        if (cover <= 0.01F) {
            return;
        }
        float dir = back ? 1 : -1;
        int rings = 16;
        for (int i = 0; i < rings; i++) {
            float z = frac(i / (float) rings + dir * s * 0.32F);
            float r = big * 0.05F / (1.0F - z * 0.955F);
            if (r > big || r < hole) {
                continue;
            }
            float band = Math.max(1, r * 0.055F);
            float a = cover * smooth(z / 0.25F) * (1 - smooth((z - 0.85F) / 0.15F)) * 0.85F;
            int segs = 3 + i % 3;
            double turn = s * (i % 2 == 0 ? 0.55 : -0.4) * dir + i * 0.7;
            for (int k = 0; k < segs; k++) {
                double a0 = turn + k * Math.PI * 2 / segs;
                double a1 = a0 + Math.PI * 2 / segs * (0.55 + 0.3 * hash(i * 7 + k));
                TimeUi.arc(g, cx, cy, r, r + band, a0, a1, TimeUi.alpha(ink(i), a));
            }
        }
        int streaks = 48;
        for (int j = 0; j < streaks; j++) {
            float z = frac(hash(j) + dir * s * (0.55F + hash(j + 99) * 0.4F));
            float r0 = big * 0.04F / (1.0F - z * 0.96F);
            float r1 = r0 * (1.18F + 0.25F * z);
            if (r0 > big || r1 < hole) {
                continue;
            }
            double a = hash(j + 31) * Math.PI * 2 + s * 0.25 * dir;
            float sx = (float) Math.sin(a);
            float sy = (float) -Math.cos(a);
            float alpha = cover * smooth(z / 0.3F) * 0.7F;
            TimeUi.line(g, cx + sx * Math.max(r0, hole), cy + sy * Math.max(r0, hole), cx + sx * r1, cy + sy * r1,
                    1 + z * 1.5F, TimeUi.alpha(0xFFEFE6FF, alpha));
        }
        // the heart of it
        if (hole <= 0) {
            float pulse = 1 + 0.12F * (float) Math.sin(s * 5);
            TimeUi.disc(g, cx, cy, big * 0.06F * pulse, TimeUi.alpha(ink(3), 0.35F * cover));
            TimeUi.disc(g, cx, cy, big * 0.03F * pulse, TimeUi.alpha(0xFFF6F0FF, 0.6F * cover));
        }
    }

    private static float frac(float x) {
        return x - (float) Math.floor(x);
    }

    /** The clock face that unwinds before the vortex swallows it. */
    private static void clock(GuiGraphics g, float cx, float cy, int size, float s, float cover) {
        float u = Math.min(1, s / unwindSeconds());
        float alpha = smooth(s / 0.35F) * (1 - smooth((cover - 0.4F) / 0.6F)) * 0.9F;
        if (alpha <= 0.01F) {
            return;
        }
        float r = size * 0.3F * (1 + 0.5F * u * u);
        int edge = back ? TimeUi.VIOLET : TimeUi.GOLD;
        TimeUi.arc(g, cx, cy, r - 2, r, 0, Math.PI * 2, TimeUi.alpha(edge, alpha));
        TimeUi.arc(g, cx, cy, r * 0.93F, r * 0.935F + 0.6F, 0, Math.PI * 2, TimeUi.alpha(edge, alpha * 0.5F));
        for (int i = 0; i < 60; i++) {
            double a = i * Math.PI / 30;
            float len = i % 5 == 0 ? r * 0.09F : r * 0.035F;
            float sx = (float) Math.sin(a);
            float sy = (float) -Math.cos(a);
            TimeUi.line(g, cx + sx * (r - 4), cy + sy * (r - 4), cx + sx * (r - 4 - len), cy + sy * (r - 4 - len),
                    i % 5 == 0 ? 2 : 1, TimeUi.alpha(0xFFF4F0E4, alpha * (i % 5 == 0 ? 0.9F : 0.5F)));
        }
        // the hands race: minutes many times round, hours after them
        double spin = (back ? -1 : 1) * Math.pow(u, 2.2) * Math.PI * 2 * 9;
        double start = (fromDay % 1000) / 1000.0 * Math.PI * 2;
        hand(g, cx, cy, start + spin, r * 0.78F, 2, TimeUi.alpha(0xFFF4F0E4, alpha));
        hand(g, cx, cy, start / 12 + spin / 12, r * 0.5F, 3.5F, TimeUi.alpha(edge, alpha));
        TimeUi.disc(g, cx, cy, 4, TimeUi.alpha(edge, alpha));
        // rings rippling off the face
        for (int k = 0; k < 3; k++) {
            float f = frac(s * 0.9F + k / 3F);
            TimeUi.arc(g, cx, cy, r + f * r * 0.8F, r + f * r * 0.8F + 1.5F, 0, Math.PI * 2,
                    TimeUi.alpha(edge, alpha * (1 - f) * 0.6F));
        }
    }

    private static void hand(GuiGraphics g, float cx, float cy, double a, float len, float width, int color) {
        float sx = (float) Math.sin(a);
        float sy = (float) -Math.cos(a);
        TimeUi.line(g, cx - sx * len * 0.1F, cy - sy * len * 0.1F, cx + sx * len, cy + sy * len, width, color);
    }

    /**
     * The date counter: runs from the moment left to the one reached, no faster than the landing place is made, so
     * its progress is the loading; a thin ring round it says the same.
     */
    private static void counter(GuiGraphics g, float cx, float cy, float s, float cover) {
        float alpha = smooth((cover - 0.3F) / 0.5F);
        if (alpha <= 0.01F) {
            return;
        }
        float eased = 1 - (1 - shown) * (1 - shown);
        long day = fromDay + Math.round((toDay - fromDay) * (double) eased);
        var font = Minecraft.getInstance().font;
        Component stamp = TimeText.stamp(day);
        g.pose().pushPose();
        g.pose().translate(cx - font.width(stamp), cy + 34, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, stamp, 0, 0, TimeUi.alpha(back ? TimeUi.GOLD : 0xFFF4F0E4, alpha), false);
        g.pose().popPose();
        String what = (back ? Component.translatableWithFallback("tardis_rb.transit.back", "Falling back through time")
                : Component.translatableWithFallback("tardis_rb.transit.home", "Rising to the present")).getString();
        TimeUi.small(g, font, what, cx - TimeUi.smallWidth(font, what) / 2F, cy + 56,
                TimeUi.alpha(TimeUi.DIM, alpha));
        TimeUi.arc(g, cx, cy, 22, 23.5F, 0, Math.PI * 2, TimeUi.alpha(0xFF2A2140, alpha));
        if (shown > 0.001F) {
            TimeUi.arc(g, cx, cy, 22, 23.5F, 0, Math.PI * 2 * shown, TimeUi.alpha(ink(5), alpha));
        }
    }
}
