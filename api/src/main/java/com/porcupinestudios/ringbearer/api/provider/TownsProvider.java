package com.porcupinestudios.ringbearer.api.provider;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * Says where people live together (Ring Realms' colonies), for creatures that come for a town or hide in one.
 * Asked on the server.
 */
public interface TownsProvider {
    /**
     * A town.
     *
     * @param id stays the same for as long as the town stands
     * @param centre where it is run from
     * @param people how many live there, whether they have bodies in the world now or not
     */
    record Town(UUID id, BlockPos centre, int people) {}

    /** The nearest town whose centre is within {@code range} blocks of a place, if this mod has one there. */
    Optional<Town> town(ServerLevel level, BlockPos pos, double range);

    /**
     * Somebody made up who could have come to live in a town: the body of one of its peoples with a look and a name,
     * not added to the world and known to nobody. For impostors to look like: copy it, don't spawn it.
     */
    Optional<LivingEntity> stranger(ServerLevel level, Town town, RandomSource random);
}
