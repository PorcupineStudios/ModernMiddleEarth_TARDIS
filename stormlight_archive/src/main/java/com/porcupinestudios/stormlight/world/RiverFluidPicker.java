package com.porcupinestudios.stormlight.world;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;

/**
 * Roshar's fluids for the chunk generator: the sea (from the noise settings, below sea level) and the rivers' water
 * above it ({@link RosharRivers#fluidLevel}), so a river's still reaches fill as the land is made, like the sea. Fitted
 * to Roshar's noise settings by {@code NoiseBasedChunkGeneratorMixin}. The disabled aquifer Roshar uses never schedules
 * fluid updates, so the water lies still where it is made.
 */
public final class RiverFluidPicker implements Aquifer.FluidPicker {
    private static final int SLOTS = 64;

    private static final class Columns {
        final long[] keys = new long[SLOTS];
        final int[] level = new int[SLOTS];

        Columns() {
            java.util.Arrays.fill(keys, Long.MIN_VALUE);
        }
    }

    private static final ThreadLocal<Columns> COLUMNS = ThreadLocal.withInitial(Columns::new);

    private final Aquifer.FluidPicker sea;
    private final int seaLevel;
    private final BlockState water;
    private final Aquifer.FluidStatus[] byLevel;
    private final int top;

    public RiverFluidPicker(Aquifer.FluidPicker sea, int seaLevel, BlockState water) {
        this.sea = sea;
        this.seaLevel = seaLevel;
        this.water = water;
        this.top = RosharRivers.get().maxLevel();
        this.byLevel = new Aquifer.FluidStatus[Math.max(0, top - seaLevel + 1)];
    }

    @Override
    public Aquifer.FluidStatus computeFluid(int x, int y, int z) {
        if (y < seaLevel || y >= top) {
            return sea.computeFluid(x, y, z);
        }
        Columns c = COLUMNS.get();
        long key = (long) x << 32 | (z & 0xFFFFFFFFL);
        int slot = (x * 31 + z * 17) & (SLOTS - 1);
        if (c.keys[slot] != key) {
            c.keys[slot] = key;
            c.level[slot] = RosharRivers.get().fluidLevel(RosharMap.get().unwrapX(x), z);
        }
        int level = c.level[slot];
        if (level <= y || level <= seaLevel) {
            return sea.computeFluid(x, y, z);
        }
        int i = level - seaLevel;
        Aquifer.FluidStatus status = byLevel[i];
        if (status == null) {
            byLevel[i] = status = new Aquifer.FluidStatus(level, water);
        }
        return status;
    }
}
