package com.porcupinestudios.tardisrb.creature.vashta.library.client;

import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** What one of the Library's machines says, on an old green reading screen, and the answers under it. */
final class PageScreen extends Screen {
    private static final int WIDTH = 280;
    private LibraryNet.Page page;
    private int ticks;

    private PageScreen(LibraryNet.Page page) {
        super(page.title());
        this.page = page;
    }

    static void show(LibraryNet.Page page) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof PageScreen s && s.page.at().equals(page.at())) {
            s.page = page;
            s.ticks = 0;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new PageScreen(page));
        }
    }

    private int said() {
        return font.split(page.said(), WIDTH - 28).size() * 11;
    }

    private int tall() {
        return 40 + Math.max(33, said()) + page.options().size() * 20 + 8;
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return Math.max(4, (height - tall()) / 2);
    }

    @Override
    protected void init() {
        int y = top() + 36 + Math.max(33, said());
        for (LibraryNet.Option o : page.options()) {
            addRenderableWidget(Button.builder(o.text(), b -> PacketDistributor.sendToServer(
                    new LibraryNet.Choose(page.at(), o.id()))).bounds(left() + 12, y, WIDTH - 24, 18).build()).active =
                    o.open();
            y += 20;
        }
    }

    @Override
    public void tick() {
        ticks++;
        if (minecraft.player.distanceToSqr(page.at().getCenter()) > 64) {
            onClose();
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.renderBackground(g, mouseX, mouseY, partial);
        int x = left(), y = top(), h = tall();
        g.fill(x, y, x + WIDTH, y + h, 0xF0101A17);
        g.renderOutline(x, y, WIDTH, h, 0xFF8A6A34);
        g.renderOutline(x + 2, y + 2, WIDTH - 4, h - 4, 0xFF2F4B42);
        for (int row = y + 4; row < y + h - 3; row += 3) {
            g.fill(x + 3, row, x + WIDTH - 3, row + 1, 0x18000000);
        }
        g.drawString(font, title, x + 12, y + 10, 0xFFD9B871, false);
        g.fill(x + 12, y + 21, x + WIDTH - 12, y + 22, 0xFF2F4B42);
        int left = ticks * 3;
        int line = y + 28;
        for (FormattedCharSequence row : font.split(page.said(), WIDTH - 28)) {
            int[] shown = {left};
            int[] all = {0};
            row.accept((i, style, c) -> {
                all[0]++;
                return true;
            });
            FormattedCharSequence part = sink -> row.accept((i, style, c) -> shown[0]-- > 0 && sink.accept(i, style, c));
            g.drawString(font, part, x + 14, line, 0xFF9FD8C0, false);
            left -= all[0];
            line += 11;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
