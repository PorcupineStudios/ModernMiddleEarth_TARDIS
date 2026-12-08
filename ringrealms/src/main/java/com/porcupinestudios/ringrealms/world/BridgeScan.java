package com.porcupinestudios.ringrealms.world;

import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A bridge registered with a Building Plaque ({@code docs/plans/ring-realms-trade.md}, part 4): the deck is the solid
 * blocks over water reachable from beside the plaque, at one height; it must touch land on two sides that its span
 * keeps apart. The scan's {@code floor} is the deck's cells over water.
 */
public final class BridgeScan {
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private BridgeScan() {}

    private static boolean solid(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return !s.isAir() && s.getFluidState().isEmpty() && !s.getCollisionShape(level, p).isEmpty();
    }

    /** Whether water lies under {@code deck} within {@code clearance} blocks, with nothing solid between. */
    public static boolean overWater(ServerLevel level, BlockPos deck, int clearance) {
        BlockPos.MutableBlockPos p = deck.mutable();
        for (int i = 0; i < clearance; i++) {
            p.move(0, -1, 0);
            if (level.getFluidState(p).is(FluidTags.WATER)) {
                return true;
            }
            if (solid(level, p)) {
                return false;
            }
        }
        return false;
    }

    /** A deck cell: solid, with water under it. */
    private static boolean deck(ServerLevel level, BlockPos p, int clearance) {
        return solid(level, p) && overWater(level, p, clearance);
    }

    /** Land at a deck's end: solid at about the deck's height, standing on ground (not over water). */
    private static boolean land(ServerLevel level, int x, int y, int z, int clearance) {
        for (int dy = 1; dy >= -1; dy--) {
            BlockPos p = new BlockPos(x, y + dy, z);
            if (solid(level, p) && !overWater(level, p, clearance)) {
                return true;
            }
        }
        return false;
    }

    /** The deck cell to start from: under or beside one of the plaque's starts. */
    private static Optional<BlockPos> start(ServerLevel level, BlockPos plaque, int clearance) {
        for (BlockPos s : PlaqueBlock.starts(level, plaque)) {
            for (int dy = 0; dy >= -3; dy--) {
                for (int[] d : new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    BlockPos p = s.offset(d[0], dy, d[1]);
                    if (level.isLoaded(p) && deck(level, p, clearance)) {
                        return Optional.of(p);
                    }
                }
            }
        }
        return Optional.empty();
    }

    public static SiteScan.Result scan(ServerLevel level, BlockPos plaque, SiteTypeDef.Bridge bridge, int maxCells) {
        int clearance = bridge.maxClearance();
        BlockPos first = start(level, plaque, clearance).orElse(null);
        if (first == null) {
            return new SiteScan.Result(false, "no deck over water beside the plaque", List.of(), Map.of());
        }
        int y = first.getY();
        Set<Long> seen = new HashSet<>();
        List<BlockPos> span = new ArrayList<>();
        Set<Long> ends = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(first);
        seen.add(first.asLong());
        while (!queue.isEmpty()) {
            BlockPos c = queue.poll();
            span.add(c);
            if (span.size() > maxCells) {
                return new SiteScan.Result(false, "the deck runs on past " + maxCells + " blocks", List.of(), Map.of());
            }
            for (int[] d : SIDES) {
                BlockPos n = c.offset(d[0], 0, d[1]);
                if (!seen.add(n.asLong())) {
                    continue;
                }
                if (!level.isLoaded(n)) {
                    return new SiteScan.Result(false, SiteScan.UNLOADED, List.of(), Map.of());
                }
                if (deck(level, n, clearance)) {
                    queue.add(n);
                } else if (land(level, n.getX(), y, n.getZ(), clearance)) {
                    ends.add(BlockPos.asLong(n.getX(), 0, n.getZ()));
                }
            }
        }
        if (groups(ends) < 2) {
            return new SiteScan.Result(false, ends.isEmpty() ? "the deck touches no land"
                    : "the deck reaches land on one side only", List.of(), Map.of());
        }
        return new SiteScan.Result(true, "", span, Map.of());
    }

    /** How many separate stretches of bank the ends make (touching cells, corners too, are one). */
    private static int groups(Set<Long> ends) {
        Set<Long> left = new HashSet<>(ends);
        int n = 0;
        while (!left.isEmpty()) {
            n++;
            ArrayDeque<Long> q = new ArrayDeque<>();
            Long s = left.iterator().next();
            left.remove(s);
            q.add(s);
            while (!q.isEmpty()) {
                BlockPos p = BlockPos.of(q.poll());
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        long k = BlockPos.asLong(p.getX() + dx, 0, p.getZ() + dz);
                        if (left.remove(k)) {
                            q.add(k);
                        }
                    }
                }
            }
        }
        return n;
    }
}
