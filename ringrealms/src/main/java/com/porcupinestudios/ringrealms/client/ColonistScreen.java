package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.menu.ColonistMenu;
import com.porcupinestudios.ringrealms.net.ColonistView;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * A colonist's screen: Overview, Needs, Skills, Social and Inventory tabs. The data tabs draw the menu's
 * {@link ColonistView} (refreshed every second); the Inventory tab shows the slots, with the body turning to follow
 * the mouse beside them.
 */
public class ColonistScreen extends AbstractContainerScreen<ColonistMenu> {
    private static final String[] TABS = {"overview", "needs", "skills", "social", "inventory"};
    private static final int BG = 0xF0101418;
    private static final int EDGE = 0xFF4A4436;
    private static final int PANEL = 0xC0202830;
    private static final int SLOT = 0xFF1A1E24;
    private static final int SLOT_EDGE = 0xFF3A3A3A;
    private static final int TEXT = 0xFFE8E2D0;
    private static final int DIM = 0xFF9A9486;
    private static final int GOOD = 0xFF7FD07F;
    private static final int BAD = 0xFFE07060;
    private static final int MID = 0xFFE0C060;
    private static final int GOLD = 0xFFE8C060;
    private static final int TAB_H = 18;

    private int tab;
    private int scroll;

    public ColonistScreen(ColonistMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = ColonistMenu.WIDTH;
        imageHeight = ColonistMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        // room for the tabs above, but never pushed off the bottom of a short window (GUI scale 3 at 720p)
        topPos = Math.max(TAB_H, Math.min(Math.max(TAB_H + 2, topPos), height - imageHeight));
        menu.showSlots = TABS[tab].equals("inventory");
    }

    private ColonistView.Head head() {
        return menu.view.head();
    }

    private ColonistView.Lists lists() {
        return menu.view.lists();
    }

    private LivingEntity body() {
        return minecraft != null && minecraft.level != null
                && minecraft.level.getEntity(menu.entityId) instanceof LivingEntity e ? e : null;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("ringrealms.colonist." + key, args);
    }

