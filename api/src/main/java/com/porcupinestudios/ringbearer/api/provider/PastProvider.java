package com.porcupinestudios.ringbearer.api.provider;

import com.porcupinestudios.ringbearer.api.paradox.Past;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/**
 * Which past a player stands in (a crew's stay in a moment, the past of which dimension), for the paradox meter. The
 * mod that makes past worlds answers; a player only seeing a moment (no past world) has none.
 */
@FunctionalInterface
public interface PastProvider {
    Optional<Past> pastOf(ServerPlayer player);
}
