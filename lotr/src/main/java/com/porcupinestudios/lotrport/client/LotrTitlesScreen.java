package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.progress.TitleNet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * LOTR's title screen (LOTRGuiTitles): your current title, the list of titles (earned ones bright, the rest grey,
 * hover for how each is earned), and once you click one, its colour boxes. Select wears the title in the colour
 * picked; Remove takes it off. The server checks every pick.
 */
public class LotrTitlesScreen extends Screen {
    private static final int W = 256;
    private static final int H = 220;
    private static final int ROWS = 12;
    private static final int ROW_H = 12;
    private static final int BOX = 8;
    private static final int BOX_GAP = 4;

    private TitleNet.TitleList data;
    private String selected = "";
    private ChatFormatting color = ChatFormatting.WHITE;
    private float scroll;
    private boolean dragging;
    private int left;
    private int top;
    private Button select;
    private Button remove;

    private LotrTitlesScreen(TitleNet.TitleList data) {
        super(Component.translatableWithFallback("lotr.gui.titles.title", "Titles"));
        this.data = data;
        this.selected = data.current();
        ChatFormatting c = ChatFormatting.getByName(data.color());
        if (c != null && c.isColor()) {
            color = c;
        }
    }

    /** From the server: opens the screen, or refreshes it if it is open. */
    public static void show(TitleNet.TitleList list) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof LotrTitlesScreen open) {
            open.data = list;
        } else if (list.open()) {
            mc.setScreen(new LotrTitlesScreen(list));
        }
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(16, (height - H) / 2);
        select = addRenderableWidget(Button.builder(Component.translatableWithFallback("lotr.gui.titles.select",
                "Select Title"), b -> PacketDistributor.sendToServer(new TitleNet.Select(selected, color.getName())))
                .bounds(left + W / 2 - 100, top + 216 - 20, 96, 20).build());
        remove = addRenderableWidget(Button.builder(Component.translatableWithFallback("lotr.gui.titles.remove",
                "Remove Title"), b -> PacketDistributor.sendToServer(new TitleNet.Select("", "")))
                .bounds(left + W / 2 + 4, top + 216 - 20, 96, 20).build());
        addRenderableWidget(LotrWidgets.menuReturn(left, top, H));
    }

    private TitleNet.Entry entry(String id) {
        for (TitleNet.Entry e : data.titles()) {
            if (e.id().equals(id)) {
                return e;
            }
        }
        return null;
    }

    private List<ChatFormatting> colors() {
        List<ChatFormatting> out = new ArrayList<>();
        for (ChatFormatting f : ChatFormatting.values()) {
            if (f.isColor()) {
                out.add(f);
            }
        }
        return out;
    }

    private int firstRow() {
        int extra = Math.max(0, data.titles().size() - ROWS);
        return Math.round(scroll * extra);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int cx = left + W / 2;
        g.drawCenteredString(font, title, cx, top - 12, 0xFFFFFF);
        TitleNet.Entry worn = entry(data.current());
        ChatFormatting wornColor = ChatFormatting.getByName(data.color());
        Component wornName = worn == null
                ? Component.translatableWithFallback("lotr.gui.titles.currentTitle.none", "None")
                : worn.name().copy().withStyle(wornColor != null && wornColor.isColor() ? wornColor
                        : ChatFormatting.GOLD);
        g.drawCenteredString(font, Component.translatableWithFallback("lotr.gui.titles.currentTitle",
                "Current title: %s", wornName), cx, top + 4, 0xFFFFFF);

        int listTop = top + 22;
        g.vLine(cx - 70, listTop - 2, listTop + ROW_H * ROWS, 0x99FFFFFF);
        g.vLine(cx + 69, listTop - 2, listTop + ROW_H * ROWS, 0x99FFFFFF);
        TitleNet.Entry hovered = null;
        int first = firstRow();
        for (int i = 0; i < ROWS && first + i < data.titles().size(); i++) {
            TitleNet.Entry e = data.titles().get(first + i);
            int y = listTop + i * ROW_H;
            Component name = e.name();
            if (e.id().equals(data.current())) {
                name = Component.literal("[").append(name).append("]");
            }
            int w = font.width(name);
            boolean over = mouseX >= cx - w / 2 && mouseX < cx + w / 2 && mouseY >= y && mouseY < y + 9;
            if (over) {
                hovered = e;
            }
            int c = e.unlocked() ? (over ? 0xFFFFA0 : 0xFFFFFF) : (over ? 0xBBBBBB : 0x777777);
            if (e.id().equals(selected)) {
                c = 0xFFD700;
            }
            g.drawCenteredString(font, name, cx, y, c);
        }
        // the scroll bar
        if (data.titles().size() > ROWS) {
            int barX = cx + 76;
            int barH = ROW_H * ROWS;
            int knob = 17;
            g.fill(barX, listTop, barX + 6, listTop + barH, 0x40FFFFFF);
            int ky = listTop + Math.round(scroll * (barH - knob));
            g.fill(barX, ky, barX + 6, ky + knob, 0xAAFFFFFF);
        }
        // the selected title in its colour, and the colour boxes
        TitleNet.Entry sel = entry(selected);
        if (sel != null) {
            g.drawCenteredString(font, sel.name().copy().withStyle(color), cx, top + 170, 0xFFFFFF);
            List<ChatFormatting> colors = colors();
            int x = cx - (BOX * colors.size() + BOX_GAP * (colors.size() - 1)) / 2;
            int y = top + 182;
            for (ChatFormatting f : colors) {
                boolean over = mouseX >= x && mouseX < x + BOX && mouseY >= y && mouseY < y + BOX;
                int rgb = f.getColor() == null ? 0xFFFFFF : f.getColor();
                int dy = over ? -1 : 0;
                if (f == color) {
                    g.fill(x - 1, y + dy - 1, x + BOX + 1, y + dy + BOX + 1, 0xFFFFFFFF);
                }
                g.fill(x, y + dy, x + BOX, y + dy + BOX, 0xFF000000 | rgb);
                x += BOX + BOX_GAP;
            }
        }
        select.active = sel != null && sel.unlocked()
                && (!selected.equals(data.current()) || !color.getName().equals(data.color()));
        remove.active = !data.current().isEmpty();
        if (hovered != null) {
            List<FormattedCharSequence> lines = font.split(hovered.how(), 200);
            g.renderTooltip(font, lines, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int cx = left + W / 2;
        int listTop = top + 22;
        int first = firstRow();
        for (int i = 0; i < ROWS && first + i < data.titles().size(); i++) {
            TitleNet.Entry e = data.titles().get(first + i);
            int y = listTop + i * ROW_H;
            int w = font.width(e.name()) + 12;
            if (e.unlocked() && mx >= cx - w / 2 && mx < cx + w / 2 && my >= y && my < y + 9) {
                selected = e.id();
                return true;
            }
        }
        if (entry(selected) != null) {
            List<ChatFormatting> colors = colors();
            int x = cx - (BOX * colors.size() + BOX_GAP * (colors.size() - 1)) / 2;
            int y = top + 182;
            for (ChatFormatting f : colors) {
                if (mx >= x && mx < x + BOX && my >= y - 1 && my < y + BOX) {
                    color = f;
                    return true;
                }
                x += BOX + BOX_GAP;
            }
        }
        int barX = cx + 76;
        if (data.titles().size() > ROWS && mx >= barX && mx < barX + 6 && my >= listTop
                && my < listTop + ROW_H * ROWS) {
            dragging = true;
            dragTo(my);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    private void dragTo(double my) {
        int listTop = top + 22;
        scroll = Mth.clamp((float) ((my - listTop - 8) / (ROW_H * ROWS - 17)), 0f, 1f);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging) {
            dragTo(my);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int extra = data.titles().size() - ROWS;
        if (extra > 0) {
            scroll = Mth.clamp(scroll - (float) dy / extra, 0f, 1f);
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (LotrClient.MENU_KEY.matches(key, scan)) {
            minecraft.setScreen(new LotrMenuScreen());
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
