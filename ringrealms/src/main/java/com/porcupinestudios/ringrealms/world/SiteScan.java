package com.porcupinestudios.ringrealms.world;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The fence fill for work sites (Aaron, 2026-12-02): a fill over columns from the Site Marker that ignores height and
 * only asks two things of each column: is there a fence (or wall, or gate) at about the marker's height, and where is
 * its floor. A site must close within {@link #MAX_CELLS} columns.
 */
public final class SiteScan {
    public static final int MAX_CELLS = 4096;
    private static final int REACH = 3;

    public record Result(boolean closed, String problem, List<BlockPos> floor, Map<Block, Integer> contents,
            BlockPos leak) {
        public Result(boolean closed, String problem, List<BlockPos> floor, Map<Block, Integer> contents) {
            this(closed, problem, floor, contents, null);
        }

        /** Where the fence is open, when the scan could tell; else null. */
        public Optional<BlockPos> leakAt() {
            return Optional.ofNullable(leak);
        }

        public boolean unloaded() {
            return problem.equals(UNLOADED);
        }
    }

    /** The problem of a scan that reached an unloaded chunk: it says nothing about the site. */
    public static final String UNLOADED = "part of the site isn't loaded";

    private SiteScan() {}

    private static boolean fence(BlockState s) {
        return s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS) || s.is(BlockTags.FENCE_GATES);
    }

    /** Whether a column holds a fence within a block or two of {@code y}. */
    private static boolean fenced(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = -REACH; dy <= 1; dy++) {
            if (fence(level.getBlockState(p.set(x, y + dy, z)))) {
                return true;
            }
        }
        return false;
    }

    /** The floor of a column: the highest solid block from a little above {@code y} down; trees stand on it. */
    public static Optional<BlockPos> floor(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -6; dy--) {
            p.set(x, y + dy, z);
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.getCollisionShape(level, p).isEmpty() && !fence(s)
                    && !s.is(net.minecraft.tags.BlockTags.LOGS) && !s.is(net.minecraft.tags.BlockTags.LEAVES)) {
                return Optional.of(p.immutable());
            }
        }
        return Optional.empty();
    }

    public static Result scan(ServerLevel level, BlockPos marker) {
        int y = marker.getY();
        Set<Long> seen = new HashSet<>();
        Map<Long, Long> parent = new HashMap<>();
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] {marker.getX(), marker.getZ()});
        seen.add(BlockPos.asLong(marker.getX(), 0, marker.getZ()));
        List<BlockPos> floor = new ArrayList<>();
        Map<Block, Integer> contents = new HashMap<>();
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            if (!level.isLoaded(new BlockPos(c[0], y, c[1]))) {
                return new Result(false, UNLOADED, List.of(), Map.of());
            }
            if (floor.size() >= MAX_CELLS) {
                BlockPos at = gap(level, c[0], c[1], y, parent);
                return new Result(false, "not fenced in: more than " + MAX_CELLS + " blocks, a gap near "
                        + at.toShortString(), List.of(), Map.of(), at);
            }
            Optional<BlockPos> f = floor(level, c[0], y, c[1]);
            if (f.isPresent()) {
                BlockPos fp = f.get();
                floor.add(fp);
                contents.merge(level.getBlockState(fp).getBlock(), 1, Integer::sum);
                BlockState above = level.getBlockState(fp.above());
                if (!above.isAir()) {
                    contents.merge(above.getBlock(), 1, Integer::sum);
                }
            }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int nx = c[0] + d.getStepX();
                int nz = c[1] + d.getStepZ();
                long key = BlockPos.asLong(nx, 0, nz);
                if (seen.contains(key)) {
                    continue;
                }
                seen.add(key);
                if (!level.isLoaded(new BlockPos(nx, y, nz))) {
                    return new Result(false, UNLOADED, List.of(), Map.of());
                }
                if (!fenced(level, nx, y, nz)) {
                    parent.put(key, BlockPos.asLong(c[0], 0, c[1]));
                    queue.add(new int[] {nx, nz});
                }
            }
        }
        return new Result(true, "", floor, contents);
    }

    /**
     * Where the fill got out of the fence: walking back to the plaque, the column nearest it with fence on two opposite
     * sides (the missing post, the gap by a gate), else where it gave up. The y is the column's floor, or the plaque's.
     */
    private static BlockPos gap(ServerLevel level, int x, int z, int y, Map<Long, Long> parent) {
        List<long[]> path = new ArrayList<>();
        Long k = BlockPos.asLong(x, 0, z);
        while (k != null && path.size() < MAX_CELLS) {
            path.add(new long[] {BlockPos.getX(k), BlockPos.getZ(k)});
            k = parent.get(k);
        }
        long[] found = path.get(0);
        for (int i = path.size() - 1; i >= 0; i--) {
            int px = (int) path.get(i)[0];
            int pz = (int) path.get(i)[1];
            if ((fenced(level, px + 1, y, pz) && fenced(level, px - 1, y, pz))
                    || (fenced(level, px, y, pz + 1) && fenced(level, px, y, pz - 1))) {
                found = path.get(i);
                break;
            }
        }
        int fx = (int) found[0];
        int fz = (int) found[1];
        return floor(level, fx, y, fz).map(BlockPos::above).orElse(new BlockPos(fx, y, fz));
    }

    /** The crop growing most in the site (a block with a crop file), if any. */
    public static Optional<ResourceLocation> crop(Result site) {
        ResourceLocation best = null;
        int most = 0;
        for (Map.Entry<Block, Integer> e : site.contents().entrySet()) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(e.getKey());
            if (Defs.crop(id).isPresent() && e.getValue() > most) {
                most = e.getValue();
                best = id;
            }
        }
        return Optional.ofNullable(best);
    }
}
