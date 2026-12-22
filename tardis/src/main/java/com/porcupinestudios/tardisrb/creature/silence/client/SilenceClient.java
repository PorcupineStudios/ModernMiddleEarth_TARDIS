package com.porcupinestudios.tardisrb.creature.silence.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import com.porcupinestudios.tardisrb.creature.silence.SilenceNet;
import com.porcupinestudios.tardisrb.creature.silence.item.NanoRecorderItem;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The Silence's client setup. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SilenceClient {
    private SilenceClient() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SilentModel.LAYER, SilentShape::create);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Silence.SILENT.get(), SilentRenderer::new);
        event.registerEntityRenderer(Silence.CONFESSOR.get(), SilentRenderer::new);
        event.registerEntityRenderer(Silence.ORDER_AGENT.get(), OrderAgentRenderer::new);
    }

    @SubscribeEvent
    public static void players(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer r) {
                r.addLayer(new TallyLayer(r));
            }
        }
    }

    @SubscribeEvent
    public static void gui(RegisterGuiLayersEvent event) {
        event.registerAboveAll(TardisRB.id("silence"), Amnesia::draw);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(Silence.NANO_RECORDER.get(), TardisRB.id("unheard"),
                (stack, level, entity, seed) -> NanoRecorderItem.of(stack).unheard() > 0 ? 1 : 0));
        if (net.neoforged.fml.ModList.get().isLoaded("curios")) {
            event.enqueueWork(() -> com.porcupinestudios.tardisrb.compat.curios.CuriosEyeDriveClient.init());
        }
        Amnesia.init();
        SilenceNet.playHandler = PlaybackScreen::open;
        NeoForge.EVENT_BUS.addListener(Amnesia::tick);
        NeoForge.EVENT_BUS.addListener(Amnesia::walk);
        NeoForge.EVENT_BUS.addListener(Amnesia::before);
        NeoForge.EVENT_BUS.addListener(Amnesia::after);
        NeoForge.EVENT_BUS.addListener(Amnesia::afterAll);
        NeoForge.EVENT_BUS.addListener(Amnesia::leave);
        NeoForge.EVENT_BUS.addListener(TallyLayer::arm);
    }
}
