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

    public record Result(boolean closed, String problem, List<BlockPos> floor, Map<Block, Integer> contents) {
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

    /** The floor of a column: the highest solid block from a little above {@code y} down. */
    public static Optional<BlockPos> floor(ServerLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -6; dy--) {
            p.set(x, y + dy, z);
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.getCollisionShape(level, p).isEmpty() && !fence(s)) {
                return Optional.of(p.immutable());
            }
        }
        return Optional.empty();
    }

    public static Result scan(ServerLevel level, BlockPos marker) {
        int y = marker.getY();
        Set<Long> seen = new HashSet<>();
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
                return new Result(false, "not fenced in: more than " + MAX_CELLS + " blocks", List.of(), Map.of());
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
                    queue.add(new int[] {nx, nz});
                }
            }
        }
        return new Result(true, "", floor, contents);
    }

    public static Optional<ResourceLocation> type(Result site) {
        return type(site, t -> true);
    }

    /** The best site type, among those {@code allowed} (types still locked by research are not). */
    public static Optional<ResourceLocation> type(Result site, java.util.function.Predicate<ResourceLocation> allowed) {
        ResourceLocation best = null;
        int bestRank = Integer.MIN_VALUE;
        for (Map.Entry<ResourceLocation, SiteTypeDef> e : Defs.SITES.entries().entrySet()) {
            SiteTypeDef t = e.getValue();
            int area = site.floor().size();
            if (area < t.minArea() || area > t.maxArea() || !allowed.test(e.getKey())) {
                continue;
            }
            boolean ok = true;
            for (RoomTypeDef.Requirement r : t.requires()) {
                ok &= RoomScan.count(site.contents(), r) >= r.count();
            }
            int rank = t.rank() * 100 + t.requires().size();
            if (ok && (rank > bestRank || rank == bestRank && e.getKey().toString().compareTo(best.toString()) < 0)) {
                best = e.getKey();
                bestRank = rank;
            }
        }
        return Optional.ofNullable(best);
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
