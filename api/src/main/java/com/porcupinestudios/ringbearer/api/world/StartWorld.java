package com.porcupinestudios.ringbearer.api.world;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * A world players can start in: its dimension (always the same id, in every save) and how to find a good spawn there.
 * Registered with {@link com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent#startWorld}; the one with
 * the highest priority (the first registered among equals) is the default start unless the config
 * {@code worlds.startWorld} names another. The vanilla Overworld is always a start world and needs no registration.
 * Shipped: Middle-earth (priority 10, the pack's home) and Roshar (0), so with both installed Middle-earth is the start.
 *
 * @param dimension the world's dimension
 * @param priority which world is the default start when several mods offer one (highest wins)
 * @param spawn finds the spawn in that level, once per save; empty = the ground at (0, 0)
 */
public record StartWorld(ResourceKey<Level> dimension, int priority, SpawnFinder spawn) {
    /** A start world of priority 0. */
    public StartWorld(ResourceKey<Level> dimension, SpawnFinder spawn) {
        this(dimension, 0, spawn);
    }

    /** Finds a world's spawn. Called once per save on the server thread; may generate chunks. */
    @FunctionalInterface
    public interface SpawnFinder {
        Optional<BlockPos> find(ServerLevel level);
    }
}
