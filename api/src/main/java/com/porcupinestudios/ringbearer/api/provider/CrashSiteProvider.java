package com.porcupinestudios.ringbearer.api.provider;

import java.util.Optional;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * Overrides which dimension the TARDIS wreck lands in (normally the start world, {@code world.Worlds#start}). No mod
 * shipped here answers; with no answer the wreck lands in the start world.
 */
@FunctionalInterface
public interface CrashSiteProvider {
    Optional<ResourceKey<Level>> startDimension(MinecraftServer server);
}
