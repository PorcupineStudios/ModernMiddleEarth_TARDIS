package com.porcupinestudios.ringbearer.api.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * The world as {@link RoutePlanner} sees it: a block stops a body when it blocks motion; unloaded chunks count as rock,
 * so a route never runs into one. Looked up once a block per plan.
 */
public final class LevelVoxels implements RoutePlanner.Voxels {
    private final Level level;
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private final it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap seen = new it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap();

    public LevelVoxels(Level level) {
        this.level = level;
    }

    @Override
    public boolean solid(int x, int y, int z) {
        long k = BlockPos.asLong(x, y, z);
        if (seen.containsKey(k)) {
            return seen.get(k);
        }
        pos.set(x, y, z);
        boolean s;
        if (y < level.getMinBuildHeight()) {
            s = true;
        } else if (y >= level.getMaxBuildHeight()) {
            s = false;
        } else if (!level.isLoaded(pos)) {
            s = true;
        } else {
            s = level.getBlockState(pos).blocksMotion();
        }
        seen.put(k, s);
        return s;
    }
}
