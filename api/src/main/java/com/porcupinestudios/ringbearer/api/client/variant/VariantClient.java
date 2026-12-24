package com.porcupinestudios.ringbearer.api.client.variant;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** Client set-up for mob variants: the skin recipe loader and the 3D parts layer on every living renderer. */
public final class VariantClient {
    private VariantClient() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(VariantSkins.INSTANCE));
        modBus.addListener(VariantClient::addLayers);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addLayers(EntityRenderersEvent.AddLayers e) {
        for (var type : e.getEntityTypes()) {
            EntityRenderer<?> renderer = e.getRenderer(type);
            if (renderer instanceof LivingEntityRenderer living) {
                addParts(living);
            }
        }
    }

    /**
     * Lets a renderer draw variants' 3D parts. Every registered living renderer has them already: call this only for one
     * held inside another, which the game doesn't know of (LOTR's creatures inside its NPC renderer).
     */
    public static <T extends LivingEntity, M extends EntityModel<T>> void addParts(LivingEntityRenderer<T, M> renderer) {
        renderer.addLayer(new VariantPartsLayer<>(renderer));
    }
}
