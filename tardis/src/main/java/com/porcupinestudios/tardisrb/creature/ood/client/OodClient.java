package com.porcupinestudios.tardisrb.creature.ood.client;

import com.porcupinestudios.ringbearer.api.client.ColonistHeads;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.ood.OodContent;
import com.porcupinestudios.tardisrb.creature.ood.OodNet;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The Ood on the client. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class OodClient {
    private OodClient() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(OodModel.LAYER, OodShape::whole);
        event.registerLayerDefinition(OodModel.HEAD, OodShape::head);
        ColonistHeads.register(OodContent.RACE, new ColonistHeads.Head(OodModel.HEAD,
                TardisRB.id("textures/entity/ood/free.png"), true));
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(OodContent.OOD.get(), OodRenderer::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        OodNet.clientHandler = OodScreen::show;
        NeoForge.EVENT_BUS.addListener(MindLights::render);
    }
}
