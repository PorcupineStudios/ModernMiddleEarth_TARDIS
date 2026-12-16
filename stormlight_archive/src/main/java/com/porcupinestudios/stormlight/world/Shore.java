package com.porcupinestudios.stormlight.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Helpers for features that stand on a coast: which way the sea is, and the ground under a column. */
public final class Shore {
    /** The nearest sea in the four directions within {@code reach} of a column: its direction and distance. */
    public record Sea(Direction dir, int distance) {
    }

    private Shore() {
    }

    /** The nearest water in the four directions within reach, or null if none (or if the column itself is water). */
    public static Sea nearest(WorldGenLevel level, int x, int z, int reach) {
        if (water(level, x, z)) {
            return null;
        }
        Sea best = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 1; i <= reach; i++) {
                if (water(level, x + d.getStepX() * i, z + d.getStepZ() * i)) {
                    if (best == null || i < best.distance()) {
                        best = new Sea(d, i);
                    }
                    break;
                }
            }
        }
        return best;
    }

    public static boolean water(WorldGenLevel level, int x, int z) {
        int y = FeatureSurface.height(level, x, z) - 1;
        return level.getBlockState(new BlockPos(x, y, z)).is(Blocks.WATER);
    }

    /** The first open block over solid ground (plants, leaves and logs count as open). */
    public static BlockPos ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, FeatureSurface.height(level, x, z), z);
        while (m.getY() > level.getMinBuildHeight() + 1) {
            BlockState below = level.getBlockState(m.below());
            if (!below.isAir() && !below.canBeReplaced() && !below.is(net.minecraft.tags.BlockTags.LEAVES)
                    && !below.is(net.minecraft.tags.BlockTags.LOGS)) {
                break;
            }
            m.move(0, -1, 0);
        }
        return m.immutable();
    }
}
