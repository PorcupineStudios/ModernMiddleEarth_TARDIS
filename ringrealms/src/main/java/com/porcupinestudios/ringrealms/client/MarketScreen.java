package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.net.MarketView;
import com.porcupinestudios.ringrealms.net.RRNet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A colony's market: every good in its stores and the player's pack, with the colony's prices; the player buys,
 * sells, gives and (when a policy allows the lord) takes. Click a row to pick it, then an amount and an action.
 */
public class MarketScreen extends Screen {
    private static final int BG = 0xE0101418;
    private static final int TEXT = 0xFFE8E2D0;
    private static final int DIM = 0xFF9A9486;
    private static final int GOOD = 0xFF7FD07F;
    private static final int BAD = 0xFFE07060;
    private static final int GOLD = 0xFFE8C060;
    private static final int PANEL = 0xFF5A5040;
    private static final int ROW = 18;
    private static final int[] AMOUNTS = {1, 8, 64};

    private MarketView view;
    private ResourceLocation selected;
    private int amount = 1;
    private int scroll;
    private int left;
    private int top;
    private int w;
    private int h;

    public MarketScreen(MarketView view) {
        super(Component.translatable("ringrealms.market.title"));
        this.view = view;
    }

    public BlockPos plaque() {
        return view.plaque();
    }

    public void update(MarketView v) {
        this.view = v;
        rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void send(String action) {
        PacketDistributor.sendToServer(new RRNet.MarketActionPayload(view.colony(), view.plaque(), action,
                selected == null ? ResourceLocation.withDefaultNamespace("air") : selected, amount));
    }

    private MarketView.Row row() {
        return selected == null ? null
                : view.rows().stream().filter(r -> r.item().equals(selected)).findFirst().orElse(null);
    }

    private int listTop() {
        return top + 56;
    }

    private int listRows() {
        return Math.max(1, (top + h - 54 - listTop()) / ROW);
    }

    @Override
    protected void init() {
        w = Math.min(width - 20, 340);
        h = Math.min(height - 16, 260);
        left = (width - w) / 2;
        top = (height - h) / 2;
        int y = top + h - 48;
        int x = left + 8;
        for (int a : AMOUNTS) {
            Button b = Button.builder(Component.literal("×" + a).withColor(a == amount ? GOLD : TEXT), btn -> {
                amount = a;
                rebuildWidgets();
            }).bounds(x, y, 30, 18).build();
            addRenderableWidget(b);
            x += 32;
        }
        MarketView.Row r = row();
        boolean open = view.closed().isEmpty();
        x = left + 108;
        int bw = (left + w - 8 - x - 9) / 4;
        Button buy = Button.builder(Component.translatable("ringrealms.market.buy"), b -> send("buy"))
                .bounds(x, y, bw, 18).build();
        buy.active = open && r != null && r.stock() >= amount;
        Button sell = Button.builder(Component.translatable("ringrealms.market.sell"), b -> send("sell"))
                .bounds(x + (bw + 3), y, bw, 18).build();
        sell.active = open && r != null && r.have() >= amount;
        Button give = Button.builder(Component.translatable("ringrealms.market.donate"), b -> send("donate"))
                .bounds(x + 2 * (bw + 3), y, bw, 18).build();
        give.active = view.donate() && r != null && r.have() >= amount;
        Button take = Button.builder(Component.translatable("ringrealms.market.take"), b -> send("take"))
                .bounds(x + 3 * (bw + 3), y, bw, 18).build();
        take.active = view.owner() && r != null && r.mayTake() >= amount;
        addRenderableWidget(buy);
        addRenderableWidget(sell);
        addRenderableWidget(give);
        if (view.owner() && !view.take().equals("pay")) {
            addRenderableWidget(take);
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + w - 58, top + h - 24, 50, 18).build());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (mx >= left + 8 && mx < left + w - 8 && my >= listTop() && my < listTop() + listRows() * ROW) {
            int i = scroll + (int) ((my - listTop()) / ROW);
            if (i < view.rows().size()) {
                selected = view.rows().get(i).item();
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int max = Math.max(0, view.rows().size() - listRows());
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(dy)));
        return true;
    }

