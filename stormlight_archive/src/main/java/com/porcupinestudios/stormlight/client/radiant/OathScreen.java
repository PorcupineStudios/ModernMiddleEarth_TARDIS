package com.porcupinestudios.stormlight.client.radiant;

import com.porcupinestudios.stormlight.radiant.RadiantNet.Act;
import com.porcupinestudios.stormlight.radiant.RadiantNet.Action;
import com.porcupinestudios.stormlight.radiant.RadiantNet.Oaths;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** The bond at a glance: the next Ideal, its quest, truths to tell, and how each people of spren sees the player. */
final class OathScreen extends Screen {
    private static final int LINE = 11;
    private Oaths oaths;
    private boolean sure;
    private double scroll;
    private int textHeight;

    OathScreen(Oaths oaths) {
        super(text("title"));
        this.oaths = oaths;
    }

    private static Component text(String key) {
        return Component.translatable("radiant.stormlight_archive.screen." + key);
    }

    void update(Oaths now) {
        oaths = now;
        sure = false;
        rebuildWidgets();
    }

    private int left() {
        return width / 2 - column();
    }

    private int column() {
        return Math.min(210, width / 2 - 12);
    }

    private int bottom() {
        return height - 34 - (oaths.truths().isEmpty() ? 0 : truthsShown() * 22);
    }

    private int truthsShown() {
        return Math.min(4, oaths.truths().size());
    }

    @Override
    protected void init() {
        List<Button.Builder> row = new ArrayList<>();
        if (oaths.canAccept()) {
            row.add(act("accept", Action.ACCEPT));
        }
        if (oaths.canSwear()) {
            row.add(act("swear", Action.SWEAR));
        }
        if (oaths.bonded()) {
            row.add(act("speak", Action.SPEAK));
            row.add(Button.builder(text("renounce"), b -> {
                if (sure) {
                    RadiantClient.send(Action.RENOUNCE);
                }
                sure = !sure;
                b.setMessage(text(sure ? "renounce_sure" : "renounce"));
            }));
        }
        if (oaths.canLayDown()) {
            row.add(act("lay_down", Action.LAY_DOWN));
        }
        int gap = 4;
        int w = row.isEmpty() ? 0 : Math.min(150, (column() * 2 - gap * (row.size() - 1)) / row.size());
        int x = width / 2 - (w * row.size() + gap * (row.size() - 1)) / 2;
        for (Button.Builder b : row) {
            addRenderableWidget(b.bounds(x, height - 26, w, 20).build());
            x += w + gap;
        }
        for (int i = 0; i < truthsShown(); i++) {
            int index = i;
            addRenderableWidget(Button.builder(oaths.truths().get(i),
                    b -> PacketDistributor.sendToServer(new Act(Action.TRUTH.ordinal(), index)))
                    .bounds(left(), bottom() + 4 + i * 22, column() * 2, 20).build());
        }
    }

    private Button.Builder act(String key, Action action) {
        return Button.builder(text(key), b -> RadiantClient.send(action));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        g.drawCenteredString(font, title, width / 2, 10, 0xFFBFE9FF);
        int top = 26;
        g.enableScissor(0, top, width, bottom());
        int y = top - (int) scroll;
        for (Component c : oaths.lines()) {
            y = paragraph(g, c, y, 0xFFFFFFFF) + 3;
        }
        y += 6;
        y = paragraph(g, text("standings"), y, 0xFFBFE9FF) + 3;
        for (Component c : oaths.standing()) {
            y = paragraph(g, c, y, 0xFFC8C8C8);
        }
        g.disableScissor();
        textHeight = y + (int) scroll - top;
    }

    private int paragraph(GuiGraphics g, Component c, int y, int color) {
        for (FormattedCharSequence line : font.split(c, column() * 2)) {
            g.drawString(font, line, left(), y, color);
            y += LINE;
        }
        return y;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.clamp(scroll - dy * LINE * 2, 0, Math.max(0, textHeight - (bottom() - 26)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (RadiantClient.OATHS.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
