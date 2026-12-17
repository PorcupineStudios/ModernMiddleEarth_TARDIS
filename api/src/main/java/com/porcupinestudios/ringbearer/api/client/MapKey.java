package com.porcupinestudios.ringbearer.api.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.ringbearer.api.map.MapKeyNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The one map key for every mod (M): it asks the server for the map of where the player is (Middle-earth's in
 * Middle-earth, Roshar's on Roshar, Shadesmar's in Shadesmar, any other mod's that registers a
 * {@link com.porcupinestudios.ringbearer.api.provider.MapProvider}). Map screens close on it too ({@link #KEY}).
 */
public final class MapKey {
    public static final KeyMapping KEY = new KeyMapping("key.ringbearer_api.map", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_M, "key.categories.ringbearer_api");

    private MapKey() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(KEY));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick()) {
                if (mc.player != null && mc.screen == null) {
                    request();
                }
            }
        });
    }

    /** Asks the server for the map of where the player is (the key does this; scripts and buttons may too). */
    public static void request() {
        PacketDistributor.sendToServer(new MapKeyNet.OpenMap());
    }
}
