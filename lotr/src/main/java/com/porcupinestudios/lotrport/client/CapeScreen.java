package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.progress.ShieldMenu;
import com.porcupinestudios.lotrport.progress.ShieldNet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The cape screen, laid out like LOTR's shield screen: one cape at a time (LOTR's cape textures from the player's
 * jar, the outside and the lining), its name and whether it's yours. Wear
 * it or take it off; locked capes show dimmed. The list and the rules come from the server
 * ({@code progress/Cosmetics}).
 */
public class CapeScreen extends Screen {
    private static final int W = 220;
    private static final int H = 190;
    private static final int PANEL = 0xC0101010;
    private static final int EDGE = 0xFF5A4630;

    private List<ShieldMenu.Entry> capes;
    private String worn;
    private int index;
    private int left;
    private int top;
    private Button wear;
    private Button remove;
    private Button prev;
    private Button next;

    private CapeScreen(ShieldNet.CapeList list) {
        super(Component.translatableWithFallback("screen.lotr_port.capes.title", "Capes"));
        capes = list.capes();
        worn = list.worn();
        for (int i = 0; i < capes.size(); i++) {
            if (capes.get(i).id().equals(worn)) {
                index = i;
            }
        }
    }

    /** From the server: opens the screen, or refreshes it if it is open. */
    public static void show(ShieldNet.CapeList list) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CapeScreen open) {
            open.capes = list.capes();
            open.worn = list.worn();
            open.refresh();
        } else if (list.open()) {
            mc.setScreen(new CapeScreen(list));
        }
    }

    private ShieldMenu.Entry current() {
        if (capes.isEmpty()) {
            return null;
        }
        index = Math.floorMod(index, capes.size());
        return capes.get(index);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            index--;
            refresh();
        }).bounds(left + 6, top + 70, 16, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            index++;
            refresh();
        }).bounds(left + W - 22, top + 70, 16, 20).build());
        wear = addRenderableWidget(Button.builder(Component.empty(), b -> {
            ShieldMenu.Entry e = current();
            if (e != null) {
                PacketDistributor.sendToServer(new ShieldNet.WearCape(e.id()));
            }
        }).bounds(left + W / 2 - 82, top + H - 26, 80, 20).build());
        remove = addRenderableWidget(Button.builder(Component.translatableWithFallback("lotr.gui.shields.remove",
                "Take off"), b -> PacketDistributor.sendToServer(new ShieldNet.WearCape("")))
                .bounds(left + W / 2 + 2, top + H - 26, 80, 20).build());
        addRenderableWidget(LotrWidgets.menuReturn(left, top, H));
        refresh();
    }

    private void refresh() {
        if (wear == null) {
            return;
        }
        ShieldMenu.Entry e = current();
        boolean on = e != null && e.id().equals(worn);
        wear.active = e != null && e.unlocked() && !on;
        wear.setMessage(on ? Component.translatableWithFallback("lotr.gui.shields.selected", "Worn")
                : Component.translatableWithFallback("lotr.gui.shields.select", "Wear"));
        remove.active = !worn.isEmpty();
        prev.active = capes.size() > 1;
        next.active = capes.size() > 1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.fill(left, top, left + W, top + H, PANEL);
        g.renderOutline(left, top, W, H, EDGE);
        g.drawCenteredString(font, title, left + W / 2, top + 6, 0xFFFFFF);
        ShieldMenu.Entry e = current();
        if (e == null) {
            g.drawCenteredString(font, Component.translatableWithFallback("screen.lotr_port.capes.none",
                    "No capes"), left + W / 2, top + 70, 0xA0A0A0);
            return;
        }
        // the cape's outside (u 1, v 1) and lining (u 12, v 1), each 10 x 16 texels of the 64 x 32 texture
        ResourceLocation tex = ShieldDesigns.capeTexture(e.id());
        if (!e.unlocked()) {
            g.setColor(0.45f, 0.45f, 0.45f, 1f);
        }
        g.blit(tex, left + W / 2 - 56, top + 24, 50, 80, 1, 1, 10, 16, 64, 32);
        g.blit(tex, left + W / 2 + 6, top + 24, 50, 80, 12, 1, 10, 16, 64, 32);
        g.setColor(1f, 1f, 1f, 1f);
        Component name = Component.translatableWithFallback("screen.lotr_port.capes." + e.id(), pretty(e.id()));
        g.drawCenteredString(font, name, left + W / 2, top + 116, 0xFFFFFF);
        Component state = e.unlocked() ? (e.id().equals(worn)
                ? Component.translatableWithFallback("lotr.gui.shields.selected", "Worn")
                : Component.translatableWithFallback("screen.lotr_port.capes.unlocked", "Unlocked"))
                : Component.translatableWithFallback("screen.lotr_port.shields.locked_tag", "Locked");
        g.drawCenteredString(font, state, left + W / 2, top + 128, e.unlocked() ? 0x80FF80 : 0xFF6060);
        g.drawCenteredString(font, (index + 1) + " / " + capes.size(), left + W / 2, top + 142, 0xA0A0A0);
    }

    /** "dunlending_berserker" to "Dunlending Berserker", when the language has no name for a cape. */
    private static String pretty(String id) {
        StringBuilder b = new StringBuilder();
        for (String w : id.split("_")) {
            if (!w.isEmpty()) {
                b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
            }
        }
        return b.toString();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (LotrClient.MENU_KEY.matches(key, scan)) {
            minecraft.setScreen(new LotrMenuScreen());
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            index += key == GLFW.GLFW_KEY_LEFT ? -1 : 1;
            refresh();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
