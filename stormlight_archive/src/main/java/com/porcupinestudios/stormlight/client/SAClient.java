package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.net.MapNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** Client entry: the config screen (Mods > Config) and the map keys. */
@Mod(value = StormlightArchive.MOD_ID, dist = Dist.CLIENT)
public final class SAClient {
    private static final String CATEGORY = "key.categories.stormlight_archive";

    /**
     * Opens the map (M, like LOTR's map key; N when the LOTR port is installed too, since its M opens Middle-earth's
     * map). Rebindable in Controls.
     */
    public static final KeyMapping MAP_KEY = new KeyMapping("key.stormlight_archive.map", InputConstants.Type.KEYSYM,
            ModList.get().isLoaded("lotr_port") ? GLFW.GLFW_KEY_N : GLFW.GLFW_KEY_M, CATEGORY);

    /** On the map screen: teleport to the block under the cursor (operators and creative players), as LOTR's. */
    public static final KeyMapping MAP_TELEPORT_KEY = new KeyMapping("key.stormlight_archive.map_teleport",
            KeyConflictContext.GUI, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_T, CATEGORY);

    public SAClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(MAP_KEY);
            e.register(MAP_TELEPORT_KEY);
        });
        NeoForge.EVENT_BUS.addListener(SAClient::tick);
        NeoForge.EVENT_BUS.addListener(DevScript::tick); // dev only: off unless -Dstormlight_archive.devscript is set
        MapNet.clientHandler = MapScreen::open;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (MAP_KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) {
                MapScreen.request();
            }
        }
    }
}
