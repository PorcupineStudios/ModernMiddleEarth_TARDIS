package com.porcupinestudios.ringbearer.api.provider;

import java.util.List;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Roads for travellers who don't walk block by block (Ring Realms' caravans): whether a road passes near a column and
 * how good it is, without loading its chunk, and word that something travelled a route. The LOTR port answers for
 * Middle-earth from its map's roads and its road works. Server side only.
 */
public interface RoadProvider {
    /**
     * The best road passing within {@code radius} blocks of a block column (0: the column itself): empty if this
     * provider has no say there, else 0 (none) or a tier, higher better (1 a track, 2 a road, 3 a paved road). A road
     * over a river or lake is a bridge.
     */
    OptionalInt road(ServerLevel level, int x, int z, int radius);

    /**
     * Something travelled these points in order (a caravan's route, each point standing for the {@code radius}
     * blocks round it): wear the roads it followed.
     */
    default void travelled(ServerLevel level, List<BlockPos> route, int radius) {
    }
}
