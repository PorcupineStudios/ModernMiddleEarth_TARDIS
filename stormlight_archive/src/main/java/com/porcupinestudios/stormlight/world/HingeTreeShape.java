package com.porcupinestudios.stormlight.world;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The blocks of a hinge tree past its foot (docs/plans/roshar-regions/babatharnam.md): the trunk running from the
 * foot along {@code along} (up when standing, along the ground when lying) and its crown at the end. Shared by the
 * worldgen feature and the foot that lays the tree down for a highstorm and raises it after
 * ({@link com.porcupinestudios.stormlight.block.HingeFootBlock}), so both build the same tree. The same foot always
 * gives the same crown.
 */
public final class HingeTreeShape {
    private HingeTreeShape() {}

    /** Position to block, trunk first (all trunk entries are logs), then the crown. */
    public static Map<BlockPos, BlockState> of(BlockPos foot, Direction along, int length, BlockState log, BlockState leaf) {
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        BlockState trunk = log.hasProperty(RotatedPillarBlock.AXIS) ? log.setValue(RotatedPillarBlock.AXIS, along.getAxis()) : log;
        for (int i = 1; i <= length; i++) {
            out.put(foot.relative(along, i), trunk);
        }
        BlockPos end = foot.relative(along, length + 1);
        if (along.getAxis().isHorizontal()) {
            // a crown pressed flat: a low fan spreading from the trunk's end, two blocks high at most
            Direction side = along.getClockWise();
            for (int a = 0; a <= 2; a++) {
                for (int s = -2; s <= 2; s++) {
                    for (int y = 0; y <= (Math.abs(s) < 2 && a < 2 ? 1 : 0); y++) {
                        if (Math.abs(s) + a > 3 || (Math.abs(s) == 2 && a == 2)) {
                            continue;
                        }
                        out.putIfAbsent(end.relative(along, a).relative(side, s).above(y), leaf);
                    }
                }
            }
        } else {
            // an umbrella tuft: a wide flat layer and a smaller one over it, with fronds drooping at the rim
            long seed = Mth.getSeed(foot);
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int d = Math.abs(dx) + Math.abs(dz);
                    if (d <= 3) {
                        out.putIfAbsent(end.offset(dx, -1, dz), leaf);
                    }
                    if (d <= 1) {
                        out.putIfAbsent(end.offset(dx, 0, dz), leaf);
                    }
                    if (d == 3 && Math.floorMod(seed >> ((dx + 2) * 5 + dz + 2), 3) == 0) {
                        out.putIfAbsent(end.offset(dx, -2, dz), leaf);
                    }
                }
            }
        }
        return out;
    }
}
