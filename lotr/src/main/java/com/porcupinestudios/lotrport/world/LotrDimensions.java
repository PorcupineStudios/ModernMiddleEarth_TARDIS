package com.porcupinestudios.lotrport.world;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Middle-earth's dimension, {@code lotr_port:middle_earth}, in every world (as in LOTR 1.7.10): the Overworld stays
 * vanilla. Middle-earth is the start world unless the API config {@code worlds.startWorld} names another
 * ({@code ringbearer.api.world.Worlds}), so new players start and respawn in it.
 */
public final class LotrDimensions {
    public static final ResourceKey<Level> MIDDLE_EARTH = ResourceKey.create(Registries.DIMENSION,
            LotrPort.id("middle_earth"));

    private LotrDimensions() {}

    /** Whether this world starts in Middle-earth (new players, the TARDIS wreck, respawns without a bed). */
    public static boolean startsInMiddleEarth(MinecraftServer server) {
        return Worlds.start(server) == MIDDLE_EARTH;
    }

    public static boolean isMiddleEarth(Level level) {
        return level.dimension() == MIDDLE_EARTH;
    }

    /** Middle-earth's level, or null if a pack removed the dimension. */
    public static ServerLevel middleEarth(MinecraftServer server) {
        return server.getLevel(MIDDLE_EARTH);
    }

    /** The first open block above the ground at a column (loads the chunk). */
    public static BlockPos surface(ServerLevel level, int x, int z) {
        return Worlds.surface(level, x, z);
    }
}
