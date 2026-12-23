package com.porcupinestudios.stormlight.surge;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Stormlight left working on a place until game tick {@code until}: a coat that sticks (Adhesion), a point things fall
 * toward (Gravitation), ground without friction (Abrasion), a wall of light (Illumination).
 *
 * @param box      where it reaches
 * @param pos      the block it is on, or the centre of a pull
 * @param strength the kind's own number: slowing for a coat, the pull, a slip's chance a tick
 * @param look     what an illusory wall is made of (a coat: the coated block, gone when that changes)
 */
public record SurgeField(int id, Kind kind, AABB box, BlockPos pos, long until, UUID owner, double strength,
        BlockState look) {
    public enum Kind { STICK, PULL, SLICK, WALL }
}
