package com.porcupinestudios.stormlight.client;

import net.minecraft.client.Minecraft;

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
    /** Stonegrass pulls in near movement (client/StonegrassMotion). */
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue STONEGRASS_MOTION;

    static {
        var b = new net.neoforged.neoforge.common.ModConfigSpec.Builder();
        b.comment("Rendering").push("rendering");
        STONEGRASS_MOTION = b.comment("Stonegrass pulls in as things move near it (off: it always stands).")
                .translation("stormlight_archive.configuration.stonegrass_motion")
                .define("stonegrass_motion", true);
        b.pop();
        CLIENT_SPEC = b.build();
    }

    public SAClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(MAP_TELEPORT_KEY);
        });
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, CLIENT_SPEC);
        NeoForge.EVENT_BUS.addListener(StonegrassMotion::tick);
        NeoForge.EVENT_BUS.addListener(StonegrassMotion::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(DevScript::tick); // dev only: off unless -Dstormlight_archive.devscript is set
        // nature spren round the player on Roshar (lifespren, windspren, rainspren)
        NeoForge.EVENT_BUS.addListener(NatureSprenFx::tick);
        modBus.addListener(NatureSprenFx::providers);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) ->
                e.registerReloadListener(NatureSprenFx.RELOAD));
        // Cusicesh rising from Kasitor's bay each morning
        NeoForge.EVENT_BUS.addListener(CusiceshFx::tick);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) ->
                e.registerReloadListener(CusiceshFx.RELOAD));
        MapNet.clientHandler = MapScreen::open;
        // highstorms: the wall coming, the storm's fog (client/HighstormSky); spheres glow when infused
        NeoForge.EVENT_BUS.addListener(HighstormSky::fog);
        NeoForge.EVENT_BUS.addListener(HighstormSky::fogColor);
        NeoForge.EVENT_BUS.addListener(HighstormSky::render);
        NeoForge.EVENT_BUS.addListener(HighstormSky::tick);
        com.porcupinestudios.ringbearer.api.client.SkyLayers.add(HighstormSky::drawSky);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerBelowAll(HighstormSky.OVERLAY, HighstormSky::overlay));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) ->
                e.registerReloadListener(com.porcupinestudios.stormlight.client.highstorm.HighstormLook.RELOAD));
        com.porcupinestudios.stormlight.compat.dh.DhHighstorm.init();
        modBus.addListener(RosharSkyEffects::register); // the Overworld's sky without vanilla clouds
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> e.enqueueWork(() ->
                net.minecraft.client.renderer.item.ItemProperties.register(
                        com.porcupinestudios.stormlight.weather.Highstorms.SPHERE.get(),
                        com.porcupinestudios.stormlight.StormlightArchive.id("infused"),
                        (stack, level, entity, seed) -> {
                            var l = level != null ? level : Minecraft.getInstance().level;
                            return l != null && com.porcupinestudios.stormlight.weather.Highstorms.infused(stack,
                                    l.getGameTime()) ? 1 : 0;
                        })));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(ChullModel.LAYER, ChullModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(LurgModel.LAYER, LurgModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(KurlModel.LAYER, KurlModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(PrickleshellModel.LAYER, PrickleshellModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(MinkModel.LAYER, MinkModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(PurelakeFishModel.LAYER, PurelakeFishModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(SarpenthynModel.LAYER, SarpenthynModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(SanthidModel.LAYER, SanthidModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(LarkinModel.LAYER, LarkinModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(GumfremModel.LAYER, GumfremModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(RatModel.LAYER, RatModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(WhitespineModel.LAYER, WhitespineModel::createLayer));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) ->
                e.registerLayerDefinition(MaratDiscModel.LAYER, MaratDiscModel::createLayer));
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
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.CREMLING.get(), CremlingRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.LURG.get(), LurgRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.KURL.get(), KurlRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.PRICKLESHELL.get(), PrickleshellRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.MINK.get(), MinkRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.PURELAKE_FISH.get(), PurelakeFishRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.SARPENTHYN.get(), SarpenthynRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.SANTHID.get(), SanthidRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.LARKIN.get(), LarkinRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.GUMFREM.get(), GumfremRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.RAT.get(), RatRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.WHITESPINE.get(), WhitespineRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.MARAT_DISC.get(), MaratDiscRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.STORM_DEBRIS.get(),
                        c -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(c, 2.5f, false)));
    }

}
