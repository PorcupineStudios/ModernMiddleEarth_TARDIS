package com.porcupinestudios.tardisrb.creature.angel.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.angel.AngelNet;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Eyelids that close over the world, the eye that shows how dry yours are, and the stone that creeps into them. */
final class AngelHud {
    private static final ResourceLocation EYE = TardisRB.id("textures/gui/angel/eye.png");
    private static final ResourceLocation STONE = TardisRB.id("textures/gui/angel/stone.png");
    private static final int W = 24;
    private static final int H = 14;
    private static final int FRAMES = 8;

    /** How shut each eye is (0-1), last tick and this. */
    private static final float[] SHUT = new float[2];
    private static final float[] WAS = new float[2];
    /** How much of the eye shows (0-1): it fades out once the eyes are rested. */
    private static float shown;

    private AngelHud() {}

    static void tick() {
        boolean forced = AngelClient.forced();
        boolean[] shut = {AngelClient.leftShut || forced, AngelClient.rightShut || forced};
        for (int i = 0; i < 2; i++) {
            WAS[i] = SHUT[i];
            // shut in a tick or so, open a little slower
            SHUT[i] = Mth.clamp(SHUT[i] + (shut[i] ? 0.7F : -0.4F), 0, 1);
        }
        AngelNet.Gaze g = AngelClient.gaze;
        boolean show = g.show() && (g.watching() || g.wet() < 0.98F) || g.image() > 0;
        shown = Mth.clamp(shown + (show ? 0.15F : -0.05F), 0, 1);
    }

    static void lids(GuiGraphics g, DeltaTracker delta) {
        float partial = delta.getGameTimeDeltaPartialTick(true);
        int w = g.guiWidth();
        int h = g.guiHeight();
        stone(g, w, h);
        for (int eye = 0; eye < 2; eye++) {
            float shut = Mth.lerp(partial, WAS[eye], SHUT[eye]);
            if (shut <= 0) {
                continue;
            }
            int from = eye == 0 ? 0 : w / 2;
            int to = eye == 0 ? w / 2 : w;
            boolean one = SHUT[0] != SHUT[1];
            for (int x = from; x < to; x += 2) {
                // each lid an arc over its own eye; both together, one arc over the whole view
                float c = one ? (x - from) / (float) (to - from) * 2 - 1 : x / (float) w * 2 - 1;
                float arc = 1 + 0.35F * c * c * (1 - shut);
                int top = Math.min(h, Math.round(h * 0.62F * shut * arc));
                int bottom = Math.max(top, h - Math.round(h * 0.40F * shut * arc));
                g.fill(x, 0, x + 2, top, 0xFF060304);
                g.fill(x, bottom, x + 2, h, 0xFF060304);
                g.fillGradient(x, top, x + 2, Math.min(h, top + 10), 0xE0060304, 0x00140808);
                g.fillGradient(x, Math.max(0, bottom - 8), x + 2, bottom, 0x00140808, 0xE0060304);
            }
        }
        // one eye shut: the dark ends softly at the nose, not at a ruled line
        float left = Mth.lerp(partial, WAS[0], SHUT[0]);
        float right = Mth.lerp(partial, WAS[1], SHUT[1]);
        int soft = w / 7;
        for (int i = 0; i < soft && left != right; i++) {
            float fade = 1 - (i + 0.5F) / soft;
            int alpha = (int) (Math.max(left, right) * fade * fade * 255);
            int x = left > right ? w / 2 + i : w / 2 - 1 - i;
            g.fill(x, 0, x + 1, h, alpha << 24 | 0x060304);
        }
        g.flush();
    }

    private static void stone(GuiGraphics g, int w, int h) {
        float image = AngelClient.gaze.image();
        if (image <= 0) {
            return;
        }
        float beat = image >= 1 ? 0.06F * Mth.sin((float) (System.currentTimeMillis() % 100_000) / 180F) : 0;
        float alpha = Mth.clamp(image < 1 ? image * 0.45F : 0.45F + (image - 1) * 0.5F + beat, 0, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1, 1, 1, alpha);
        g.blit(STONE, 0, 0, w, h, 0, 0, 256, 256, 256, 256);
        g.setColor(1, 1, 1, 1);
    }

    static void eye(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (shown <= 0 || mc.options.hideGui) {
            return;
        }
        AngelNet.Gaze gaze = AngelClient.gaze;
        int frame = Mth.clamp((int) ((1 - gaze.wet()) * FRAMES), 0, FRAMES - 1);
        int x = (g.guiWidth() - W) / 2;
        int y = g.guiHeight() / 2 + 14;
        if (gaze.watching() && gaze.wet() < 0.2F) {
            x += mc.level != null ? (int) (mc.level.getGameTime() % 2) : 0; // straining to stay open
        }
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, shown * 0.9F);
        for (int eye = 0; eye < 2; eye++) {
            boolean shut = SHUT[eye] > 0.5F;
            int u = (shut ? 0 : frame * W) + eye * W / 2;
            g.blit(EYE, x + eye * W / 2, y, u, shut ? H : 0, W / 2, H, W * FRAMES, H * 2);
        }
        g.setColor(1, 1, 1, 1);
    }
}
