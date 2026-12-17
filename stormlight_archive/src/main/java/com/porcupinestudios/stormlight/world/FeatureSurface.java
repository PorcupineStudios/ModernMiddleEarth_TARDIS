package com.porcupinestudios.stormlight.world;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The surface height a feature should read. During world generation that is the generation heightmap
 * ({@code WORLD_SURFACE_WG}); in a running world (a {@code /place feature}, a GameTest) the chunk keeps only the final
 * heightmaps up to date, and a generation one asked of it is worked out once and then goes stale, so read
 * {@code WORLD_SURFACE} there.
 */
public final class FeatureSurface {
    private FeatureSurface() {
    }

    public static int height(WorldGenLevel level, int x, int z) {
        return level.getHeight(level instanceof WorldGenRegion ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.WORLD_SURFACE, x, z);
    }
}
