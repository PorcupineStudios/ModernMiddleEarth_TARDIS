package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.ringbearer.api.map.MapKeyNet;
import com.porcupinestudios.ringbearer.api.map.MapRules;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.lwjgl.glfw.GLFW;

/**
 * The ink map's client side: the server's rules, the chunk scanner, the store of what was mapped, styles, death
 * points and the map screen for places no mod has a map of. Registered from the API's client entry.
 */
public final class MapClient {
    /** On the map: teleport to the block under the cursor, where the map allows it. */
    public static final KeyMapping TELEPORT_KEY = new KeyMapping("key.ringbearer_api.map_teleport",
            net.neoforged.neoforge.client.settings.KeyConflictContext.GUI, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_T,
            "key.categories.ringbearer_api");
    private static final int SAVE_TICKS = 1200;

    private static MapRules rules = MapRules.DEFAULT;
    private static int ticks;

    private MapClient() {}

    /** What the server allows this player's map. */
    public static MapRules rules() {
        return rules;
    }

    public static void register(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, MapClientConfig.SPEC, "ringbearer_api-map-client.toml");
        modBus.addListener((RegisterClientReloadListenersEvent e) -> {
            e.registerReloadListener(MapStyles.INSTANCE);
            e.registerReloadListener(MapSystems.INSTANCE);
            e.registerReloadListener(MapGalaxies.INSTANCE);
        });
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(TELEPORT_KEY));
        MapKeyNet.rulesHandler = r -> rules = r;
        MapKeyNet.openInkHandler = InkMapScreen::openHere;
        BuiltinLayers.register();

        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            rules = MapRules.DEFAULT;
            MapStore.open(Minecraft.getInstance());
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            MapStore.close();
            Waypoints.forget();
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ClientLevel level) {
                ChunkScanner.loaded(level, e.getChunk().getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            MapStore.drain();
            ChunkScanner.tick(mc);
            if (++ticks % SAVE_TICKS == 0) {
                MapStore.saveSome();
            }
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (e.getNewScreen() instanceof DeathScreen && !(e.getCurrentScreen() instanceof DeathScreen)
                    && mc.player != null && mc.level != null && MapStore.current() != null) {
                Waypoints.death(mc.level.dimension().location(), mc.player.getBlockX(), mc.player.getBlockY(),
                        mc.player.getBlockZ(), rules.deathPoints());
            }
        });
    }
}
