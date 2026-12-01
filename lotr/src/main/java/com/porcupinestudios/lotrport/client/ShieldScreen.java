package com.porcupinestudios.lotrport.client;

import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.progress.Cosmetics;
import com.porcupinestudios.lotrport.progress.ShieldMenu;
import com.porcupinestudios.lotrport.progress.ShieldNet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * LOTR's shield screen (LOTRGuiShields): shields by kind (alignment, achievable, exclusive), one at a time with its
 * front and back, name and how it is earned; wear it on your back or take it off. Below, the slot where a real
 * shield takes the design shown ({@link ShieldMenu}): Stamp puts it on, Clear takes it off. Locked shields show
 * dimmed and can't be worn or stamped.
 */
public class ShieldScreen extends AbstractContainerScreen<ShieldMenu> {
    private static final String[] KINDS = {"alignment", "achievable", "exclusive"};
    private static final String[] KIND_KEYS = {"ALIGNMENT", "ACHIEVABLE", "EXCLUSIVE"};
    private static final int PANEL = 0xC0101010;
    private static final int EDGE = 0xFF5A4630;

    private int kind;
    private int index;
    private Button category;
    private Button left;
    private Button right;
    private Button wear;
    private Button remove;
    private Button stamp;
    private Button clear;

    public ShieldScreen(ShieldMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = ShieldMenu.INV_Y + 82;
        // start on the shield worn, if any
        String worn = ShieldDesigns.worn(inventory.player.getId()).orElse("");
        for (int k = 0; k < KINDS.length; k++) {
            List<ShieldMenu.Entry> list = ofKind(k);
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).id().equals(worn)) {
                    kind = k;
                    index = i;
                }
            }
        }
        if (ofKind(kind).isEmpty()) {
            kind = 0;
        }
    }

    private List<ShieldMenu.Entry> ofKind(int k) {
        List<ShieldMenu.Entry> out = new ArrayList<>();
        for (ShieldMenu.Entry e : menu.entries()) {
            JsonObject s = Cosmetics.shields().get(e.id());
            if (s != null && s.get("type").getAsString().equals(KINDS[k])) {
                out.add(e);
            }
        }
        return out;
    }

    private ShieldMenu.Entry current() {
        List<ShieldMenu.Entry> list = ofKind(kind);
        if (list.isEmpty()) {
            return null;
        }
        index = Math.floorMod(index, list.size());
        return list.get(index);
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;
        category = addRenderableWidget(Button.builder(Component.empty(), b -> {
            for (int step = 1; step <= KINDS.length; step++) { // the next kind that has a shield to show
                int next = (kind + step) % KINDS.length;
                if (!ofKind(next).isEmpty()) {
                    kind = next;
                    index = 0;
                    break;
                }
            }
        }).bounds(x + 28, y + 4, 120, 16).build());
        left = addRenderableWidget(Button.builder(Component.literal("<"), b -> index--)
                .bounds(x + 4, y + 44, 16, 20).build());
        right = addRenderableWidget(Button.builder(Component.literal(">"), b -> index++)
                .bounds(x + imageWidth - 20, y + 44, 16, 20).build());
        wear = addRenderableWidget(Button.builder(Component.translatableWithFallback("lotr.gui.shields.select",
                "Wear"), b -> {
            ShieldMenu.Entry e = current();
            if (e != null) {
                PacketDistributor.sendToServer(new ShieldNet.Wear(e.id()));
            }
        }).bounds(x + 6, y + 122, 48, 16).build());
        remove = addRenderableWidget(Button.builder(Component.translatableWithFallback("lotr.gui.shields.remove",
                "Take off"), b -> PacketDistributor.sendToServer(new ShieldNet.Wear("")))
                .bounds(x + 56, y + 122, 48, 16).build());
        stamp = addRenderableWidget(Button.builder(Component.translatableWithFallback(
                "screen.lotr_port.shields.stamp", "Stamp"), b -> {
            ShieldMenu.Entry e = current();
            if (e != null) {
                PacketDistributor.sendToServer(new ShieldNet.Stamp(e.id()));
            }
        }).bounds(x + 108, y + 122, 40, 16).tooltip(Tooltip.create(Component.translatableWithFallback(
                "screen.lotr_port.shields.stamp.tip",
                "Put this design on the shield in the slot (it must be one you have unlocked)"))).build());
        clear = addRenderableWidget(Button.builder(Component.translatableWithFallback(
                "screen.lotr_port.shields.clear", "Clear"), b -> PacketDistributor.sendToServer(new ShieldNet.Stamp("")))
                .bounds(x + 108, y + 140, 40, 14).tooltip(Tooltip.create(Component.translatableWithFallback(
                        "screen.lotr_port.shields.clear.tip", "Take the design off the shield in the slot")))
                .build());
        LotrWidgets.Arrow menu = addRenderableWidget(LotrWidgets.menuReturn(leftPos, topPos, imageHeight));
        addRenderableWidget(new LotrWidgets.Arrow(menu.getX(), menu.getY() + 24, false,
                Component.translatableWithFallback("screen.lotr_port.capes.title", "Capes"),
                () -> {
                    minecraft.player.closeContainer(); // gives back the shield in the slot
                    PacketDistributor.sendToServer(new ShieldNet.OpenCapes());
                }));
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        ShieldMenu.Entry e = current();
        String worn = ShieldDesigns.worn(minecraft.player.getId()).orElse("");
        category.setMessage(Component.translatableWithFallback("lotr.shields.category." + KIND_KEYS[kind],
                KINDS[kind]));
        int count = ofKind(kind).size();
        left.active = count > 1;
        right.active = count > 1;
        wear.active = e != null && e.unlocked() && !e.id().equals(worn);
        wear.setMessage(e != null && e.id().equals(worn)
                ? Component.translatableWithFallback("lotr.gui.shields.selected", "Worn")
                : Component.translatableWithFallback("lotr.gui.shields.select", "Wear"));
        remove.active = !worn.isEmpty();
        stamp.active = e != null && e.unlocked() && !menu.shield().isEmpty()
                && !menu.shieldDesign().equals(e.id());
        clear.active = !menu.shieldDesign().isEmpty();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        g.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        g.renderOutline(x, y, imageWidth, imageHeight, EDGE);
        ShieldMenu.Entry e = current();
        if (e != null) {
            // the front (left half of LOTR's texture) and the back (right half), 64 px each
            float shade = e.unlocked() ? 1f : 0.35f;
            g.setColor(shade, shade, shade, 1f);
            g.blit(ShieldDesigns.texture(e.id()), x + 22, y + 22, 64, 64, 0, 0, 32, 32, 64, 32);
            g.blit(ShieldDesigns.texture(e.id()), x + 90, y + 22, 64, 64, 32, 0, 32, 32, 64, 32);
            g.setColor(1f, 1f, 1f, 1f);
        }
        for (Slot s : menu.slots) { // slot frames
            g.fill(x + s.x - 1, y + s.y - 1, x + s.x + 17, y + s.y + 17, 0xFF373737);
            g.fill(x + s.x, y + s.y, x + s.x + 16, y + s.y + 16, 0xFF8B8B8B);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        if (topPos >= 12) {
            g.drawCenteredString(font, title, imageWidth / 2, -12, 0xFFFFFF);
        }
        ShieldMenu.Entry e = current();
        if (e == null) {
            g.drawCenteredString(font, Component.translatableWithFallback("screen.lotr_port.shields.none",
                    "No shields"), imageWidth / 2, 50, 0xA0A0A0);
            return;
        }
        JsonObject s = Cosmetics.shields().get(e.id());
        String lang = s.get("lang").getAsString();
        g.drawCenteredString(font, Component.translatableWithFallback(lang + ".name", e.id()), imageWidth / 2, 90,
                e.unlocked() ? 0xFFFFFF : 0x909090);
        List<FormattedCharSequence> lines = font.split(Component.translatableWithFallback(lang + ".desc", ""),
                imageWidth - 12);
        int y = 101;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawCenteredString(font, lines.get(i), imageWidth / 2, y, 0xC0C0C0);
            y += 9;
        }
        if (!e.unlocked()) {
            g.drawString(font, Component.translatableWithFallback("screen.lotr_port.shields.locked_tag", "Locked"),
                    imageWidth - 6 - font.width("Locked"), 24, 0xFF6060, false);
        }
        g.drawString(font, playerInventoryTitle, 8, ShieldMenu.INV_Y - 10, 0xC0C0C0, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
