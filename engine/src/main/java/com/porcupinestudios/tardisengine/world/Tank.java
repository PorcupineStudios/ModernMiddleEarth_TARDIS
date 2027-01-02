package com.porcupinestudios.tardisengine.world;

import com.porcupinestudios.tardisengine.sim.Node;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;

/** One closed tank: its inside (every block of it, pipes and tubes not counted), its outside, and what it holds. */
public final class Tank {
    public final LongOpenHashSet cells;
    public final LongOpenHashSet walls = new LongOpenHashSet();
    /** Walls that only touch its edges and corners: they hold nothing, but glow along. */
    public final LongOpenHashSet frame = new LongOpenHashSet();
    public Node node = new Node();
    /** The heat a second ago, to notice a shock. */
    double before = Double.NaN;
    double shock = Double.MAX_VALUE;

    Tank(LongOpenHashSet cells) {
        this.cells = cells;
    }

    boolean touches(Tank o) {
        for (long c : cells) {
            if (o.cells.contains(c)) {
                return true;
            }
        }
        return false;
    }

    BlockPos middle() {
        double x = 0;
        double y = 0;
        double z = 0;
        for (long c : cells) {
            x += BlockPos.getX(c);
            y += BlockPos.getY(c);
            z += BlockPos.getZ(c);
        }
        int n = Math.max(1, cells.size());
        return BlockPos.containing(x / n + 0.5, y / n + 0.5, z / n + 0.5);
    }
}
