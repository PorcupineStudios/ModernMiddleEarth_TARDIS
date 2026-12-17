package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.net.PlaqueView;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.world.PlaqueItem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

/**
 * While the player holds a planned Building Plaque: the type's requirements where they stand, ticked live, each unmet
 * one with how to meet it (plan {@code ring-realms-ux.md}, slice 3). The server sends them every second
 * ({@code sim/Planning}); the panel hides when the plaque leaves the hand or the server stops sending.
 */
public final class PlanHud {
    private static final int TEXT = 0xFFE8E2D0;
    private static final int GOOD = 0xFF7FD07F;
    private static final int BAD = 0xFFE07060;
    private static final int GOLD = 0xFFE8C060;
    private static final int WIDTH = 190;

    private static RRNet.PlanHudPayload last;
    private static long at;

    private PlanHud() {}

    public static void accept(RRNet.PlanHudPayload p) {
        last = p;
        at = System.currentTimeMillis();
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(RingRealms.id("plan_hud"), PlanHud::render));
    }

    private static boolean holding(Minecraft mc) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack s = mc.player.getItemInHand(hand);
            if (s.getItem() instanceof PlaqueItem && s.get(RRContent.PLANNED.get()) != null) {
                return true;
            }
        }
        return false;
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (last == null || mc.player == null || mc.screen != null || mc.options.hideGui
                || System.currentTimeMillis() - at > 3000 || !holding(mc)) {
            return;
        }
        Font font = mc.font;
        int x = 6;
        int y = 6;
        int bottom = y + 16 + measure(font);
        g.fill(x - 3, y - 3, x + WIDTH + 3, bottom + 1, 0xA0101418);
        g.drawString(font, Component.translatable("ringrealms.plan.hud_title", last.name()), x, y, GOLD);
        y += 12;
        if (!last.lock().getString().isEmpty()) {
            for (FormattedCharSequence l : font.split(last.lock(), WIDTH)) {
                g.drawString(font, l, x, y, BAD);
                y += 10;
            }
        }
        for (PlaqueView.Req r : last.reqs()) {
            y = line(g, font, r.ok() ? "✔" : "✖", r.ok() ? GOOD : BAD, r.text(), r.ok() ? TEXT : BAD, x, y);
            if (!r.ok() && !r.fix().getString().isEmpty()) {
                y = line(g, font, "→", GOLD, r.fix(), GOLD, x + 8, y);
            }
        }
        boolean all = last.lock().getString().isEmpty() && !last.reqs().isEmpty()
                && last.reqs().stream().allMatch(PlaqueView.Req::ok);
        g.drawString(font, Component.translatable(all ? "ringrealms.plan.hud_ready" : "ringrealms.plan.hud_hint"),
                x, y + 2, all ? GOOD : 0xFF9A9486);
    }

    private static int measure(Font font) {
        int n = font.split(last.lock(), WIDTH).size() * 10 + 12;
        for (PlaqueView.Req r : last.reqs()) {
            n += font.split(r.text(), WIDTH - 11).size() * 10 + 1;
            if (!r.ok() && !r.fix().getString().isEmpty()) {
                n += font.split(r.fix(), WIDTH - 19).size() * 10 + 1;
            }
        }
        return n;
    }

    private static int line(GuiGraphics g, Font font, String mark, int markColor, Component text, int color, int x,
            int y) {
        g.drawString(font, mark, x, y, markColor);
        for (FormattedCharSequence l : font.split(text, WIDTH - 11 - (x - 6))) {
            g.drawString(font, l, x + 11, y, color);
            y += 10;
        }
        return y + 1;
    }
}
