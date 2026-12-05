package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.def.TradeSettings;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Site;
import com.porcupinestudios.ringrealms.world.BridgeScan;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Caravan routes between colonies ({@code docs/plans/ring-realms-trade.md}, part 4): A* over a grid of
 * {@code routes.cell} blocks. Roads (the API's road providers, such as Middle-earth's map roads and road works, or a
 * road surface block) are cheap, rough land dear, and water is crossed only on a road or a registered bridge. A
 * route is kept for {@code keep_days}, and planned again at once when a bridge is built or breaks.
 */
public final class TradeRoutes {
    public static final TagKey<Biome> WATER = TagKey.create(Registries.BIOME, RingRealms.id("water"));
    public static final TagKey<Biome> ROUGH = TagKey.create(Registries.BIOME, RingRealms.id("rough"));
    public static final TagKey<Block> ROAD_SURFACE = TagKey.create(Registries.BLOCK, RingRealms.id("road_surface"));
    /** A water cell with no road or bridge: the search can't enter it. */
    private static final double BLOCKED = Double.POSITIVE_INFINITY;

    /**
     * A planned route.
     *
     * @param length its cost in blocks (roads count for less), -1 when there is no way
     * @param points the cells' centres from one Hall to the other (for {@code Providers.travelled})
     * @param roadShare share of the route's cells on a road
     * @param why why there is no way (empty when there is)
     */
    public record Route(double length, List<BlockPos> points, double roadShare, String why, long planned,
            int bridges) {
        public boolean found() {
            return length >= 0;
        }
    }

    private static final Map<String, Route> CACHE = new HashMap<>();

    private TradeRoutes() {}

    private static TradeSettings.Routes settings() {
        return Defs.settings().trade().routes();
    }

    /** Forgets every planned route (GameTests; after roads change). */
    public static void forget() {
        CACHE.clear();
    }

    /** Whether the site is a bridge. */
    public static boolean bridge(Site s) {
        SiteTypeDef t = Defs.SITES.entries().get(s.type);
        return t != null && t.bridge().isPresent();
    }

    /** The route's length in blocks, or -1 when there is no way. */
    public static double length(ServerLevel level, Colony from, Colony to) {
        return route(level, from, to).length();
    }

    /** Why there is no way, for the screen (empty when there is one). */
    public static String why(ServerLevel level, Colony from, Colony to) {
        return route(level, from, to).why();
    }

    /** A caravan walked the route: road providers may wear it in. */
    public static void travelled(ServerLevel level, Colony from, Colony to) {
        Route r = route(level, from, to);
        if (r.found()) {
            Providers.travelled(level, r.points(), settings().cell() / 2);
        }
    }

    /** The cells registered bridges' decks cover, in this level, by every colony there. */
    static Set<Long> bridgeCells(ServerLevel level, int cell) {
        Set<Long> out = new HashSet<>();
        for (Colony c : Colonies.get(level.getServer()).all()) {
            if (!c.charter.dimension().equals(level.dimension())) {
                continue;
            }
            for (Site s : c.openSites()) {
                if (bridge(s)) {
                    for (long p : s.cells) {
                        BlockPos b = BlockPos.of(p);
                        out.add(key(Math.floorDiv(b.getX(), cell), Math.floorDiv(b.getZ(), cell)));
                    }
                }
            }
        }
        return out;
    }

