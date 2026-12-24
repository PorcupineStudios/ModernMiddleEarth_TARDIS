package com.porcupinestudios.tardisrb.creature.silurian.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.silurian.SilurianNet;
import com.porcupinestudios.tardisrb.creature.silurian.Silurians;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The Silurians' client side. Never referenced from common code. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SilurianClient {
    private SilurianClient() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SilurianModel.LAYER, SilurianModel::layer);
        event.registerLayerDefinition(RaptorModel.LAYER, RaptorModel::layer);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Silurians.SILURIAN.get(), SilurianRenderer::new);
        event.registerEntityRenderer(Silurians.RAPTOR.get(), RaptorRenderer::new);
        event.registerEntityRenderer(Silurians.SNARE.get(), NoopRenderer::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        SilurianNet.beamHandler = BeamRenderer::add;
        SilurianNet.talkHandler = TalkScreen::show;
        NeoForge.EVENT_BUS.addListener(BeamRenderer::render);
    }
}
