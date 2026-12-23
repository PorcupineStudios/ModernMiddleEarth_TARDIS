package com.porcupinestudios.tardisrb.creature.silence.client;

import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceClientConfig;
import com.porcupinestudios.tardisrb.creature.silence.SilenceNet;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * What forgetting does to the player's own screen. Its words hang in the air only while it is in sight; when the
 * memory goes there is a skip, as if a few frames were cut, or the dark, and your eyes open somewhere else; the health bar goes back to the health you remember, until
 * something reminds you; and your feet may take you somewhere for a reason you can't name.
 */
final class Amnesia {
    /** Health (of the maximum) below which wounds can't be overlooked. */
    private static final float NOTICE = 0.35F;
    private static final int WOUNDS_LAST = 400;
    private static final int BLINK = 5;
    /** The last ticks of the dark, in which your eyes open. */
    private static final int OPENING = 24;

    private static Component line;
    private static int lineTicks;
    private static int lineAge;
    private static int blink;
    /** Ticks left of the dark before you come round, and how many it was. */
    private static int dark;
    private static int darkFor;
    /** Health lost that the player doesn't remember losing, and for how much longer they don't. */
    private static float wounds;
    private static int woundsLeft;
    private static float lastHealth;
    /** The true health while the bar is drawn with the remembered one; negative when nothing is swapped. */
    private static float trueHealth = -1;
    private static float walkYaw;
    private static int walkTicks;

    private Amnesia() {}

    static void init() {
        SilenceNet.speakHandler = p -> {
            line = Component.translatable(p.line());
            lineTicks = p.ticks();
            lineAge = 0;
        };
        SilenceNet.forgetHandler = p -> forget(p.wounds(), p.dark());
        SilenceNet.compelHandler = p -> {
            walkYaw = p.yaw();
            walkTicks = p.ticks();
        };
    }

    private static void forget(float lost, int away) {
        line = null;
        lineTicks = 0;
        if (away > 0) {
            dark = away;
            darkFor = away;
        } else if (SilenceClientConfig.BLINK.get()) {
            blink = BLINK;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(Silence.SKIP.get(), 1, 0.6F));
        if (lost > 0 && SilenceClientConfig.FORGET_WOUNDS.get() && mc.player != null) {
            wounds += lost;
            woundsLeft = WOUNDS_LAST;
            lastHealth = mc.player.getHealth();
        }
    }