    private static String price(double p) {
        if (p >= 100) {
            return Long.toString(Math.round(p));
        }
        return String.format(Locale.ROOT, p >= 10 ? "%.1f" : "%.2f", p);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(left, top, left + w, top + h, BG);
        g.fill(left, top + 52, left + w, top + 53, PANEL);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.drawString(font, Component.translatable("ringrealms.market.of", view.colonyName()), left + 8, top + 7, GOLD);
        String money;
        if (view.barter()) {
            money = Component.translatable("ringrealms.market.barter", Math.round(view.credit())).getString();
        } else if (view.currency().isEmpty()) {
            money = Component.translatable("ringrealms.market.no_currency").getString();
        } else {
            money = Component.translatable("ringrealms.market.money", view.currency(), view.treasury(), view.purse())
                    .getString();
            if (view.coinWorth() < 0.999) {
                money += "  " + Component.translatable("ringrealms.market.debased",
                        Math.round(view.coinWorth() * 100)).getString();
            }
        }
        g.drawString(font, money, left + 8, top + 19, TEXT);
        String rules = Component.translatable("ringrealms.market.take_" + view.take()).getString()
                + (view.donate() ? "" : "  " + Component.translatable("ringrealms.market.no_gifts").getString());
        g.drawString(font, rules, left + 8, top + 30, DIM);
        int cx = left + 8;
        int colStock = left + w - 200;
        int colHave = left + w - 150;
        int colBuy = left + w - 100;
        int colSell = left + w - 50;
        g.drawString(font, Component.translatable("ringrealms.market.good"), cx + 20, top + 42, DIM);
        g.drawString(font, Component.translatable("ringrealms.market.stock"), colStock, top + 42, DIM);
        g.drawString(font, Component.translatable("ringrealms.market.have"), colHave, top + 42, DIM);
        g.drawString(font, Component.translatable("ringrealms.market.buy_price"), colBuy, top + 42, DIM);
        g.drawString(font, Component.translatable("ringrealms.market.sell_price"), colSell, top + 42, DIM);
        List<MarketView.Row> rows = view.rows();
        int y = listTop();
        for (int i = scroll; i < rows.size() && i < scroll + listRows(); i++) {
            MarketView.Row r = rows.get(i);
            boolean sel = r.item().equals(selected);
            boolean hover = mx >= left + 8 && mx < left + w - 8 && my >= y && my < y + ROW;
            g.fill(left + 8, y, left + w - 8, y + ROW - 1, sel ? 0xFF33302A : hover ? 0xFF2A2C30 : 0xFF23252A);
            g.renderItem(r.stack(), cx + 1, y);
            String name = r.stack().getHoverName().getString();
            int room = colStock - cx - 24;
            g.drawString(font, font.plainSubstrByWidth(name, room), cx + 20, y + 5, TEXT);
            g.drawString(font, Integer.toString(r.stock()), colStock, y + 5, r.stock() > 0 ? TEXT : DIM);
            g.drawString(font, Integer.toString(r.have()), colHave, y + 5, r.have() > 0 ? TEXT : DIM);
            g.drawString(font, price(r.buy()), colBuy, y + 5, GOLD);
            g.drawString(font, price(r.sell()), colSell, y + 5, GOOD);
            y += ROW;
        }
        if (rows.size() > listRows()) {
            g.drawString(font, (scroll + 1) + "-" + Math.min(rows.size(), scroll + listRows()) + " / " + rows.size(),
                    left + 8, top + h - 26, DIM);
        }
        String line = !view.message().isEmpty() ? view.message() : view.closed();
        if (!line.isEmpty()) {
            boolean bad = !view.ok() || view.message().isEmpty();
            g.drawString(font, font.plainSubstrByWidth(line, w - 80), left + 8, top + h - 14, bad ? BAD : GOOD);
        }
        MarketView.Row r = row();
        if (r != null && r.mayTake() > 0 && view.take().equals("tithe")) {
            g.drawString(font, Component.translatable("ringrealms.market.tithe_left", r.mayTake()), left + 108,
                    top + h - 26, DIM);
        }
    }
}