    // ---- frame

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos;
        int y = topPos;
        // tabs over the top edge
        int tw = imageWidth / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + i * tw;
            boolean on = i == tab;
            boolean over = mx >= tx && mx < tx + tw - 2 && my >= y - TAB_H && my < y;
            g.fill(tx, y - TAB_H, tx + tw - 2, y + (on ? 1 : 0), on ? BG : over ? 0xE0283038 : 0xD0181C22);
            g.renderOutline(tx, y - TAB_H, tw - 2, TAB_H + (on ? 1 : 0), on ? EDGE : 0xFF2E2C26);
            Component label = Component.translatable("ringrealms.colonist.tab." + TABS[i]);
            g.drawString(font, label, tx + (tw - 2 - font.width(label)) / 2, y - TAB_H + 5, on ? GOLD : DIM, false);
        }
        g.fill(x, y, x + imageWidth, y + imageHeight, BG);
        g.renderOutline(x, y, imageWidth, imageHeight, EDGE);
        if (TABS[tab].equals("overview")) {
            // their portrait, under their condition
            LivingEntity body = body();
            int px0 = x + imageWidth / 2 + 4;
            int px1 = x + imageWidth - 8;
            int py0 = y + 100;
            int py1 = y + imageHeight - 8;
            g.fill(px0, py0, px1, py1, PANEL);
            if (body != null) {
                ColonistRenderer.portrait = true;
                InventoryScreen.renderEntityInInventoryFollowsMouse(g, px0, py0, px1, py1, 42, 0.0625f, mx, my, body);
                ColonistRenderer.portrait = false;
            }
        }
        if (menu.showSlots) {
            for (Slot s : menu.slots) {
                g.fill(x + s.x - 1, y + s.y - 1, x + s.x + 17, y + s.y + 17, SLOT_EDGE);
                g.fill(x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, SLOT);
            }
            // the body, turning to the mouse, between the armour and the hands
            LivingEntity body = body();
            int bx0 = x + ColonistMenu.ARMOR_X + 22;
            int bx1 = x + ColonistMenu.HANDS_X - 4;
            g.fill(bx0, y + ColonistMenu.GEAR_Y - 1, bx1, y + ColonistMenu.GEAR_Y + 71, PANEL);
            if (body != null) {
                ColonistRenderer.portrait = true;
                InventoryScreen.renderEntityInInventoryFollowsMouse(g, bx0, y + ColonistMenu.GEAR_Y - 1, bx1,
                        y + ColonistMenu.GEAR_Y + 71, 30, 0.0625f, mx, my, body);
                ColonistRenderer.portrait = false;
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, GOLD, false);
        Component sub = Component.literal(head().race() + " · " + t("age", head().age()).getString());
        g.drawString(font, sub, imageWidth - 8 - font.width(sub), 6, DIM, false);
        switch (TABS[tab]) {
            case "overview" -> overview(g);
            case "needs" -> needs(g);
            case "skills" -> skills(g);
            case "social" -> social(g);
            default -> inventory(g);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int tw = imageWidth / TABS.length;
        if (my >= topPos - TAB_H && my < topPos && mx >= leftPos && mx < leftPos + tw * TABS.length) {
            int i = (int) ((mx - leftPos) / tw);
            if (i != tab) {
                tab = i;
                scroll = 0;
                menu.showSlots = TABS[tab].equals("inventory");
                if (minecraft != null) {
                    minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance
                            .forUI(net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, 1));
                }
            }
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll = Math.max(0, scroll - (int) Math.signum(sy));
        return true;
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int left, int top, int button) {
        // the tabs are part of the screen
        return super.hasClickedOutside(mx, my, left, top, button) && !(my >= top - TAB_H && my < top
                && mx >= left && mx < left + imageWidth);
    }

    // ---- drawing helpers (coordinates inside the panel)

    private void bar(GuiGraphics g, int x, int y, int width, double v, double max) {
        double f = Math.max(0, Math.min(1, v / Math.max(1e-6, max)));
        g.fill(x, y, x + width, y + 5, 0xFF303030);
        int c = f < 0.25 ? BAD : f < 0.5 ? MID : GOOD;
        g.fill(x, y, x + (int) (width * f), y + 5, c);
    }

    private int section(GuiGraphics g, Component title, int x, int y) {
        g.drawString(font, title, x, y, GOLD, false);
        return y + 12;
    }

    private int line(GuiGraphics g, Component label, String value, int x, int y, int width, int color) {
        g.drawString(font, label, x, y, DIM, false);
        String v = font.plainSubstrByWidth(value, width - font.width(label) - 6);
        g.drawString(font, v, x + width - font.width(v), y, color, false);
        return y + 11;
    }

    private static String pct(double v) {
        return Math.round(v) + "%";
    }

    private static String signed(double v) {
        long r = Math.round(v);
        return (r > 0 ? "+" : "") + r;
    }

    /** A small arrow at a list's foot when it goes on below (scroll to see the rest). */
    private void more(GuiGraphics g, int shown, int total, int x, int y) {
        if (scroll + shown < total) {
            g.drawString(font, "\u25BC", x, y, DIM, false);
        }
    }

    private int listRows(int y) {
        return (imageHeight - 8 - y) / 11;
    }

    // ---- tabs

    private void overview(GuiGraphics g) {
        ColonistView.Head h = head();
        int x = 8;
        int w = imageWidth / 2 - 14;
        int y = section(g, t("about"), x, 22);
        y = line(g, t("job"), h.job().isEmpty() ? t("idle").getString() : h.job(), x, y, w, TEXT);
        y = line(g, t("home"), h.home().isEmpty() ? t("homeless").getString() : h.home(), x, y, w,
                h.home().isEmpty() ? BAD : TEXT);
        y = line(g, t("colony"), h.colony(), x, y, w, TEXT);
        y = line(g, t("doing"), t("activity." + h.activity()).getString(), x, y, w, TEXT);
        y = line(g, t("status"), t("status." + h.status()).getString(), x, y, w,
                h.status().equals("free") ? TEXT : BAD);
        y = line(g, t("state"), t("state." + h.state()).getString(), x, y, w,
                h.state().equals("ok") || h.state().equals("inspired") ? GOOD : BAD);
        if (h.starvation() > 0) {
            y = line(g, t("starving"), t("starvation." + Math.min(4, h.starvation())).getString(), x, y, w, BAD);
        }

        int x2 = imageWidth / 2 + 4;
        int y2 = section(g, t("condition"), x2, 22);
        g.drawString(font, t("health"), x2, y2, DIM, false);
        bar(g, x2 + 52, y2 + 2, w - 82, h.health(), 100);
        g.drawString(font, pct(h.health()), x2 + w - 26, y2, TEXT, false);
        y2 += 12;
        g.drawString(font, t("mood"), x2, y2, DIM, false);
        bar(g, x2 + 52, y2 + 2, w - 82, h.mood(), 100);
        g.drawString(font, pct(h.mood()), x2 + w - 26, y2, TEXT, false);
        y2 += 14;
        y2 = line(g, t("morality"), String.format(Locale.ROOT, "%+.1f", h.morality()), x2, y2, w,
                h.morality() < -2 ? BAD : h.morality() > 2 ? GOOD : TEXT);
        y2 = line(g, t("acclimation"), pct(h.acclimation() * 100), x2, y2, w, TEXT);

        // the strongest of what they feel, the whole list on the Needs tab
        int y3 = section(g, t("on_their_mind"), x, Math.max(y, y2) + 8);
        List<ColonistView.Row> th = lists().thoughts();
        if (th.isEmpty()) {
            g.drawString(font, t("nothing_on_their_mind"), x, y3, DIM, false);
        }
        List<ColonistView.Row> strongest = th.stream()
                .sorted((a, b) -> Double.compare(Math.abs(b.value()), Math.abs(a.value()))).limit(listRows(y3)).toList();
        for (ColonistView.Row r : strongest) {
            y3 = line(g, Component.literal(font.plainSubstrByWidth(r.name(), w - 26)), signed(r.value()), x, y3, w,
                    r.value() < 0 ? BAD : GOOD);
        }
    }

    private void needs(GuiGraphics g) {
        int x = 8;
        int w = imageWidth - 16;
        int y = section(g, t("needs"), x, 22);
        for (ColonistView.Row n : lists().needs()) {
            g.drawString(font, font.plainSubstrByWidth(n.name(), 76), x, y, DIM, false);
            bar(g, x + 80, y + 2, w - 124, n.value(), 100);
            String v = pct(n.value());
            g.drawString(font, v, x + w - 10 - font.width(v), y, TEXT, false);
            // falling or rising
            g.drawString(font, n.extra() < -0.01 ? "\u2193" : n.extra() > 0.01 ? "\u2191" : "", x + w - 6, y,
                    n.extra() < 0 ? BAD : GOOD, false);
            y += 12;
        }
        List<ColonistView.Row> th = lists().thoughts();
        double sum = th.stream().mapToDouble(ColonistView.Row::value).sum();
        int y2 = y + 6;
        g.drawString(font, t("thoughts"), x, y2, GOLD, false);
        Component total = t("mood_total", pct(head().mood()), signed(sum));
        g.drawString(font, total, x + w - font.width(total), y2, DIM, false);
        y2 += 12;
        if (th.isEmpty()) {
            g.drawString(font, t("nothing_on_their_mind"), x, y2, DIM, false);
        }
        int rows = listRows(y2);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, th.size() - rows)));
        for (int i = scroll; i < th.size() && i < scroll + rows; i++) {
            ColonistView.Row r = th.get(i);
            y2 = line(g, Component.literal(font.plainSubstrByWidth(r.name(), w - 30)), signed(r.value()), x, y2, w,
                    r.value() < 0 ? BAD : GOOD);
        }
        more(g, rows, th.size(), x + w - 6, imageHeight - 10);
    }

    private void skills(GuiGraphics g) {
        int x = 8;
        int w = imageWidth * 3 / 5 - 12;
        int y = section(g, t("skills"), x, 22);
        List<ColonistView.Row> sk = lists().skills();
        if (sk.isEmpty()) {
            g.drawString(font, t("no_skills"), x, y, DIM, false);
        }
        int rows = (imageHeight - 8 - y) / 12;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, sk.size() - rows)));
        for (int i = scroll; i < sk.size() && i < scroll + rows; i++) {
            ColonistView.Row r = sk.get(i);
            g.drawString(font, font.plainSubstrByWidth(r.name(), 64), x, y, TEXT, false);
            // passion: one or two flames
            String flames = "✦".repeat((int) r.extra());
            g.drawString(font, flames, x + 66, y, 0xFFE89040, false);
            bar(g, x + 82, y + 2, w - 106, r.value(), lists().skillMax());
            String v = String.valueOf(Math.round(r.value()));
            g.drawString(font, v, x + w - font.width(v), y, TEXT, false);
            y += 12;
        }
        more(g, rows, sk.size(), x + w - 6, imageHeight - 10);
        int x2 = imageWidth * 3 / 5 + 4;
        int w2 = imageWidth - x2 - 8;
        int y2 = section(g, t("stats"), x2, 22);
        for (Map.Entry<String, Integer> e : lists().stats().entrySet()) {
            g.drawString(font, e.getKey(), x2, y2, DIM, false);
            String v = String.valueOf(e.getValue());
            g.drawString(font, v, x2 + w2 - font.width(v), y2, TEXT, false);
            y2 += 10;
            bar(g, x2, y2, w2, e.getValue(), lists().statMax());
            y2 += 9;
        }
        y2 += 4;
        for (FormattedCharSequence l : font.split(t("passion_key"), w2)) {
            g.drawString(font, l, x2, y2, DIM, false);
            y2 += 9;
        }
    }

    private void social(GuiGraphics g) {
        int x = 8;
        int w = imageWidth / 2 - 14;
        int y = section(g, t("traits"), x, 22);
        if (lists().traits().isEmpty()) {
            g.drawString(font, t("no_traits"), x, y, DIM, false);
            y += 11;
        }
        for (ColonistView.Trait tr : lists().traits()) {
            g.drawString(font, tr.name(), x, y, TEXT, false);
            y += 10;
            for (FormattedCharSequence l : font.split(Component.literal(tr.effects()), w)) {
                if (y > imageHeight - 20) {
                    break;
                }
                g.drawString(font, l, x + 4, y, DIM, false);
                y += 9;
            }
            y += 3;
        }
        if (!lists().loot().isEmpty()) {
            y = section(g, t("loot"), x, y + 4);
            for (Map.Entry<String, Integer> e : lists().loot().entrySet()) {
                ResourceLocation id = ResourceLocation.tryParse(e.getKey());
                ItemStack st = id == null ? ItemStack.EMPTY
                        : new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id));
                y = line(g, st.isEmpty() ? Component.literal(e.getKey()) : st.getHoverName(), "x" + e.getValue(), x, y,
                        w, BAD);
            }
        }
        int x2 = imageWidth / 2 + 4;
        int y2 = section(g, t("opinions"), x2, 22);
        List<ColonistView.Row> op = lists().opinions();
        if (op.isEmpty()) {
            g.drawString(font, t("no_one_else"), x2, y2, DIM, false);
        }
        int rows = listRows(y2);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, op.size() - rows)));
        for (int i = scroll; i < op.size() && i < scroll + rows; i++) {
            ColonistView.Row r = op.get(i);
            y2 = line(g, Component.literal(font.plainSubstrByWidth(r.name(), w - 30)), signed(r.value()), x2, y2, w,
                    r.value() < -20 ? BAD : r.value() > 20 ? GOOD : TEXT);
        }
        more(g, rows, op.size(), x2 + w - 6, imageHeight - 10);
    }

    private void inventory(GuiGraphics g) {
        int hx = ColonistMenu.HANDS_X + 20;
        g.drawString(font, t("tool_hand"), hx, ColonistMenu.GEAR_Y + 4, DIM, false);
        g.drawString(font, t("off_hand"), hx, ColonistMenu.GEAR_Y + 22, DIM, false);
        int ty = ColonistMenu.GEAR_Y + 42;
        for (FormattedCharSequence l : font.split(t(menu.canEdit ? "gear_help" : "not_yours"),
                imageWidth - hx - 8)) {
            g.drawString(font, l, hx, ty, menu.canEdit ? DIM : BAD, false);
            ty += 9;
        }
        g.drawString(font, t("pack"), ColonistMenu.PACK_X, ColonistMenu.PACK_Y - 11, GOLD, false);
        g.drawString(font, playerInventoryTitle, ColonistMenu.PLAYER_X, ColonistMenu.PLAYER_Y - 11, GOLD, false);
    }
}
