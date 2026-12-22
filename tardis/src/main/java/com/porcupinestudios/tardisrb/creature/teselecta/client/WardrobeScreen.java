package com.porcupinestudios.tardisrb.creature.teselecta.client;

import com.porcupinestudios.ringbearer.api.disguise.Disguise;
import com.porcupinestudios.ringbearer.api.disguise.Puppets;
import com.porcupinestudios.tardisrb.creature.teselecta.Teselecta;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaNet;
import com.porcupinestudios.tardisrb.creature.teselecta.TeselectaNet.Order;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/** The wardrobe: every shape the machine remembers, standing in a grid. Click one to wear it, right-click to forget it. */
final class WardrobeScreen extends Screen {
    private static final int CELL_W = 58;
    private static final int CELL_H = 72;

    private record Entry(int index, Disguise shape, @Nullable LivingEntity body, String name) {}

    private final List<Entry> all = new ArrayList<>();
    private List<Entry> shown = List.of();
    private final Teselecta.Autopilot autopilot;
    private EditBox search;
    private int page;

    private WardrobeScreen(TeselectaNet.Wardrobe w) {
        super(Component.translatable("teselecta.wardrobe"));
        autopilot = Teselecta.Autopilot.values()[Math.floorMod(w.autopilot(), Teselecta.Autopilot.values().length)];
        for (int i = w.shapes().size() - 1; i >= 0; i--) { // the newest first
            Disguise d = w.shapes().get(i);
            LivingEntity body = Puppets.make(Minecraft.getInstance().level, d);
            String name = d.name().map(Component::getString).orElse(body == null ? d.type().getPath()
                    : body.getName().getString());
            all.add(new Entry(i, d, body, name));
        }
    }

    static void show(TeselectaNet.Wardrobe w) {
        WardrobeScreen s = new WardrobeScreen(w);
        if (Minecraft.getInstance().screen instanceof WardrobeScreen old) {
            s.page = old.page;
        }
        Minecraft.getInstance().setScreen(s);
    }

    private int columns() {
        return Math.max(3, (width - 60) / CELL_W);
    }

    private int rows() {
        return Math.max(1, (height - 84) / CELL_H);
    }

    private int left() {
        return (width - columns() * CELL_W) / 2;
    }

    @Override
    protected void init() {
        String typed = search == null ? "" : search.getValue();
        search = new EditBox(font, width / 2 - 70, 24, 140, 16, Component.translatable("teselecta.wardrobe.search"));
        search.setHint(Component.translatable("teselecta.wardrobe.search"));
        search.setValue(typed);
        search.setResponder(s -> filter());
        addRenderableWidget(search);
        int y = height - 26;
        addRenderableWidget(Button.builder(Component.translatable("teselecta.wardrobe.own_form"), b -> wear(-1))
                .bounds(width / 2 - 154, y, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("teselecta.wardrobe.autopilot",
                Component.translatable("teselecta.autopilot." + autopilot.name().toLowerCase(Locale.ROOT))),
                b -> TeselectaClient.order(Order.AUTOPILOT, 0)).bounds(width / 2 - 50, y, 140, 20).build());
        addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1)).bounds(width / 2 + 94, y, 28, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1)).bounds(width / 2 + 126, y, 28, 20)
                .build());
        filter();
    }

    private void filter() {
        String s = search.getValue().toLowerCase(Locale.ROOT);
        shown = all.stream().filter(e -> e.name.toLowerCase(Locale.ROOT).contains(s)).toList();
        turn(0);
    }

    private void turn(int by) {
        int pages = Math.max(1, (shown.size() + columns() * rows() - 1) / (columns() * rows()));
        page = Math.floorMod(page + by, pages);
    }

    private void wear(int index) {
        TeselectaClient.order(Order.SHAPE, index);
        onClose();
    }

    @Nullable
    private Entry at(double mx, double my) {
        int c = (int) Math.floor((mx - left()) / CELL_W);
        int r = (int) Math.floor((my - 48) / CELL_H);
        int i = page * columns() * rows() + r * columns() + c;
        return c >= 0 && c < columns() && r >= 0 && r < rows() && i < shown.size() ? shown.get(i) : null;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawCenteredString(font, title, width / 2, 10, 0xFF45E8D2);
        if (shown.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("teselecta.wardrobe.empty"), width / 2, height / 2,
                    0xFFB8C8C8);
        }
        Entry over = at(mx, my);
        int from = page * columns() * rows();
        for (int i = from; i < Math.min(shown.size(), from + columns() * rows()); i++) {
            Entry e = shown.get(i);
            int x = left() + (i - from) % columns() * CELL_W;
            int y = 48 + (i - from) / columns() * CELL_H;
            g.fill(x + 2, y + 2, x + CELL_W - 2, y + CELL_H - 2, e == over ? 0xC01B4A4A : 0xA00B1618);
            g.fill(x + 2, y + 2, x + CELL_W - 2, y + 3, e == over ? 0xFF45E8D2 : 0xFF2A5554);
            if (e.body != null) {
                float big = Math.max(e.body.getBbHeight(), e.body.getBbWidth() * 1.2F);
                int scale = (int) Math.min(26, 46 / Math.max(0.6F, big));
                InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 4, y + 5, x + CELL_W - 4,
                        y + CELL_H - 14, scale, 0.0625F, mx, my, e.body);
            }
            String name = font.plainSubstrByWidth(e.name, CELL_W - 8);
            g.drawCenteredString(font, name, x + CELL_W / 2, y + CELL_H - 12, 0xFFD6F5F0);
        }
        if (over != null) {
            g.renderTooltip(font, List.of(Component.literal(over.name), Component.translatable(
                    "teselecta.wardrobe.hint").withStyle(net.minecraft.ChatFormatting.GRAY)), java.util.Optional.empty(),
                    mx, my);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) {
            return true;
        }
        Entry e = at(mx, my);
        if (e == null) {
            return false;
        }
        if (button == 0) {
            wear(e.index);
        } else if (button == 1) {
            TeselectaClient.order(Order.FORGET, e.index);
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
