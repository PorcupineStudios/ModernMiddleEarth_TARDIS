package com.porcupinestudios.tardisrb.creature.vashta.library.client;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryNet;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** The client's side of the Great Library. Never referenced from common code. */
@EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class LibraryClient {
    private LibraryClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        LibraryNet.clientHandler = PageScreen::show;
    }
}
