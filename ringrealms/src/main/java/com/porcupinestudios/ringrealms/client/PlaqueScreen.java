package com.porcupinestudios.ringrealms.client;

import com.porcupinestudios.ringrealms.net.PlaqueView;
import com.porcupinestudios.ringrealms.net.RRNet;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A Building Plaque's screen: what the building is, who lives and works there, and the owner's controls for it (its
 * name, in use or closed, a worker limit, which races may live there, measure again, forget it).
 */
public class PlaqueScreen extends Screen {
    private static final int BG = 0xE0101418;
    private static final int TEXT = 0xFFE8E2D0;
    private static final int DIM = 0xFF9A9486;
    private static final int GOOD = 0xFF7FD07F;
    private static final int BAD = 0xFFE07060;
    private static final int GOLD = 0xFFE8C060;

    private PlaqueView view;
    private EditBox nameBox;
    private int left;
    private int top;
    private int w;
    private int h;

    public PlaqueScreen(PlaqueView view) {
        super(Component.translatable("block.ringrealms.building_plaque"));
        this.view = view;
    }

    public BlockPos plaque() {
        return view.plaque();
    }

    public void update(PlaqueView v) {
        String typed = nameBox == null ? null : nameBox.getValue();
        boolean renamed = v.name().equals(typed);
        this.view = v;
        rebuildWidgets();
        if (typed != null && nameBox != null && !renamed && !typed.equals(view.name())) {
            nameBox.setValue(typed);
        }
    }

