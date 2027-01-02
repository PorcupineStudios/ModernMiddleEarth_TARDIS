package com.porcupinestudios.tardisengine;

import com.porcupinestudios.tardisengine.world.EngineCommand;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** TARDIS Engine: build an engine from generic parts. Read {@code engine/CLAUDE.md} first. */
@Mod(TardisEngine.MOD_ID)
public final class TardisEngine {
    public static final String MOD_ID = "tardis_engine";

    public TardisEngine(IEventBus bus) {
        EngineRegistry.register(bus);
        bus.addListener((RegisterCapabilitiesEvent e) -> e.registerBlockEntity(Capabilities.ItemHandler.BLOCK, EngineRegistry.HATCH_BE.get(),
                (hatch, side) -> hatch));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new EngineData()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> EngineCommand.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel s) {
                EngineWorld.get(s).tick();
            }
        });
    }
}
