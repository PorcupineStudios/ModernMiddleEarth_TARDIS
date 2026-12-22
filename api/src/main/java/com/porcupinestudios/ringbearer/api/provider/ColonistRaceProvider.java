package com.porcupinestudios.ringbearer.api.provider;

import java.util.OptionalDouble;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * Says how willing a mod's people are to settle in someone's colony. What a race is like stays data (Ring Realms'
 * {@code data/<ns>/ringrealms/race/<id>.json}); this is only for what data can't know, such as what the Ood think of
 * the colony's owner. Server side only.
 */
public interface ColonistRaceProvider {
    /**
     * A factor on the race's own weight among newcomers: 0 = none will come, 1 = no opinion. Empty if this provider
     * doesn't speak for the race. A race whose file has weight 0 stays out whatever this says.
     *
     * @param level the colony's world
     * @param owner the colony's owner
     */
    OptionalDouble willing(ServerLevel level, UUID owner, ResourceLocation race);
}
