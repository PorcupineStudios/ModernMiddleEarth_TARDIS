package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.block.TardisBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * What lines connect to at each port (docs/engine.md): the fuel hatch takes items, the water inlet water, the steam
 * outlet gives steam, from any side, handed through to the engine the port finds ({@link Engine#find}). A port with
 * no engine has nothing to offer.
 */
public final class EnginePorts {
    private EnginePorts() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(EnginePorts::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.ItemHandler.BLOCK,
                (level, pos, state, be, side) -> engine(level, pos) == null ? null : engine(level, pos).fuelIn(),
                TardisBlocks.FUEL_HATCH.get());
        event.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, be, side) -> engine(level, pos) == null ? null : engine(level, pos).waterIn(),
                TardisBlocks.WATER_INLET.get());
        event.registerBlock(Capabilities.FluidHandler.BLOCK,
                (level, pos, state, be, side) -> engine(level, pos) == null ? null : engine(level, pos).steamOut(),
                TardisBlocks.STEAM_OUTLET.get());
    }

    /** The working part of the engine a port at {@code pos} feeds, if there is one. */
    public static EngineBlockEntity engine(Level level, BlockPos pos) {
        return Engine.find(level, pos).map(p -> level.getBlockEntity(p) instanceof EngineBlockEntity e ? e : null)
                .orElse(null);
    }
}
