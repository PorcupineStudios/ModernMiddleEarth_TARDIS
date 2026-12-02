package com.porcupinestudios.tardisrb.client.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** A button in the time screens' style: a rounded card, gold when it is the screen's main action. */
final class Pill {
    int x;
    int y;
    int w;
    final int h;
    Component label;
    final boolean primary;
    boolean enabled = true;
    boolean visible = true;
    final Runnable action;

    Pill(Component label, boolean primary, Runnable action) {
        this.label = label;
        this.primary = primary;
        this.action = action;
        this.h = 18;
    }

    Pill at(int x, int y, int w) {
        this.x = x;
        this.y = y;
        this.w = w;
        return this;
    }

    /** The width its label wants. */
    static int width(Font font, Component label) {
        return font.width(label) + 20;
    }

    boolean over(double mx, double my) {
        return visible && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void render(GuiGraphics g, Font font, int mx, int my) {
        if (!visible) {
            return;
        }
        boolean hover = enabled && over(mx, my);
        if (primary && enabled) {
            TimeUi.panel(g, x + 1, y + 1, x + w - 1, y + h - 1, hover ? 0xFFF2D57A : TimeUi.GOLD, TimeUi.GOLD_DEEP);
            g.drawString(font, label, x + (w - font.width(label)) / 2, y + 5, 0xFF1B1608, false);
        } else {
            TimeUi.panel(g, x + 1, y + 1, x + w - 1, y + h - 1, hover ? TimeUi.RAISED_HOVER : TimeUi.RAISED,
                    hover ? 0xFF3A4458 : TimeUi.EDGE);
            int c = enabled ? TimeUi.TEXT : TimeUi.FAINT;
            g.drawString(font, label, x + (w - font.width(label)) / 2, y + 5, c, false);
        }
    }

    boolean click(double mx, double my) {
        if (enabled && over(mx, my)) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK,
                    1.0F));
            action.run();
            return true;
        }
        return false;
    }
}
