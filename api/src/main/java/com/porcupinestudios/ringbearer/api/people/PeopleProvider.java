package com.porcupinestudios.ringbearer.api.people;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A mod whose people live on as data when their bodies don't (Ring Realms' colonists). Registered with
 * {@code RegisterProvidersEvent.people}; others ask through {@link People}. Server side only. An id the provider
 * doesn't know gets empty or false.
 */
public interface PeopleProvider {
    /** Who a body belongs to. */
    Optional<Person> person(LivingEntity body);

    Optional<Person> person(MinecraftServer server, UUID id);

    /**
     * Takes them out of their own life: no work, no needs, no new body, saved, until they are given back. The caller
     * gets rid of the body it has. False if they are dead or already held.
     */
    boolean hold(MinecraftServer server, UUID id, Hold hold);

    /** Their people find out about a secret hold. */
    void noticed(MinecraftServer server, UUID id);

    /**
     * Ends a hold. A body stands at {@code at} if they can walk home from there, otherwise they are simply home again.
     *
     * @param rescued they were freed from something, and remember it
     * @return false if they weren't held
     */
    boolean giveBack(ServerLevel level, UUID id, Vec3 at, float yaw, boolean rescued);

    /** They died where they were held, of {@code cause} (words). */
    boolean died(MinecraftServer server, UUID id, String cause);

    /**
     * Somebody made up, of the peoples who live around a place, whom nobody knows yet: a body not in the world, whose
     * saved data says who they are.
     */
    Optional<LivingEntity> stranger(ServerLevel level, BlockPos near, RandomSource random);

    /** A stranger ({@link #stranger}) now in the world asks to live with {@code host}'s people; false if there are none. */
    boolean settle(ServerLevel level, LivingEntity stranger, Player host);
}
