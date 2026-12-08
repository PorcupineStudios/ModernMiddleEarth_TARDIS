package com.porcupinestudios.ringbearer.api.world;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * A world players can start in: its dimension (always the same id, in every save) and how to find a good spawn there.
 * Registered with {@link com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent#startWorld}; the first
 * registered is the default start unless the config {@code worlds.startWorld} names another. The vanilla Overworld is
 * always a start world and needs no registration.
 *
 * @param dimension the world's dimension
 * @param spawn finds the spawn in that level, once per save; empty = the ground at (0, 0)
 */
public record StartWorld(ResourceKey<Level> dimension, SpawnFinder spawn) {
    /** Finds a world's spawn. Called once per save on the server thread; may generate chunks. */
    @FunctionalInterface
    public interface SpawnFinder {
        Optional<BlockPos> find(ServerLevel level);
    }
}
