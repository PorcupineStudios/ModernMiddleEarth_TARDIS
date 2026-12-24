package com.porcupinestudios.tardisrb.creature.ood.client;

import com.porcupinestudios.tardisrb.creature.ood.Ood;
import com.porcupinestudios.tardisrb.creature.ood.OodNet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** Talking with an Ood: it stands on the left, says something, and what can be asked of it is listed under that. */
public final class OodScreen extends Screen {
    private static final int WIDTH = 390;
    private static final int SIDE = 84;
    private static final int ROW = 20;
    private final OodNet.Talk talk;
    private int left;
    private int top;
    private int height2;
    private List<FormattedCharSequence> line = List.of();

    private OodScreen(OodNet.Talk talk, Component name) {
        super(name);
        this.talk = talk;
    }

    static void show(OodNet.Talk talk) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(talk.ood()) instanceof Ood ood) {
            mc.setScreen(new OodScreen(talk, ood.getDisplayName()));
        }
    }

    @Override
    protected void init() {
        line = font.split(talk.line(), WIDTH - SIDE - 20);
        int words = 38 + line.size() * 11;
        int rows = (talk.choices().size() + 1) / 2 + 1;
        height2 = Math.max(130, words + rows * (ROW + 2) + 10);
        left = (width - WIDTH) / 2;
        top = (height - height2) / 2;
        int x0 = left + SIDE + 8, w = (WIDTH - SIDE - 18) / 2;
        int y = top + words;
        for (int i = 0; i < talk.choices().size(); i++) {
            OodNet.Choice c = talk.choices().get(i);
            // short labels sit two to a row; one that doesn't fit half a row is cut, and its tooltip has all of it
            Component label = c.now() ? Component.literal("\u25B6 ").append(c.label()) : c.label();
            Button b = Button.builder(label, button -> {
                PacketDistributor.sendToServer(new OodNet.Ask(talk.ood(), c.id()));
                if (!c.id().equals(OodNet.DREAM)) {
                    onClose(); // a dream is told on this screen
                }
            }).bounds(x0 + i % 2 * (w + 2), y + i / 2 * (ROW + 2), w, ROW).build();
            b.active = c.why().isEmpty();
            b.setTooltip(Tooltip.create(c.why().map(why -> (Component) Component.empty().append(c.label())
                    .append(CommonComponents.NEW_LINE).append(why.copy().withStyle(net.minecraft.ChatFormatting.GRAY)))
                    .orElse(c.label())));
            addRenderableWidget(b);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderTransparentBackground(g);
        int right = left + WIDTH, bottom = top + height2;
        g.fill(left - 1, top - 1, right + 1, bottom + 1, 0xFF5B7C8C);
        g.fillGradient(left, top, right, bottom, 0xF01A2730, 0xF00D141A);
        g.fillGradient(left + 6, top + 6, left + SIDE, bottom - 6, 0xFF31505F, 0xFF16232B);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        if (minecraft.level == null || !(minecraft.level.getEntity(talk.ood()) instanceof Ood ood) || !ood.isAlive()) {
            onClose();
            return;
        }
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, left + 6, top + 6, left + SIDE, top + height2 - 6, 46,
                0.0625f, mouseX, mouseY, ood);
        int x = left + SIDE + 8;
        g.drawString(font, title, x, top + 9, 0xFFE8F4F8);
        g.drawString(font, talk.standing(), x, top + 20, 0xFF7FA6B4);
        for (int i = 0; i < line.size(); i++) {
            g.drawString(font, line.get(i), x, top + 34 + i * 11, 0xFFF2D9C8);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
