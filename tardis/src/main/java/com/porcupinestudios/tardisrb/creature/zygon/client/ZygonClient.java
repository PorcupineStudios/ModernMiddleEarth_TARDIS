package com.porcupinestudios.tardisrb.creature.zygon.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.zygon.Zygons;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Zygons' client side. Never referenced from common code. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ZygonClient {
    private ZygonClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Zygons.ZYGON.get(), ZygonRenderer::new);
        event.registerEntityRenderer(Zygons.SKARASEN.get(), SkarasenRenderer::new);
        event.registerBlockEntityRenderer(Zygons.POD_BE.get(), PodRenderer::new);
    }
}
