package com.porcupinestudios.tardisrb.creature.vashta.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaContent;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaNet;
import com.porcupinestudios.tardisrb.creature.vashta.gear.ContainmentJarItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The client's side of the Vashta Nerada. Never referenced from common code. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class VashtaClient {
    private VashtaClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(VashtaContent.SWARM.get(), SwarmRenderer::new);
        event.registerEntityRenderer(VashtaContent.SUIT.get(), SuitRenderer::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        VashtaNet.clientHandler = ParleyScreen::show;
        NeoForge.EVENT_BUS.addListener(ExtraShadows::render);
        NeoForge.EVENT_BUS.addListener(TorchBeam::render);
        event.enqueueWork(() -> ItemProperties.register(VashtaContent.JAR.get(), TardisRB.id("full"),
                (stack, level, holder, seed) -> ContainmentJarItem.mass(stack) > 0 ? 1 : 0));
    }
}
