package com.porcupinestudios.ringbearer.api.provider;

import java.util.Optional;
import net.minecraft.world.level.Level;

/**
 * Says what season it is at a place. Asked on the server and on the client, so a provider answers for both kinds of
 * {@link Level} or returns empty. The LOTR port answers for Middle-earth from the Shire Reckoning calendar; with no
 * answer, {@link Providers#season} gives {@link Season#NONE}.
 */
@FunctionalInterface
public interface SeasonProvider {
    Optional<Season> season(Level level, double x, double z);
}
