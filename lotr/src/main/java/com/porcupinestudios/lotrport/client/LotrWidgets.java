package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.LotrPort;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * LOTR's own buttons, drawn from its textures in the player's LOTR jar (lotr_port_legacy_extra.tsv): the menu's 32 x 32
 * icons ({@code menu_icons.png}, a row per screen: normal, hovered, then disabled), and the wide "Menu" button that
 * points back to the LOTR menu from each of its screens ({@code widgets.png}).
 */
public final class LotrWidgets {
    public static final ResourceLocation MENU_ICONS = LotrPort.id("textures/gui/menu_icons.png");
    public static final ResourceLocation WIDGETS = LotrPort.id("textures/gui/lotr_widgets.png");

    private LotrWidgets() {}

    /** One of the LOTR menu's icon buttons: {@code row} picks the icon, the label shows as a tooltip. */
    public static final class Icon extends AbstractButton {
        public static final int SIZE = 32;
        private final int row;
        private final Runnable press;

        public Icon(int x, int y, int row, Component label, Runnable press) {
            super(x, y, SIZE, SIZE, label);
            this.row = row;
            this.press = press;
            setTooltip(net.minecraft.client.gui.components.Tooltip.create(label));
        }

        @Override
        public void onPress() {
            press.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int u = active ? (isHoveredOrFocused() ? SIZE : 0) : SIZE * 2;
            g.blit(MENU_ICONS, getX(), getY(), u, row * SIZE, SIZE, SIZE, 256, 256);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    /**
     * LOTR's half-arrow button (120 x 20): pointing left ({@code left}) or right, label centred in its square part.
     * Each LOTR menu screen has a left one, "Menu", that goes back to the menu.
     */
    public static final class Arrow extends AbstractButton {
        private final boolean left;
        private final Runnable press;

        public Arrow(int x, int y, boolean left, Component label, Runnable press) {
            super(x, y, 120, 20, label);
            this.left = left;
            this.press = press;
        }

        @Override
        public void onPress() {
            press.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int state = !active ? 0 : isHoveredOrFocused() ? 2 : 1;
            g.blit(WIDGETS, getX(), getY(), left ? 0 : 136, state * 20, width, height, 256, 256);
            int color = !active ? 0xA0A0A0 : isHoveredOrFocused() ? 0xFFFFA0 : 0xE0E0E0;
            int cx = left ? getX() + 67 : getX() + width - 67;
            g.drawCenteredString(Minecraft.getInstance().font, getMessage(), cx, getY() + (height - 8) / 2, color);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
            defaultButtonNarrationText(out);
        }
    }

    /** The "Menu" button left of a LOTR menu screen's panel ({@code panelLeft}, {@code panelTop}, height). */
    public static Arrow menuReturn(int panelLeft, int panelTop, int panelHeight) {
        int x = Math.min(35, panelLeft - 10 - 120);
        return new Arrow(Math.max(2, x), panelTop + (panelHeight + 20) / 4, true,
                Component.translatableWithFallback("lotr.gui.menuButton", "Menu"),
                LotrWidgets::openMenu);
    }

    /** Opens the LOTR menu, first closing an open container (the shield screen gives back its slot's shield). */
    public static void openMenu() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.containerMenu != mc.player.inventoryMenu) {
            mc.player.closeContainer();
        }
        mc.setScreen(new LotrMenuScreen());
    }
}
