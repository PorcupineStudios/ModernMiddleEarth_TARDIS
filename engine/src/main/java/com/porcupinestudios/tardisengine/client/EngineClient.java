package com.porcupinestudios.tardisengine.client;

import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.TardisEngine;
import com.porcupinestudios.tardisengine.block.Parts;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** Red-hot metal, the numbers on sensors and the gunk behind an open hatch. */
@EventBusSubscriber(modid = TardisEngine.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class EngineClient {
    private static final int[] HEAT = {0xFFFFFF, 0xFFB09A, 0xFF7452, 0xFF4B22};

    private EngineClient() {
    }

    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Block e) {
        Block[] hot = BuiltInRegistries.BLOCK.entrySet().stream().filter(b -> b.getKey().location().getNamespace().equals(TardisEngine.MOD_ID))
                .map(java.util.Map.Entry::getValue).filter(b -> b.defaultBlockState().hasProperty(Parts.GLOW)).toArray(Block[]::new);
        e.register((s, level, pos, index) -> HEAT[s.getValue(Parts.GLOW)], hot);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerBlockEntityRenderer(EngineRegistry.SENSOR_BE.get(), SensorRenderer::new);
        e.registerBlockEntityRenderer(EngineRegistry.HATCH_BE.get(), HatchRenderer::new);
    }
}
