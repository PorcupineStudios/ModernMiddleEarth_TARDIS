package com.porcupinestudios.stormlight.client;

import net.minecraft.client.Minecraft;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.net.MapNet;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client entry: the config screen (Mods > Config) and the map's teleport key. The map itself opens on the shared map
 * key (M, the API's {@code client/MapKey}), which opens Roshar's or Shadesmar's map there and Middle-earth's there.
 */
@Mod(value = StormlightArchive.MOD_ID, dist = Dist.CLIENT)
public final class SAClient {

    /** Stonegrass in the hand and in menus: the Shattered Plains' grass colour (opaque ARGB). */
    private static final int STONEGRASS_ITEM_TINT = 0xFF96A26C;

    private static final net.neoforged.neoforge.common.ModConfigSpec CLIENT_SPEC;
    /** Stonegrass pulls in near movement (client/StonegrassMotion). */
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue STONEGRASS_MOTION;
    /** The bead sea drawn by its shader (client/BeadSurface). */
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue BEAD_SEA_DETAIL;

    static {
        var b = new net.neoforged.neoforge.common.ModConfigSpec.Builder();
        b.comment("Rendering").push("rendering");
        STONEGRASS_MOTION = b.comment("Stonegrass pulls in as things move near it (off: it always stands).")
                .translation("stormlight_archive.configuration.stonegrass_motion")
                .define("stonegrass_motion", true);
        BEAD_SEA_DETAIL = b.comment("Shadesmar's sea near you is drawn bead by bead and heaves (off: a still, plainer sea).")
                .translation("stormlight_archive.configuration.bead_sea_detail")
                .define("bead_sea_detail", true);
        b.pop();
        CLIENT_SPEC = b.build();
    }

    public SAClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, CLIENT_SPEC);
        NeoForge.EVENT_BUS.addListener(StonegrassMotion::tick);
        NeoForge.EVENT_BUS.addListener(StonegrassMotion::onLevelUnload);
        BeadSeaClient.register(); // under the beads: fog, and the ripples on top
        NeoForge.EVENT_BUS.addListener(DevScript::tick); // dev only: off unless -Dstormlight_archive.devscript is set
        // Roshar's and Shadesmar's painted maps in the API's ink map (the map key, teleport: client/RosharAtlas)
        MapNet.clientHandler = RosharAtlas::open;
        RosharAtlas.register();
        // highstorms: the wall coming, the storm's fog (client/HighstormSky); spheres glow when infused
        NeoForge.EVENT_BUS.addListener(HighstormSky::fog);
        NeoForge.EVENT_BUS.addListener(HighstormSky::fogColor);
        NeoForge.EVENT_BUS.addListener(HighstormSky::render);
        NeoForge.EVENT_BUS.addListener(HighstormSky::tick);
        com.porcupinestudios.ringbearer.api.client.SkyLayers.add(HighstormSky::drawSky);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerBelowAll(HighstormSky.OVERLAY, HighstormSky::overlay));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterGuiLayersEvent e) ->
                e.registerBelowAll(com.porcupinestudios.stormlight.StormlightArchive.id("beads"), BeadSeaClient::overlay));
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent e) ->
                e.registerReloadListener(com.porcupinestudios.stormlight.client.highstorm.HighstormLook.RELOAD));
        com.porcupinestudios.stormlight.compat.dh.DhHighstorm.init();
        modBus.addListener(ShadesmarSky::register);
        modBus.addListener(SAClient::shaders);
        modBus.addListener((net.neoforged.neoforge.client.event.ModelEvent.RegisterGeometryLoaders e) ->
                e.register(com.porcupinestudios.stormlight.StormlightArchive.id("firm_beads"), new FirmBeadsModel.Loader()));
        modBus.addListener((net.neoforged.neoforge.client.event.ModelEvent.BakingCompleted e) -> SoulPicture.forget());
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
        com.porcupinestudios.stormlight.client.fauna.FaunaClient.init(modBus); // axehounds, chasmfiends, skyeels
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.CREMLING.get(), CremlingRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.LURG.get(), LurgRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.MARAT_DISC.get(), MaratDiscRenderer::new));
        modBus.addListener((net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e) ->
                e.registerEntityRenderer(com.porcupinestudios.stormlight.entity.SAEntities.STORM_DEBRIS.get(),
                        c -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(c, 2.5f, false)));
    }

    /** Shadesmar's shaders: the bead sea, its sky and the view under the beads. */
    private static void shaders(net.neoforged.neoforge.client.event.RegisterShadersEvent e) {
        shader(e, "bead_sea", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, s -> BeadSurface.shader = s);
        shader(e, "shadesmar_sky", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION, s -> ShadesmarSky.shader = s);
        shader(e, "under_beads", com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION, s -> BeadSeaClient.underBeads = s);
    }

    /** A shader a graphics card won't take is left out: what it draws has a plainer way to be drawn. */
    private static void shader(net.neoforged.neoforge.client.event.RegisterShadersEvent e, String name,
            com.mojang.blaze3d.vertex.VertexFormat format,
            java.util.function.Consumer<net.minecraft.client.renderer.ShaderInstance> to) {
        to.accept(null);
        try {
            e.registerShader(new net.minecraft.client.renderer.ShaderInstance(e.getResourceProvider(),
                    StormlightArchive.id(name), format), to);
        } catch (java.io.IOException | RuntimeException ex) {
            StormlightArchive.LOG.error("[beads] shader {} can't be loaded", name, ex);
        }
    }
}
