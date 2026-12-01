package com.porcupinestudios.ringbearer.api.provider;

import java.util.Optional;
import net.minecraft.world.level.Level;

/**
 * Says what the wind is at a place (at 10 m over the ground; {@link Wind#atHeight} gives other heights). Asked on
 * the server and on the client, so a provider answers for both kinds of {@link Level} or returns empty. The LOTR port
 * answers for Middle-earth from its weather model; with no answer, {@link Providers#wind} gives a default.
 */
@FunctionalInterface
public interface WindProvider {
    Optional<Wind> wind(Level level, double x, double y, double z);
}