    private static void remember() {
        wounds = 0;
        woundsLeft = 0;
    }

    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        remember();
        line = null;
        lineTicks = 0;
        walkTicks = 0;
        blink = 0;
        dark = 0;
    }

    static void tick(ClientTickEvent.Post event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || Minecraft.getInstance().isPaused()) {
            return;
        }
        if (lineTicks > 0) {
            lineTicks--;
            lineAge++;
        }
        if (blink > 0) {
            blink--;
        }
        if (dark > 0 && --dark == OPENING) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(Silence.BREATH.get(), 0.7F, 0.35F));
        }
        if (woundsLeft > 0) {
            float h = p.getHealth();
            // a new hurt, a bad one, or time: you look down and see the blood
            if (h < lastHealth - 0.01F || h < p.getMaxHealth() * NOTICE || !p.isAlive() || --woundsLeft == 0) {
                remember();
            }
            lastHealth = h;
        }
        if (walkTicks > 0) {
            walkTicks--;
            float turn = Mth.clamp(Mth.wrapDegrees(walkYaw - p.getYRot()), -9, 9);
            p.setYRot(p.getYRot() + turn);
        }
    }

    /** Sleepwalking: forward, sneaking, whatever the keys say. Sneaking keeps you off ledges. */
    static void walk(MovementInputUpdateEvent event) {
        if (dark > OPENING / 2) {
            var in = event.getInput();
            in.leftImpulse = 0;
            in.forwardImpulse = 0;
            in.up = in.down = in.left = in.right = false;
            in.jumping = false;
        } else if (walkTicks > 0 && event.getEntity().getVehicle() == null) {
            var in = event.getInput();
            in.leftImpulse = 0;
            in.forwardImpulse = 0.3F;
            in.up = true;
            in.jumping = event.getEntity().horizontalCollision;
            in.shiftKeyDown = true;
        }
    }

    // ------------------------------------------------------------------ the health bar

    static void before(RenderGuiLayerEvent.Pre event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (wounds > 0 && p != null && trueHealth < 0 && event.getName().equals(VanillaGuiLayers.PLAYER_HEALTH)) {
            trueHealth = p.getHealth();
            p.setHealth(Math.min(p.getMaxHealth(), trueHealth + wounds));
        }
    }

    static void after(RenderGuiLayerEvent.Post event) {
        if (event.getName().equals(VanillaGuiLayers.PLAYER_HEALTH)) {
            restore();
        }
    }

    /** In case another mod cancelled the bar and its Post never came. */
    static void afterAll(RenderGuiEvent.Post event) {
        restore();
    }

    private static void restore() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (trueHealth >= 0) {
            if (p != null) {
                p.setHealth(trueHealth);
            }
            trueHealth = -1;
        }
    }

    // ------------------------------------------------------------------ on the screen

    static void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (lineTicks > 0 && line != null) {
            words(g, mc.font, delta.getGameTimeDeltaPartialTick(false));
        }
        if (dark > 0) {
            lids(g, delta.getGameTimeDeltaPartialTick(false));
        } else if (blink > 0) {
            // full black for a moment, then gone
            int a = blink > 2 ? 255 : 110 * blink;
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), Math.min(a, 255) << 24);
        }
    }

    /** Black, then two heavy lids that open, fall half shut once, and open. */
    private static void lids(GuiGraphics g, float partial) {
        int opening = Math.min(OPENING, darkFor / 2);
        float t = 1 - Mth.clamp((dark - partial) / Math.max(1, opening), 0, 1);
        int w = g.guiWidth();
        int h = g.guiHeight();
        float open = t <= 0 ? 0 : Mth.clamp(t * 1.25F - 0.28F * Mth.sin(Mth.PI * Mth.clamp((t - 0.35F) / 0.4F, 0, 1)), 0, 1);
        int edge = Math.max(8, h / 7);
        int shut = (int) ((h / 2F + edge) * (1 - open));
        // over everything the hotbar shows too: there is nothing to see
        g.fill(0, 0, w, shut - edge, 0xFF000000);
        g.fill(0, h - shut + edge, w, h, 0xFF000000);
        if (shut >= h / 2 + edge) {
            g.fill(0, 0, w, h, 0xFF000000);
            return;
        }
        g.fillGradient(0, Math.max(0, shut - edge), w, shut + edge / 2, 0xFF000000, 0);
        g.fillGradient(0, h - shut - edge / 2, w, Math.min(h, h - shut + edge), 0, 0xFF000000);
        g.fill(0, 0, w, h, (int) (200 * (1 - open)) << 24);
    }

    /** The voice: large, pale, not quite steady, over the lower half of the view. */
    private static void words(GuiGraphics g, Font font, float partial) {
        float age = lineAge + partial;
        float a = Mth.clamp(age / 10, 0, 1) * Mth.clamp((lineTicks - partial) / 12, 0, 1);
        int alpha = (int) (a * 255);
        if (alpha < 8) {
            return;
        }
        float scale = 1.5F;
        int width = (int) (g.guiWidth() * 0.6F / scale);
        var lines = font.split(line, width);
        g.pose().pushPose();
        g.pose().translate(g.guiWidth() / 2F, g.guiHeight() * 0.62F, 0);
        g.pose().scale(scale, scale, 1);
        int y = 0;
        for (FormattedCharSequence s : lines) {
            float x = -font.width(s) / 2F;
            float sway = Mth.sin(age * 0.21F + y) * 0.6F;
            // an echo of itself a little to the side
            g.drawString(font, s, x + sway * 2 + 1, y + 0.6F, alpha / 3 << 24 | 0x5A6E8C, false);
            g.drawString(font, s, x + sway, (float) y, alpha << 24 | 0xE6DED6, true);
            y += font.lineHeight + 2;
        }
        g.pose().popPose();
    }
}
