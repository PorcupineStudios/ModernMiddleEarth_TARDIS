package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/** The Sontarans' client side. Never referenced from common code. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SontaranClient {
    private SontaranClient() {}

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SontaranModel.LAYER, SontaranModel::layer);
        event.registerLayerDefinition(SuitModel.LAYER, SuitModel::layer);
    }

    @SubscribeEvent
    public static void items(RegisterClientExtensionsEvent event) {
        event.registerItem(SuitModel.extension(), Sontarans.SUIT.values().stream().map(DeferredItem::get)
                .toArray(Item[]::new));
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Sontarans.SONTARAN.get(), SontaranRenderer::new);
        event.registerEntityRenderer(Sontarans.BOLT.get(), BoltRenderer::new);
        event.registerEntityRenderer(Sontarans.GRENADE_ENTITY.get(), ThrownItemRenderer::new);
        event.registerBlockEntityRenderer(Sontarans.VAT_BE.get(), CloneVatRenderer::new);
        event.registerEntityRenderer(Sontarans.SPHERE.get(), SphereRenderer::new);
    }
}
