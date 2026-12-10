package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.block.TardisBlocks;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

/** Finding the engine a port works for (plan: docs/plans/engine-room-and-rooms.md). */
public final class Engine {
    /** How far from a port its engine may be, in blocks each way. */
    public static final int REACH = 16;

    private Engine() {}

    /** Where each port's engine was last found, per level (pipes ask every tick; a search is 33^3 blocks). */
    private static final Map<BlockGetter, Map<BlockPos, BlockPos>> FOUND = new WeakHashMap<>();

    /** The firebox block of the engine nearest {@code port}, within {@link #REACH}. */
    public static Optional<BlockPos> find(BlockGetter level, BlockPos port) {
        Map<BlockPos, BlockPos> known = FOUND.computeIfAbsent(level, k -> new java.util.HashMap<>());
        BlockPos was = known.get(port);
        if (was != null && level.getBlockState(was).is(TardisBlocks.ENGINE.get())) {
            return Optional.of(was);
        }
        Optional<BlockPos> found = search(level, port);
        found.ifPresentOrElse(p -> known.put(port.immutable(), p), () -> known.remove(port));
        return found;
    }

    private static Optional<BlockPos> search(BlockGetter level, BlockPos port) {
        BlockPos best = null;
        double dist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(port.offset(-REACH, -REACH, -REACH), port.offset(REACH, REACH, REACH))) {
            if (level.getBlockState(p).is(TardisBlocks.ENGINE.get())) {
                double d = p.distSqr(port);
                if (d < dist) {
                    dist = d;
                    best = p.immutable();
                }
            }
        }
        return Optional.ofNullable(best);
    }
}
