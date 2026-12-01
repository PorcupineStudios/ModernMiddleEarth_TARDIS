package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.net.MapNet;
import com.porcupinestudios.lotrport.progress.RedBookViews;
import com.porcupinestudios.lotrport.progress.ShieldNet;
import com.porcupinestudios.lotrport.progress.TitleNet;
import com.porcupinestudios.lotrport.social.FellowshipNet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * LOTR's menu (LOTRGuiMenu, its Menu key, L): two rows of icon buttons, one per LOTR screen. Achievements open the
 * advancement screen (LOTR's achievements are advancements here), the map and factions their screens, then the
 * fellowship, title and shield screens and the mod's options. The "?" button LOTR showed did nothing, and stays so.
 * Each button also has LOTR's letter key.
 */
public class LotrMenuScreen extends Screen {
    private static final int GAP = 10;

    private record Entry(int row, String key, String english, int glfwKey, Runnable open) {}

    private final List<Entry> entries = new ArrayList<>();

    public LotrMenuScreen() {
        super(Component.translatableWithFallback("lotr.gui.menu", "%s Menu",
                Component.translatableWithFallback("lotr.dimension.MiddleEarth", "Middle-earth")));
        Minecraft mc = Minecraft.getInstance();
        entries.add(new Entry(2, "lotr.gui.achievements", "Achievements", GLFW.GLFW_KEY_A, () -> {
            if (mc.player != null) {
                mc.setScreen(new AdvancementsScreen(mc.player.connection.getAdvancements()));
            }
        }));
        entries.add(new Entry(3, "lotr.gui.map", "Map", GLFW.GLFW_KEY_M,
                () -> PacketDistributor.sendToServer(new MapNet.OpenMap())));
        entries.add(new Entry(4, "lotr.gui.factions", "Factions", GLFW.GLFW_KEY_F,
                () -> com.porcupinestudios.lotrport.client.ui.UiScreen.request(RedBookViews.target("factions"))));
        entries.add(new Entry(0, "", "?", -1, null));
        entries.add(new Entry(6, "lotr.gui.fellowships", "Fellowships", GLFW.GLFW_KEY_P,
                () -> PacketDistributor.sendToServer(new FellowshipNet.Open())));
        entries.add(new Entry(7, "lotr.gui.titles", "Titles", GLFW.GLFW_KEY_T,
                () -> PacketDistributor.sendToServer(new TitleNet.Open())));
        entries.add(new Entry(5, "lotr.gui.shields", "Shields", GLFW.GLFW_KEY_S,
                () -> PacketDistributor.sendToServer(new ShieldNet.Open())));
        entries.add(new Entry(1, "lotr.gui.options", "Options", GLFW.GLFW_KEY_O, () -> ModList.get()
                .getModContainerById(LotrPort.MOD_ID)
                .ifPresent(c -> mc.setScreen(new ConfigurationScreen(c, this)))));
    }

    @Override
    protected void init() {
        int n = entries.size();
        int top = (n - 1) / 2 + 1;
        int bottom = n - top;
        int size = LotrWidgets.Icon.SIZE;
        int topLeft = width / 2 - (top * size + (top - 1) * GAP) / 2;
        int bottomLeft = width / 2 - (bottom * size + (bottom - 1) * GAP) / 2;
        for (int i = 0; i < n; i++) {
            Entry e = entries.get(i);
            boolean upper = i < top;
            int x = upper ? topLeft + i * (size + GAP) : bottomLeft + (i - top) * (size + GAP);
            int y = upper ? height / 2 - GAP / 2 - size : height / 2 + GAP / 2;
            Component label = e.key().isEmpty() ? Component.literal(e.english())
                    : Component.translatableWithFallback(e.key(), e.english());
            LotrWidgets.Icon b = new LotrWidgets.Icon(x, y, e.row(), label, e.open() == null ? () -> { } : e.open());
            b.active = e.open() != null;
            addRenderableWidget(b);
        }
        // LOTR's menu had no capes (only its NPCs wore them); here they sit under the icons
        addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.translatableWithFallback("screen.lotr_port.capes.title", "Capes"),
                b -> PacketDistributor.sendToServer(new ShieldNet.OpenCapes()))
                .bounds(width / 2 - 40, height / 2 + GAP / 2 + size + 12, 80, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 80, 0xFFFFFF);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (LotrClient.MENU_KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        for (Entry e : entries) {
            if (e.open() != null && e.glfwKey() == key) {
                e.open().run();
                return true;
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
