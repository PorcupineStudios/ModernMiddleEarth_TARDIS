package com.porcupinestudios.tardisrb.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.entity.TardisEntities;
import com.porcupinestudios.tardisrb.net.SkyNet;
import com.porcupinestudios.tardisrb.net.ArchitectNet;
import com.porcupinestudios.tardisrb.net.WorkshopNet;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/** Client setup. Never referenced from common code. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TardisClient {
    private TardisClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TardisBlocks.WINDER_BE.get(), ShaftRenderer::new);
        event.registerBlockEntityRenderer(TardisBlocks.ALTERNATOR_BE.get(), AlternatorRenderer::new);
        event.registerBlockEntityRenderer(TardisBlocks.CONSOLE_BE.get(), ConsoleRenderer::new);
        event.registerBlockEntityRenderer(TardisBlocks.EXTERIOR_BE.get(), ExteriorRenderer::new);
        event.registerBlockEntityRenderer(TardisBlocks.REPAIR_CORE_BE.get(), RepairCoreRenderer::new);
        event.registerBlockEntityRenderer(TardisBlocks.DRIVE_INPUT_BE.get(), DrivePortRenderer::new);
        event.registerBlockEntityRenderer(TardisBlocks.DRIVE_OUTPUT_BE.get(), DrivePortRenderer::new);
        event.registerBlockEntityRenderer(com.porcupinestudios.tardisrb.wiring.Wiring.PANEL_BE.get(),
                com.porcupinestudios.tardisrb.client.wiring.PanelRenderer::new);
        event.registerBlockEntityRenderer(com.porcupinestudios.tardisrb.wiring.Wiring.DESK_BE.get(),
                com.porcupinestudios.tardisrb.client.wiring.DeskRenderer::new);
        event.registerBlockEntityRenderer(com.porcupinestudios.tardisrb.wiring.Wiring.DISPLAY_BE.get(),
                com.porcupinestudios.tardisrb.client.wiring.DisplayRenderer::new);
        event.registerEntityRenderer(TardisEntities.BODY.get(), TardisBodyRenderer::new);
        event.registerEntityRenderer(TardisEntities.WORMHOLE.get(), WormholeRenderer::new);
        event.registerEntityRenderer(TardisEntities.ARC.get(), ArcRenderer::new);
        event.registerEntityRenderer(TardisEntities.DEMATERIALISING.get(), DematerialisingRenderer::new);
        event.registerEntityRenderer(TardisEntities.PILOT_CAMERA.get(),
                net.minecraft.client.renderer.entity.NoopRenderer::new);
    }

    /** Steam's look in tanks and pipes that draw it (engine/EngineFluids). */
    @SubscribeEvent
    public static void fluids(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        net.minecraft.resources.ResourceLocation still = TardisRB.id("block/engine/steam");
        event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions() {
            @Override
            public net.minecraft.resources.ResourceLocation getStillTexture() {
                return still;
            }

            @Override
            public net.minecraft.resources.ResourceLocation getFlowingTexture() {
                return still;
            }
        }, com.porcupinestudios.tardisrb.engine.EngineFluids.STEAM_TYPE.get());
    }

    /** The time vortex's sky settings (its tunnel is drawn by {@link VortexRenderer}); space's (no clouds); the interior's. */
    @SubscribeEvent
    public static void skies(RegisterDimensionSpecialEffectsEvent event) {
        event.register(TardisRB.id("time_vortex"), new VortexRenderer.Effects());
        event.register(TardisRB.id("space"), new SpaceSky());
        event.register(TardisRB.id("interior"), new InteriorSky());
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(PilotClient.UP);
        event.register(PilotClient.SETTLE);
        event.register(PilotClient.DOWN);
        event.register(ClientSpacePhysics.ROLL_LEFT);
        event.register(ClientSpacePhysics.ROLL_RIGHT);
        event.register(ClientSpacePhysics.ALIGN);
        com.porcupinestudios.tardisrb.client.time.TimeClient.keys(event);
    }

    @SubscribeEvent
    public static void reloads(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            PoliceBoxModel.reset();
            ConsoleModel.reset();
            ControlModels.reset();
            RepairCoreRenderer.reset();
        });
    }

    @SubscribeEvent
    public static void layers(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) {
        com.porcupinestudios.tardisrb.client.time.TimeClient.layers(event);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        if (com.porcupinestudios.tardisrb.compat.cyberman.CybermanCompat.loaded()) {
            com.porcupinestudios.tardisrb.compat.cyberman.client.CybermanClient.register();
        }
        com.porcupinestudios.tardisrb.client.time.TimeClient.init();
        com.porcupinestudios.tardisrb.client.wiring.WireClient.init();
        WorkshopNet.clientHandler = (view, ctx) -> WorkshopScreen.show(view);
        ArchitectNet.clientHandler = (view, ctx) -> ArchitectScreen.show(view);
        com.porcupinestudios.tardisrb.net.RegenNet.clientHandler = (state, ctx) -> RegenScreen.show(state);
        RegenHighlights.init();
        SkyNet.clientHandler = GlobeRenderer::set;
        SkyNet.clientMapHandler = GlobeRenderer::setMap;
        // the Artron Alternator's gear turns as a Flywheel visual (Create's cogwheel); its renderer adds the arms
        event.enqueueWork(() -> dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer
                .builder(TardisBlocks.ALTERNATOR_BE.get())
                .factory(com.simibubi.create.content.kinetics.base.SingleAxisRotatingVisual.of(
                        com.simibubi.create.AllPartialModels.SHAFTLESS_COGWHEEL))
                .skipVanillaRender(be -> false)
                .apply());
    }
}
