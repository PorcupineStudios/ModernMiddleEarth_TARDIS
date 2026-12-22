package com.porcupinestudios.stormlight.client.surge;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.stormlight.surge.SurgeNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The Surge keys: one for each of the two Surges an order has, one that steps the first's mode (sneaking: the
 * second's; held, the mouse wheel steps it), one that lets everything go.
 */
final class SurgeKeys {
    private static final String CATEGORY = "key.categories.stormlight_archive";
    static final KeyMapping[] SURGE = {
        new KeyMapping("key.stormlight_archive.surge_first", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY),
        new KeyMapping("key.stormlight_archive.surge_second", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATEGORY)};
    static final KeyMapping MODE =
            new KeyMapping("key.stormlight_archive.surge_mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);
    static final KeyMapping STOP =
            new KeyMapping("key.stormlight_archive.surge_stop", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATEGORY);

    private static final boolean[] down = new boolean[SURGE.length];
    private static boolean modeDown;
    private static boolean scrolled;
    private static boolean sprinting;

    private SurgeKeys() {}

    static void register(RegisterKeyMappingsEvent e) {
        for (KeyMapping k : SURGE) {
            e.register(k);
        }
        e.register(MODE);
        e.register(STOP);
    }

    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || ClientSurges.loadout.isEmpty()) {
            return;
        }
        boolean free = mc.screen == null;
        for (int i = 0; i < SURGE.length; i++) {
            boolean now = free && SURGE[i].isDown();
            if (now == down[i]) {
                continue;
            }
            down[i] = now;
            if (i >= ClientSurges.loadout.size() || now && SurgeHud.tap(i)) {
                continue; // no such Surge, or the press was a beat of the rhythm
            }
            PacketDistributor.sendToServer(new SurgeNet.Use(i, now));
        }
        boolean mode = free && MODE.isDown();
        if (modeDown && !mode && !scrolled) {
            cycle(mc, 1);
        }
        scrolled &= mode;
        modeDown = mode;
        while (STOP.consumeClick()) {
            PacketDistributor.sendToServer(new SurgeNet.Use(SurgeNet.Use.STOP, true));
        }
        boolean sprint = mc.options.keySprint.isDown();
        if (sprint && !sprinting && ClientSurges.of(mc.player).sliding()) {
            PacketDistributor.sendToServer(new SurgeNet.Boost());
        }
        sprinting = sprint;
    }

    static void scroll(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (modeDown && mc.player != null && e.getScrollDeltaY() != 0) {
            cycle(mc, e.getScrollDeltaY() < 0 ? 1 : -1);
            scrolled = true;
            e.setCanceled(true);
        }
    }

    private static void cycle(Minecraft mc, int by) {
        int slot = mc.player.isShiftKeyDown() && ClientSurges.loadout.size() > 1 ? 1 : 0;
        // a Surge with one mode has nothing to step through: the key goes to the other
        if (ClientSurges.loadout.size() == 2 && ClientSurges.loadout.get(slot).tier().modes().size() < 2) {
            slot = 1 - slot;
        }
        PacketDistributor.sendToServer(new SurgeNet.Cycle(slot, by));
    }

    static void reset() {
        java.util.Arrays.fill(down, false);
        modeDown = false;
    }
}
