package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.net.JournalLine;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The colony's journal (audit B1): its latest events, newest first, under each year. A screen draws it with
 * {@link #render} where it likes (the colony screen's Overview). It is never put in chat (Aaron, 2026-12-08).
 */
public final class JournalPanel {
    private JournalPanel() {}

    /**
     * Draws the journal in a box, wrapped to its width, from {@code scroll} lines down; returns how many lines it
     * holds in all (for a scroll bar).
     */
    public static int render(GuiGraphics g, Font font, int x, int y, int w, int h, List<JournalLine> journal,
            int scroll) {
        g.drawString(font, Component.translatable("ringrealms.journal.title"), x, y, 0xFFE0C080, false);
        int top = y + 12;
        if (journal.isEmpty()) {
            g.drawString(font, Component.translatable("ringrealms.journal.empty").withStyle(ChatFormatting.GRAY),
                    x, top, 0xFFA0A0A0, false);
            return 0;
        }
        int row = 0;
        int lineH = font.lineHeight + 1;
        int year = Integer.MIN_VALUE;
        for (JournalLine l : journal) {
            List<FormattedCharSequence> parts = new java.util.ArrayList<>();
            if (l.year() != year) {
                year = l.year();
                parts.add(Component.translatable("ringrealms.journal.year", year).withStyle(ChatFormatting.GOLD)
                        .getVisualOrderText());
            }
            parts.addAll(font.split(Component.literal("  ").append(l.text()), w - 4));
            for (FormattedCharSequence p : parts) {
                int ly = top + (row - scroll) * lineH;
                if (row >= scroll && ly + lineH <= y + h) {
                    g.drawString(font, p, x, ly, 0xFFE8E8E8, false);
                }
                row++;
            }
        }
        return row;
    }
}