    private void send(String action, String arg) {
        PacketDistributor.sendToServer(new RRNet.PlaqueActionPayload(view.colony(), view.plaque(), action, arg));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        w = Math.min(width - 20, 360);
        h = Math.min(height - 20, 240);
        left = (width - w) / 2;
        top = (height - h) / 2;
        int x = left + 8;
        int y = top + 30;
        int bw = 150;
        nameBox = null;
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.colony"),
                b -> send("open_colony", "")).bounds(left + w - 98, top + h - 24, 90, 18).build());
        if (!view.owner()) {
            return;
        }
        if (!view.registered()) {
            addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.measure"),
                    b -> send("measure", "")).bounds(x, y + 20, bw, 18).build());
            return;
        }
        nameBox = new EditBox(font, x, y, bw - 44, 18, Component.literal("name"));
        nameBox.setMaxLength(32);
        nameBox.setHint(Component.literal(view.typeName()).withColor(DIM));
        nameBox.setValue(view.name());
        addRenderableWidget(nameBox);
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.screen.rename"),
                b -> send("rename", nameBox.getValue())).bounds(x + bw - 42, y, 42, 18).build());
        y += 24;
        addRenderableWidget(Button.builder(Component.translatable(view.open() ? "ringrealms.plaque.in_use"
                : "ringrealms.plaque.closed").withColor(view.open() ? GOOD : BAD),
                b -> send("open", Boolean.toString(!view.open()))).bounds(x, y, bw, 18)
                .tooltip(Tooltip.create(Component.translatable("ringrealms.plaque.open_tip"))).build());
        y += 24;
        if (view.fits() > 0) {
            int max = view.maxWorkers();
            int shown = max < 0 ? view.fits() : max;
            addRenderableWidget(Button.builder(Component.literal("-"),
                    b -> send("workers", Integer.toString(Math.max(0, shown - 1)))).bounds(x, y + 10, 18, 18).build());
            addRenderableWidget(Button.builder(Component.literal("+"),
                    b -> send("workers", Integer.toString(Math.min(view.fits(), shown + 1))))
                    .bounds(x + 60, y + 10, 18, 18).build());
            Button any = Button.builder(Component.translatable("ringrealms.plaque.no_limit"),
                    b -> send("workers", "-1")).bounds(x + 82, y + 10, bw - 82, 18).build();
            any.active = max >= 0;
            addRenderableWidget(any);
            y += 34;
        }
        if (view.home()) {
            y += 10;
            int rx = x;
            for (PlaqueView.Race r : view.races()) {
                int rw = font.width(r.name()) + 10;
                if (rx + rw > x + bw) {
                    rx = x;
                    y += 20;
                }
                addRenderableWidget(Button.builder(Component.literal(r.name()).withColor(r.allowed() ? GOOD : BAD),
                        b -> send("race", r.id())).bounds(rx, y, rw, 18)
                        .tooltip(Tooltip.create(Component.translatable(r.allowed() ? "ringrealms.plaque.race_on"
                                : "ringrealms.plaque.race_off"))).build());
                rx += rw + 2;
            }
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.measure"),
                b -> send("measure", "")).bounds(x, top + h - 24, 72, 18)
                .tooltip(Tooltip.create(Component.translatable("ringrealms.plaque.measure_tip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("ringrealms.plaque.forget").withColor(BAD),
                b -> send("forget", "")).bounds(x + 76, top + h - 24, 72, 18)
                .tooltip(Tooltip.create(Component.translatable("ringrealms.plaque.forget_tip"))).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        String title = view.registered() ? (view.name().isEmpty() ? view.typeName() : view.name())
                : Component.translatable("block.ringrealms.building_plaque").getString();
        g.drawString(font, title, left + 8, top + 8, GOLD);
        String sub = view.colonyName() + (view.registered() && !view.name().isEmpty() ? " · " + view.typeName() : "");
        g.drawString(font, sub, left + 8, top + 18, DIM);
        int x = left + 8;
        int y = top + 30;
        if (!view.registered() || !view.owner()) {
            if (!view.registered()) {
                y += 44;
            }
        } else {
            y += 48;
            if (view.fits() > 0) {
                int max = view.maxWorkers();
                g.drawString(font, Component.translatable("ringrealms.plaque.workers_limit"), x, y, DIM);
                g.drawCenteredString(font, max < 0 ? "≤ " + view.fits() : Integer.toString(max), x + 39, y + 15, TEXT);
                y += 34;
            }
            if (view.home()) {
                g.drawString(font, Component.translatable("ringrealms.plaque.who_lives"), x, y, DIM);
            }
        }
        // right column: what the building is, who lives and works here
        int rx = left + w / 2 + 8;
        int ry = top + 30;
        int maxY = top + h - 30;
        for (String f : view.facts()) {
            g.drawString(font, f, rx, ry, TEXT);
            ry += 11;
        }
        if (view.registered() && !view.open()) {
            g.drawString(font, Component.translatable("ringrealms.plaque.closed_note"), rx, ry, BAD);
            ry += 11;
        }
        ry = section(g, "ringrealms.plaque.residents", view.home() ? view.residents() : null, rx, ry + 6, maxY);
        section(g, "ringrealms.plaque.workers", view.workers().isEmpty() ? null : view.workers(), rx, ry + 6, maxY);
        if (!view.problem().isEmpty()) {
            List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(view.problem()),
                    w / 2 - 12);
            int py = top + h - 34 - 10 * (lines.size() - 1);
            for (var l : lines) {
                g.drawString(font, l, left + 8, py, BAD);
                py += 10;
            }
        }
    }

    private int section(GuiGraphics g, String title, List<String> rows, int x, int y, int maxY) {
        if (rows == null) {
            return y;
        }
        g.drawString(font, Component.translatable(title), x, y, GOLD);
        y += 11;
        if (rows.isEmpty()) {
            g.drawString(font, Component.translatable("ringrealms.plaque.nobody"), x, y, DIM);
            return y + 11;
        }
        for (int i = 0; i < rows.size(); i++) {
            if (y > maxY - 10) {
                g.drawString(font, Component.translatable("ringrealms.plaque.more", rows.size() - i), x, y, DIM);
                return y + 11;
            }
            g.drawString(font, rows.get(i), x, y, TEXT);
            y += 10;
        }
        return y;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(left, top, left + w, top + h, BG);
        g.renderOutline(left, top, w, h, 0xFF5A5040);
        g.fill(left + w / 2, top + 28, left + w / 2 + 1, top + h - 28, 0xFF5A5040);
    }
}
