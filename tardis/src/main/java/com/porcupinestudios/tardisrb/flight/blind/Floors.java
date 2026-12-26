package com.porcupinestudios.tardisrb.flight.blind;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The floors of a column (Kayla 2026-12-26): the surface is floor 0, the first cave below it floor 1, and so on, however
 * many blocks apart they are. The ship only reaches floor 0 for now; {@link #find} already lists the deeper ones, so
 * an upgrade that reaches them passes a bigger {@code reach} to {@link #land}.
 */
public final class Floors {
    /** The spot to stand on ({@code pos}) on floor {@code level}. */
    public record Floor(int level, BlockPos pos) {}

    private Floors() {}

    /**
     * The column's floors, top first, down to floor {@code deepest}. Loads the chunk. Trees don't count as ground. A
     * surface under water or lava can't be stood on, so then the list has no floor 0.
     */
    public static List<Floor> find(ServerLevel level, int x, int z, int deepest) {
        List<Floor> out = new ArrayList<>();
        int number = -1;
        boolean open = true; // whether there was room above the block looked at: the sky, to start with
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int top = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        for (int y = top; y > level.getMinBuildHeight() && number < deepest; y--) {
            BlockState s = level.getBlockState(at.set(x, y, z));
            boolean ground = !s.getCollisionShape(level, at).isEmpty() && !s.is(BlockTags.LEAVES)
                    && !s.is(BlockTags.LOGS);
            boolean wet = !s.getFluidState().isEmpty();
            if ((ground || wet) && open) {
                number++;
                BlockPos stand = new BlockPos(x, y + 1, z);
                if (!wet && s.isFaceSturdy(level, at, Direction.UP) && room(level, stand)) {
                    out.add(new Floor(number, stand));
                }
            }
            open = !ground && !wet;
        }
        return out;
    }

    /** The nearest spot to land within {@code radius} of a column, on a floor no deeper than {@code reach}. */
    public static Optional<BlockPos> land(ServerLevel level, int x, int z, int radius, int reach) {
        BlockPos best = null;
        int bestAway = Integer.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int away = dx * dx + dz * dz;
                if (away >= bestAway || !level.getWorldBorder().isWithinBounds(x + dx, z + dz)) {
                    continue;
                }
                List<Floor> floors = find(level, x + dx, z + dz, reach);
                if (!floors.isEmpty()) {
                    best = floors.get(floors.size() - 1).pos();
                    bestAway = away;
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean room(ServerLevel level, BlockPos p) {
        return free(level, p) && free(level, p.above());
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.canBeReplaced() && s.getFluidState().isEmpty();
    }
}
