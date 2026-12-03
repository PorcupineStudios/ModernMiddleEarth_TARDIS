package com.porcupinestudios.ringrealms.world;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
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
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The room fill: from a Building Plaque, every open cell reachable without passing a wall or a door. A room must close
 * within {@link #MAX_CELLS} cells and {@link #MAX_SPAN} blocks across; what it holds (inside, and in its walls, floor
 * and ceiling) decides its type.
 */
public final class RoomScan {
    public static final int MAX_CELLS = 2048;
    public static final int MAX_SPAN = 24;
    /** Blocks that raise a room's quality (carpets, flower pots, bookshelves...). */
    public static final TagKey<Block> QUALITY = TagKey.create(Registries.BLOCK, RingRealms.id("quality"));

    /** A measured room, or why it isn't one. */
    public record Result(boolean closed, String problem, List<BlockPos> cells, BlockPos min, BlockPos max, int floor,
            Map<Block, Integer> contents, List<BlockPos> beds, List<BlockPos> doors, int qualityBlocks) {
        public boolean unloaded() {
            return problem.equals(UNLOADED);
        }
    }

    /** The problem of a scan that reached an unloaded chunk: it says nothing about the room. */
    public static final String UNLOADED = "part of the room isn't loaded";

    private RoomScan() {}

    public static boolean open(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock) {
            return false;
        }
        if (s.getCollisionShape(level, pos).isEmpty()) {
            return true;
        }
        // furniture (beds, tables, chairs) is inside the room; panes, fences and walls close it
        return !s.isCollisionShapeFullBlock(level, pos) && !s.is(BlockTags.WALLS) && !s.is(BlockTags.FENCES)
                && !(s.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock);
    }

    /**
     * Whether nothing solid stands above (the motion-blocking heightmap, so glass and leaves make a roof). Not sky
     * light: light lags a tick behind blocks, and glass lets it through.
     */
    static boolean underSky(ServerLevel level, BlockPos p) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ())
                <= p.getY();
    }

    public static Result scan(ServerLevel level, BlockPos start) {
        List<BlockPos> cells = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        int minX = start.getX(), minY = start.getY(), minZ = start.getZ();
        int maxX = minX, maxY = minY, maxZ = minZ;
        Map<Block, Integer> contents = new HashMap<>();
        Set<BlockPos> shell = new HashSet<>();
        List<BlockPos> doors = new ArrayList<>();
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            if (!level.isLoaded(p)) {
                return fail(UNLOADED);
            }
            cells.add(p);
            if (cells.size() > MAX_CELLS) {
                return fail("not closed: more than " + MAX_CELLS + " open blocks");
            }
            minX = Math.min(minX, p.getX());
            minY = Math.min(minY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX());
            maxY = Math.max(maxY, p.getY());
            maxZ = Math.max(maxZ, p.getZ());
            if (maxX - minX > MAX_SPAN || maxZ - minZ > MAX_SPAN || maxY - minY > MAX_SPAN) {
                return fail("not closed: wider than " + MAX_SPAN + " blocks");
            }
            if (underSky(level, p)) {
                return fail("not closed: open to the sky");
            }
            BlockState inside = level.getBlockState(p);
            if (!inside.isAir()) {
                contents.merge(inside.getBlock(), 1, Integer::sum);
            }
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (seen.contains(n)) {
                    continue;
                }
                if (!level.isLoaded(n)) {
                    return fail(UNLOADED);
                }
                if (open(level, n)) {
                    seen.add(n);
                    queue.add(n);
                } else {
                    if (shell.add(n)) {
                        BlockState w = level.getBlockState(n);
                        if (w.getBlock() instanceof DoorBlock) {
                            BlockPos lower = w.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? n : n.below();
                            if (!doors.contains(lower)) {
                                doors.add(lower);
                            }
                        }
                    }
                }
            }
        }
        int floor = 0;
        for (BlockPos c : cells) {
            if (!open(level, c.below())) {
                floor++;
            }
        }
        int quality = 0;
        List<BlockPos> beds = new ArrayList<>();
        for (BlockPos c : cells) {
            BlockState s = level.getBlockState(c);
            if (s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == BedPart.HEAD) {
                beds.add(c);
            }
            if (s.is(QUALITY)) {
                quality++;
            }
        }
        for (BlockPos w : shell) {
            BlockState s = level.getBlockState(w);
            contents.merge(s.getBlock(), 1, Integer::sum);
            if (s.is(QUALITY)) {
                quality++;
            }
        }
        if (doors.isEmpty()) {
            return fail("no door");
        }
        return new Result(true, "", cells, new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ), floor,
                contents, beds, doors, quality);
    }

    private static Result fail(String why) {
        return new Result(false, why, List.of(), BlockPos.ZERO, BlockPos.ZERO, 0, Map.of(), List.of(), List.of(), 0);
    }

    /** How many of a requirement (a block id or #tag) a count of blocks holds. */
    public static int count(Map<Block, Integer> contents, RoomTypeDef.Requirement r) {
        int n = 0;
        if (r.isTag()) {
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, r.id());
            for (Map.Entry<Block, Integer> e : contents.entrySet()) {
                if (e.getKey().defaultBlockState().is(tag)) {
                    n += e.getValue();
                }
            }
        } else {
            Block b = BuiltInRegistries.BLOCK.get(r.id());
            n = contents.getOrDefault(b, 0);
        }
        return n;
    }

    /** The best fitting room type, if any. */
    public static Optional<ResourceLocation> type(Result room) {
        return type(room, t -> true);
    }

    /** The best room type the room fits, among those {@code allowed} (types still locked by research are not). */
    public static Optional<ResourceLocation> type(Result room, java.util.function.Predicate<ResourceLocation> allowed) {
        ResourceLocation best = null;
        int bestRank = Integer.MIN_VALUE;
        for (Map.Entry<ResourceLocation, RoomTypeDef> e : Defs.ROOMS.entries().entrySet()) {
            RoomTypeDef t = e.getValue();
            if (room.floor() < t.minFloor() || !allowed.test(e.getKey())) {
                continue;
            }
            boolean ok = true;
            for (RoomTypeDef.Requirement r : t.requires()) {
                ok &= count(room.contents(), r) >= r.count();
            }
            int rank = t.rank() * 100 + t.requires().size();
            if (ok && (rank > bestRank || rank == bestRank && e.getKey().toString().compareTo(best.toString()) < 0)) {
                best = e.getKey();
                bestRank = rank;
            }
        }
        return Optional.ofNullable(best);
    }

    /** 0-100: size up to 16 floor cells gives 40, quality blocks 6 each up to 60. */
    public static double quality(Result room) {
        return Math.min(40, room.floor() * 2.5) + Math.min(60, room.qualityBlocks() * 6);
    }
}
