package com.porcupinestudios.ringrealms.body;

import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

/**
 * A colony's trunk routes, its common roads: for each place (a room, a site) a path that ends at its way in, learned
 * from the first body that walks there in full. Later bodies plan only a short leg to the nearest point of the trunk,
 * follow it, and plan in full only inside the place, where the work keeps changing the ground (a quarry's pit). A
 * trunk that fails a body is dropped and learned again. Kept in memory only; bodies learn them again after a restart.
 * See {@code docs/plans/ring-realms-real-work.md}.
 */
public final class Routes {
    /** A place's key ({@code room:<id>}, {@code site:<id>}) and the spot its trunk ends at. */
    public record Place(String key, BlockPos anchor) {}

    /** A trunk: its path nodes, start to the place's way in, and when it was learned (game time). */
    public record Trunk(List<Node> nodes, long learnedAt) {
        /** The node nearest {@code p}, by index. */
        int nearest(double x, double y, double z) {
            int best = 0;
            double bestD = Double.MAX_VALUE;
            for (int i = 0; i < nodes.size(); i++) {
                Node n = nodes.get(i);
                double d = (n.x + 0.5 - x) * (n.x + 0.5 - x) + (n.y - y) * (n.y - y) + (n.z + 0.5 - z) * (n.z + 0.5 - z);
                if (d < bestD) {
                    bestD = d;
                    best = i;
                }
            }
            return best;
        }

        /** A path of this trunk's nodes from {@code from} to its end, after {@code lead} (a short way onto it). */
        Path from(int from, List<Node> lead) {
            List<Node> out = new ArrayList<>(lead.size() + nodes.size() - from);
            for (Node n : lead) {
                out.add(n.cloneAndMove(n.x, n.y, n.z));
            }
            for (int i = from; i < nodes.size(); i++) {
                Node n = nodes.get(i);
                out.add(n.cloneAndMove(n.x, n.y, n.z));
            }
            Node end = nodes.get(nodes.size() - 1);
            return new Path(out, end.asBlockPos(), true);
        }
    }

    /** What the routes have done, for tests and the debug command. */
    public static final class Stats {
        public int learned;
        public int joined;
        public int dropped;
        /** Bodies put down by {@code ActivityGoal.rescue} because they were stuck or lost. */
        public int rescued;
    }

    private static final Map<UUID, Map<String, Trunk>> TRUNKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Stats> STATS = new ConcurrentHashMap<>();

    private Routes() {}

    public static Stats stats(Colony colony) {
        return STATS.computeIfAbsent(colony.id(), k -> new Stats());
    }

    public static Trunk trunk(Colony colony, String key, long now, long maxAge) {
        Map<String, Trunk> m = TRUNKS.get(colony.id());
        Trunk t = m == null ? null : m.get(key);
        if (t != null && maxAge > 0 && now - t.learnedAt() > maxAge) {
            m.remove(key);
            return null;
        }
        return t;
    }

    /** Keeps a full path to a place's way in as its trunk, unless it has one. */
    public static void learn(Colony colony, String key, Path path, long now) {
        if (path == null || !path.canReach() || path.getNodeCount() < 2) {
            return;
        }
        List<Node> nodes = new ArrayList<>(path.getNodeCount());
        for (int i = 0; i < path.getNodeCount(); i++) {
            Node n = path.getNode(i);
            nodes.add(n.cloneAndMove(n.x, n.y, n.z));
        }
        if (TRUNKS.computeIfAbsent(colony.id(), k -> new ConcurrentHashMap<>()).putIfAbsent(key,
                new Trunk(List.copyOf(nodes), now)) == null) {
            stats(colony).learned++;
        }
    }

    static void joined(Colony colony) {
        stats(colony).joined++;
    }

    /** A trunk that failed a body: dropped, to be learned again by the next body that walks there in full. */
    public static void broken(Colony colony, String key) {
        Map<String, Trunk> m = TRUNKS.get(colony.id());
        if (m != null && m.remove(key) != null) {
            stats(colony).dropped++;
        }
    }

    /** Forgets a colony's routes (it was abandoned, or a test ended). */
    public static void forget(Colony colony) {
        TRUNKS.remove(colony.id());
        STATS.remove(colony.id());
    }

    /** Just inside a room's first door (the door itself is no place to stand), else its middle. */
    static BlockPos wayIn(Room r) {
        if (r.doors().isEmpty()) {
            return r.center();
        }
        BlockPos door = r.doors().get(0);
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos in = door.relative(d);
            if (in.getX() >= r.min().getX() && in.getX() <= r.max().getX() && in.getZ() >= r.min().getZ()
                    && in.getZ() <= r.max().getZ()) {
                return new BlockPos(in.getX(), r.min().getY(), in.getZ());
            }
        }
        return r.center();
    }

    /** The room or site {@code p} is in, with its way in: a room's first door, the site cell nearest its plaque. */
    public static Place placeOf(net.minecraft.server.level.ServerLevel level, Colony colony, BlockPos p) {
        for (Room r : colony.openRooms()) {
            if (p.getX() >= r.min().getX() && p.getX() <= r.max().getX() && p.getZ() >= r.min().getZ()
                    && p.getZ() <= r.max().getZ() && p.getY() >= r.min().getY() - 1 && p.getY() <= r.max().getY() + 1) {
                return new Place("room:" + r.id(), wayIn(r));
            }
        }
        for (Site s : colony.openSites()) {
            BlockPos nearest = null;
            boolean inside = false;
            double best = Double.MAX_VALUE;
            for (int i = 0; i < s.cells.size(); i++) {
                BlockPos c = s.cell(i);
                if (c.getX() == p.getX() && c.getZ() == p.getZ()) {
                    inside = true;
                }
                double d = c.distSqr(s.marker);
                if (d < best) {
                    best = d;
                    nearest = c;
                }
            }
            if (inside && nearest != null) {
                var def = com.porcupinestudios.ringrealms.def.Defs.SITES.entries().get(s.type);
                if (def != null && def.dig().isPresent()) {
                    // a quarry is entered at the top of its stair, which stays when the rest is dug away
                    BlockPos top = com.porcupinestudios.ringrealms.sim.Quarry.plan(level, colony, s, def.dig().get())
                            .entrance();
                    return new Place("site:" + s.id, top == null ? nearest.above() : top);
                }
                return new Place("site:" + s.id, nearest.above());
            }
        }
        return null;
    }
}