    private static long key(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xffffffffL);
    }

    public static Route route(ServerLevel level, Colony from, Colony to) {
        TradeSettings.Routes s = settings();
        Set<Long> bridges = bridgeCells(level, s.cell());
        String k = from.id() + ">" + to.id();
        long now = level.getGameTime();
        Route r = CACHE.get(k);
        if (r != null && r.bridges() == bridges.hashCode() && now - r.planned() < s.keepDays() * ColonySim.DAY
                && now >= r.planned()) {
            return r;
        }
        r = plan(level, from.hall(), to.hall(), s, bridges, now);
        CACHE.put(k, r);
        return r;
    }

    private record Node(long key, double f) {}

    /** What a cell costs to cross, per block of its width ({@link #BLOCKED} for water with no way over). */
    static double cellCost(ServerLevel level, int cx, int cz, TradeSettings.Routes s, Set<Long> bridges,
            int[] roadOut) {
        int x = cx * s.cell() + s.cell() / 2;
        int z = cz * s.cell() + s.cell() / 2;
        int road = Providers.road(level, x, z, s.cell() / 2);
        boolean water;
        boolean loaded = level.hasChunk(x >> 4, z >> 4);
        if (loaded) {
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            BlockPos p = new BlockPos(x, top, z);
            if (level.getBlockState(p).is(ROAD_SURFACE)) {
                road = Math.max(road, 2);
            }
            water = level.getFluidState(p).is(FluidTags.WATER) || BridgeScan.overWater(level, p, s.waterDepth());
        } else {
            water = level.getBiome(new BlockPos(x, level.getSeaLevel(), z)).is(WATER);
        }
        roadOut[0] = road;
        if (water && road <= 0) {
            return bridges.contains(key(cx, cz)) ? 1 : BLOCKED;
        }
        if (road > 0) {
            return s.roadCost(road);
        }
        boolean rough = level.getBiome(new BlockPos(x, Math.max(level.getSeaLevel(), 64), z)).is(ROUGH);
        return rough ? s.roughCost() : 1;
    }

    static Route plan(ServerLevel level, BlockPos a, BlockPos b, TradeSettings.Routes s, Set<Long> bridges,
            long now) {
        int cell = s.cell();
        int ax = Math.floorDiv(a.getX(), cell);
        int az = Math.floorDiv(a.getZ(), cell);
        int bx = Math.floorDiv(b.getX(), cell);
        int bz = Math.floorDiv(b.getZ(), cell);
        int minX = Math.min(ax, bx) - s.margin();
        int maxX = Math.max(ax, bx) + s.margin();
        int minZ = Math.min(az, bz) - s.margin();
        int maxZ = Math.max(az, bz) + s.margin();
        double cheapest = 1;
        for (double c : s.roadCosts()) {
            cheapest = Math.min(cheapest, c);
        }
        long start = key(ax, az);
        long goal = key(bx, bz);
        Map<Long, Double> cost = new HashMap<>();
        Map<Long, Integer> roads = new HashMap<>();
        Map<Long, Double> g = new HashMap<>();
        Map<Long, Long> came = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>((p, q) -> Double.compare(p.f(), q.f()));
        g.put(start, 0.0);
        open.add(new Node(start, 0));
        int looked = 0;
        boolean water = false;
        int[] road = new int[1];
        while (!open.isEmpty()) {
            Node n = open.poll();
            double gn = g.get(n.key());
            if (n.key() == goal) {
                List<BlockPos> points = new ArrayList<>();
                int onRoad = 0;
                for (Long c = goal; c != null; c = came.get(c)) {
                    int cx = (int) (c >> 32);
                    int cz = (int) (long) c;
                    points.add(new BlockPos(cx * cell + cell / 2, 0, cz * cell + cell / 2));
                    if (roads.getOrDefault(c, 0) > 0) {
                        onRoad++;
                    }
                }
                Collections.reverse(points);
                return new Route(gn, points, points.isEmpty() ? 0 : onRoad / (double) points.size(), "", now,
                        bridges.hashCode());
            }
            if (++looked > s.maxNodes()) {
                return new Route(-1, List.of(), 0, "too far to plan a way", now, bridges.hashCode());
            }
            int cx = (int) (n.key() >> 32);
            int cz = (int) n.key();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    int nx = cx + dx;
                    int nz = cz + dz;
                    if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) {
                        continue;
                    }
                    long nk = key(nx, nz);
                    Double c = cost.get(nk);
                    if (c == null) {
                        road[0] = 0;
                        c = nk == goal ? 1 : cellCost(level, nx, nz, s, bridges, road);
                        cost.put(nk, c);
                        roads.put(nk, road[0]);
                    }
                    if (c == BLOCKED) {
                        water = true;
                        continue;
                    }
                    if (dx != 0 && dz != 0 && (cost.getOrDefault(key(cx + dx, cz), 1.0) == BLOCKED
                            || cost.getOrDefault(key(cx, cz + dz), 1.0) == BLOCKED)) {
                        continue; // no cutting a corner of water
                    }
                    double step = cell * (dx != 0 && dz != 0 ? Math.sqrt(2) : 1);
                    double here = cost.getOrDefault(n.key(), 1.0);
                    double gg = gn + step * (here + c) / 2;
                    if (gg < g.getOrDefault(nk, Double.MAX_VALUE)) {
                        g.put(nk, gg);
                        came.put(nk, n.key());
                        double h = Math.sqrt((double) (nx - bx) * (nx - bx) + (double) (nz - bz) * (nz - bz))
                                * cell * cheapest;
                        open.add(new Node(nk, gg + h));
                    }
                }
            }
        }
        return new Route(-1, List.of(), 0, water ? "water in the way with no bridge or road across it" : "no way",
                now, bridges.hashCode());
    }
}
