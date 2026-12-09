package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.net.MapNet;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * Client entry: the config screen (Mods > Config) and the map's teleport key. The map itself opens on the shared map
 * key (M, the API's {@code client/MapKey}), which opens Roshar's or Shadesmar's map there and Middle-earth's there.
 */
@Mod(value = StormlightArchive.MOD_ID, dist = Dist.CLIENT)
public final class SAClient {
    private static final String CATEGORY = "key.categories.stormlight_archive";

    /** On the map screen: teleport to the block under the cursor (operators and creative players), as LOTR's. */
    public static final KeyMapping MAP_TELEPORT_KEY = new KeyMapping("key.stormlight_archive.map_teleport",
            KeyConflictContext.GUI, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_T, CATEGORY);

    /** Stonegrass in the hand and in menus: the Shattered Plains' grass colour (opaque ARGB). */
    private static final int STONEGRASS_ITEM_TINT = 0xFF96A26C;

    private static final net.neoforged.neoforge.common.ModConfigSpec CLIENT_SPEC;
    /** Stonegrass pulls in near movement (its own renderer); off, it draws as plain static tufts. */
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue STONEGRASS_MOTION;

    static {
        var b = new net.neoforged.neoforge.common.ModConfigSpec.Builder();
        b.comment("Rendering").push("rendering");
        STONEGRASS_MOTION = b.comment("Stonegrass pulls in as things move near it. Turn off for plain static tufts "
                        + "(for shader packs that don't show it); reload chunks (F3 + A) after changing it.")
                .translation("stormlight_archive.configuration.stonegrass_motion")
                .define("stonegrass_motion", true);
        b.pop();
        CLIENT_SPEC = b.build();
    }

    private static void applyConfig(net.neoforged.fml.config.ModConfig config) {
        if (config.getSpec() == CLIENT_SPEC) {
            com.porcupinestudios.stormlight.block.StonegrassBlock.drawnByRenderer = STONEGRASS_MOTION.get();
        }
    }

    public SAClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(MAP_TELEPORT_KEY);
        });
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, CLIENT_SPEC);
        modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Loading e) -> applyConfig(e.getConfig()));
        modBus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading e) -> applyConfig(e.getConfig()));
        NeoForge.EVENT_BUS.addListener(StonegrassRenderer::tick);
        NeoForge.EVENT_BUS.addListener(StonegrassRenderer::render);
        NeoForge.EVENT_BUS.addListener(StonegrassRenderer::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(StonegrassRenderer::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(StonegrassRenderer::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(DevScript::tick); // dev only: off unless -Dstormlight_archive.devscript is set
        MapNet.clientHandler = MapScreen::open;
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(ChullModel.LAYER, ChullModel::createLayer));
        // stonegrass takes the biome's grass colour, as vanilla grass does (in the hand: the Shattered Plains' sage)
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block e) ->
                e.register((state, level, pos, tint) -> level != null && pos != null
                        ? net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos) : STONEGRASS_ITEM_TINT,
                        com.porcupinestudios.stormlight.SAContent.STONEGRASS.get()));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item e) ->
                e.register((stack, tint) -> tint == 0 ? STONEGRASS_ITEM_TINT : -1,
                        com.porcupinestudios.stormlight.SAContent.STONEGRASS.get()));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.CHULL.get(), ChullRenderer::new));
    }

}
