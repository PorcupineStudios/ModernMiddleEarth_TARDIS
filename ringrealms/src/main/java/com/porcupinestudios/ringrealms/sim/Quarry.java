package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A quarry dug for real: the fenced area is taken down layer by layer from the top, to {@code max_depth} below its
 * floor, and every block mined gives its own drops (as mined with the job's tool). A stair is cut into the walls: the
 * cells along the inside of the fence, from the gate round, then the next ring in, each a step one lower than the last
 * with all its rock left under it, so workers walk down and out with ordinary pathfinding; the pit goes no deeper
 * than the stair. Blocks touching water or lava are left (they would let it in), and so is anything that
 * can't be mined or holds a block entity. Bodies mine while a player is near; otherwise the work is owed and dug for
 * real at the colony's step, its chunks loaded for it ({@link #digOwed}, {@link Fields#load}).
 */
public final class Quarry {
    /**
     * A quarry's shape: its columns, the stair (inside the fence, round and round inward from the gate: the k-th cell
     * is the step k blocks down, and keeps all the rock under it, so the steps are cut into the wall), its top and
     * bottom.
     */
    public record Plan(Set<Long> columns, List<BlockPos> ring, Map<Long, Integer> steps, int top, int bottom) {
        /** Whether this block is left for the stair: a step, or the rock under one. */
        public boolean step(BlockPos p) {
            Integer y = steps.get(BlockPos.asLong(p.getX(), 0, p.getZ()));
            return y != null && p.getY() <= y;
        }

        /** The top of the stair: where the quarry is entered. */
        public BlockPos entrance() {
            return ring.isEmpty() ? null : ring.get(0).atY(top + 1);
        }
    }

    private record Cached(int cellsHash, Plan plan) {}

    private static final Map<String, Cached> PLANS = new HashMap<>();
    /** The blocks left on the layer being dug, by site, found again when they run out. */
    private static final Map<String, List<BlockPos>> LAYERS = new HashMap<>();

    private Quarry() {}

    private static String key(Colony colony, Site site) {
        return colony.id() + ":" + site.id;
    }

    public static Plan plan(ServerLevel level, Colony colony, Site site, SiteTypeDef.Dig dig) {
        String key = key(colony, site);
        Cached c = PLANS.get(key);
        if (c != null && c.cellsHash() == site.cells.hashCode()) {
            return c.plan();
        }
        Set<Long> columns = new HashSet<>();
        int top = Integer.MIN_VALUE;
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos p = site.cell(i);
            columns.add(BlockPos.asLong(p.getX(), 0, p.getZ()));
            top = Math.max(top, p.getY());
        }
        List<BlockPos> ring = stair(level, site, columns, dig.maxDepth());
        Map<Long, Integer> steps = new HashMap<>();
        for (int k = 0; k < ring.size(); k++) {
            steps.put(BlockPos.asLong(ring.get(k).getX(), 0, ring.get(k).getZ()), top - k);
        }
        // no deeper than the stair goes, so the way out is always one step up from the floor
        int bottom = ring.isEmpty() ? top - dig.maxDepth() + 1 : top - ring.size() + 1;
        Plan plan = new Plan(columns, List.copyOf(ring), steps, top, bottom);
        PLANS.put(key, new Cached(site.cells.hashCode(), plan));
        return plan;
    }

    /**
     * The stair's cells, one step each: round the inside of the fence from the cell nearest the gate (the plaque if
     * there is no gate), then round the next ring in, and so on, {@code depth} steps at most.
     */
    static List<BlockPos> stair(ServerLevel level, Site site, Set<Long> columns, int depth) {
        Set<BlockPos> left = new HashSet<>();
        for (long c : columns) {
            left.add(new BlockPos(BlockPos.getX(c), 0, BlockPos.getZ(c)));
        }
        List<BlockPos> out = new ArrayList<>();
        BlockPos door = gate(level, site);
        BlockPos from = (door == null ? site.marker : door).atY(0);
        while (!left.isEmpty() && out.size() < depth) {
            List<BlockPos> edge = edge(left);
            BlockPos at = edge.get(0);
            for (BlockPos p : edge) {
                if (p.distSqr(from) < at.distSqr(from)) {
                    at = p;
                }
            }
            Set<BlockPos> lap = new HashSet<>(edge);
            while (at != null && out.size() < depth) {
                out.add(at);
                lap.remove(at);
                left.remove(at);
                BlockPos next = null;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (lap.contains(at.relative(d))) {
                        next = at.relative(d);
                        break;
                    }
                }
                at = next;
            }
            // the next ring in starts beside where this one ended
            from = out.get(out.size() - 1);
        }
        return out;
    }

    /** The cells of {@code cells} with a side open to the outside of it. */
    private static List<BlockPos> edge(Set<BlockPos> cells) {
        List<BlockPos> edge = new ArrayList<>();
        for (BlockPos p : cells) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (!cells.contains(p.relative(d))) {
                    edge.add(p);
                    break;
                }
            }
        }
        edge.sort(java.util.Comparator.comparingLong(BlockPos::asLong));
        return edge;
    }

    /** A fence gate beside the quarry's edge, if it has one. */
    private static BlockPos gate(ServerLevel level, Site site) {
        for (int i = 0; i < site.cells.size(); i++) {
            BlockPos c = site.cell(i);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                for (int dy = 0; dy <= 2; dy++) {
                    BlockPos p = c.relative(d).above(dy);
                    if (level.isLoaded(p) && level.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock) {
                        return p;
                    }
                }
            }
        }
        return null;
    }

    /** Whether a block may be taken: solid ground, no block entity, nothing liquid beside or above it. */
    public static boolean minable(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || !s.getFluidState().isEmpty() || s.getDestroySpeed(level, p) < 0 || s.hasBlockEntity()) {
            return false;
        }
        for (Direction d : Direction.values()) {
            if (d != Direction.DOWN && !level.getFluidState(p.relative(d)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The minable blocks of the highest layer that has any (stair steps left out); empty when dug out. */
    static List<BlockPos> topLayer(ServerLevel level, Plan plan) {
        for (int y = plan.top(); y >= plan.bottom(); y--) {
            List<BlockPos> layer = new ArrayList<>();
            for (long col : plan.columns()) {
                BlockPos p = new BlockPos(BlockPos.getX(col), y, BlockPos.getZ(col));
                if (level.isLoaded(p) && !plan.step(p) && minable(level, p)) {
                    layer.add(p);
                }
            }
            if (!layer.isEmpty()) {
                return layer;
            }
        }
        return List.of();
    }

    /** The next block to mine, nearest {@code near} on the layer being dug; null when the quarry is dug out. */
    public static BlockPos next(ServerLevel level, Colony colony, Site site, SiteTypeDef.Dig dig, BlockPos near) {
        Plan plan = plan(level, colony, site, dig);
        String key = key(colony, site);
        List<BlockPos> layer = LAYERS.get(key);
        if (layer != null) {
            layer.removeIf(p -> !minable(level, p));
        }
        if (layer == null || layer.isEmpty()) {
            layer = new ArrayList<>(topLayer(level, plan));
            LAYERS.put(key, layer);
        }
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : layer) {
            double d = p.distSqr(near);
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Mines one block for real: its drops (as with {@code tool}) go to the stores. */
    public static void mine(ServerLevel level, com.porcupinestudios.ringrealms.state.Stock store, BlockPos p, ItemStack tool) {
        BlockState s = level.getBlockState(p);
        for (ItemStack drop : Block.getDrops(s, level, p, null, null, tool)) {
            store.add(BuiltInRegistries.ITEM.getKey(drop.getItem()), drop.getCount());
            Pickup.show(level, net.minecraft.world.phys.Vec3.atCenterOf(p), drop);
        }
        level.levelEvent(2001, p, Block.getId(s));
        level.removeBlock(p, false);
    }

    /**
     * Owed work, dug now: up to {@code blocks} blocks if the quarry's ground is loaded. Returns how many were dug
     * (fewer when it is dug out, or none when its ground isn't loaded; the rest stays owed).
     */
    public static int digOwed(ServerLevel level, Colony colony, Site site, SiteTypeDef.Dig dig, int blocks,
            ItemStack tool) {
        if (site.cells.isEmpty() || !Fields.load(level, site)[0]) {
            return 0;
        }
        BlockPos from = plan(level, colony, site, dig).entrance();
        int dug = 0;
        while (dug < blocks) {
            BlockPos p = next(level, colony, site, dig, from == null ? site.marker : from);
            if (p == null) {
                break;
            }
            mine(level, Logistics.depot(colony, site), p, tool);
            dug++;
        }
        return dug;
    }

    /** Forgets cached shapes (sites changed, or a test ended). */
    public static void forget(Colony colony) {
        String prefix = colony.id() + ":";
        PLANS.keySet().removeIf(k -> k.startsWith(prefix));
        LAYERS.keySet().removeIf(k -> k.startsWith(prefix));
    }
}
