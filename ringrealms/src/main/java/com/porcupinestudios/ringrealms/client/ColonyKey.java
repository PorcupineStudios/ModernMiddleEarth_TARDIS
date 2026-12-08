package com.porcupinestudios.ringrealms.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.ringrealms.net.RRNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The colony key (default H; K, B and the other free letters are taken by the pack's other mods): opens the colony
 * the player stands in, or their own nearest, like the Steward's Ledger.
 */
public final class ColonyKey {
    static final KeyMapping KEY = new KeyMapping("key.ringrealms.colony", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.ringrealms");

    private ColonyKey() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(KEY));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            while (KEY.consumeClick()) {
                if (Minecraft.getInstance().player != null && Minecraft.getInstance().screen == null) {
                    PacketDistributor.sendToServer(RRNet.OpenColonyPayload.INSTANCE);
                }
            }
        });
    }
}
