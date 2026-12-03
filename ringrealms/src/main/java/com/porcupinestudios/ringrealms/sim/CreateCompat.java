package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RingRealms;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * The Create patch is a built-in data pack ({@code resources/compat/create}), on only when Create is installed and
 * above Create's own data: it removes the sequenced assembly recipe for precision mechanisms (colonists make them by
 * hand) and adds the tinker's job and its research. Ring Realms never loads a Create class.
 */
public final class CreateCompat {
    public static final String CREATE = "create";

    private CreateCompat() {}

    public static void register(IEventBus modBus) {
        modBus.addListener((AddPackFindersEvent e) -> {
            if (ModList.get().isLoaded(CREATE)) {
                e.addPackFinders(RingRealms.id("compat/create"), PackType.SERVER_DATA,
                        Component.literal("Ring Realms: Create patch"), PackSource.BUILT_IN, true, Pack.Position.TOP);
            }
        });
    }
}
