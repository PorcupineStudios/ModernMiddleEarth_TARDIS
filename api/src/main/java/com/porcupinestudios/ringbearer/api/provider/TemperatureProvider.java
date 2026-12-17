package com.porcupinestudios.ringbearer.api.provider;

import java.util.OptionalDouble;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Says the air temperature at a place, in degrees Celsius, out in the open (no shelter, no fires). The LOTR port
 * answers for Middle-earth from its weather model; with no answer, {@link Providers#temperature} works one out from
 * the biome. Asked on the server; a provider may also answer on the client.
 */
@FunctionalInterface
public interface TemperatureProvider {
    OptionalDouble temperature(Level level, BlockPos pos);
}
