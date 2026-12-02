package com.porcupinestudios.lotrport.world.delve;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A delve's whole layout for one world seed ({@link DelvePlanner}): its nodes, the ways between them and the pieces
 * that build them, indexed by cell so a chunk finds the few pieces it holds at once. Immutable once made; every chunk
 * draws its own part ({@link #build}).
 */
public final class DelvePlan {
    public final DelveSpec spec;
    public final long seed;
    final int ox;
    final int oz;
    final int cell;
    final List<Node> nodes;
    final List<Edge> edges;
    final List<Piece> pieces;
    /** The hidden route's nodes, gate to gate, in order (empty if it couldn't be made). */
    final List<Node> route;
    final boolean routeComplete;
    private final Map<Long, int[]> index = new HashMap<>();
    public final int minX;
    public final int maxX;
    public final int minY;
    public final int maxY;
    public final int minZ;
    public final int maxZ;
    public final String summary;
    /** Gate doorways by set piece id: {x, y, z, facing}. */
    final Map<String, int[]> doorways;

    DelvePlan(DelveSpec spec, long seed, int ox, int oz, List<Node> nodes, List<Edge> edges, List<Piece> pieces,
              List<Node> route, boolean routeComplete, String summary, Map<String, int[]> doorways) {
        this.spec = spec;
        this.seed = seed;
        this.ox = ox;
        this.oz = oz;
        this.cell = spec.cell;
        this.nodes = nodes;
        this.edges = edges;
        this.pieces = pieces;
        this.route = route;
        this.routeComplete = routeComplete;
        this.summary = summary;
        this.doorways = Map.copyOf(doorways);
        int ax = Integer.MAX_VALUE;
        int ay = Integer.MAX_VALUE;
        int az = Integer.MAX_VALUE;
        int bx = Integer.MIN_VALUE;
        int by = Integer.MIN_VALUE;
        int bz = Integer.MIN_VALUE;
        Map<Long, List<Integer>> lists = new HashMap<>();
        for (int i = 0; i < pieces.size(); i++) {
            Piece p = pieces.get(i);
            ax = Math.min(ax, p.x0);
            ay = Math.min(ay, p.y0);
            az = Math.min(az, p.z0);
            bx = Math.max(bx, p.x1);
            by = Math.max(by, p.y1);
            bz = Math.max(bz, p.z1);
            for (int c = Math.floorDiv(p.x0 - ox, cell); c <= Math.floorDiv(p.x1 - ox, cell); c++) {
                for (int r = Math.floorDiv(p.z0 - oz, cell); r <= Math.floorDiv(p.z1 - oz, cell); r++) {
                    lists.computeIfAbsent(key(c, r), k -> new ArrayList<>()).add(i);
                }
            }
        }
        for (Map.Entry<Long, List<Integer>> e : lists.entrySet()) {
            index.put(e.getKey(), e.getValue().stream().mapToInt(Integer::intValue).toArray());
        }
        minX = ax;
        minY = ay;
        minZ = az;
        maxX = bx;
        maxY = by;
        maxZ = bz;
    }

    private static long key(int c, int r) {
        return ((long) c << 32) ^ (r & 0xFFFFFFFFL);
    }

    /** Whether anything of the delve lies in these columns. */
    public boolean touches(int x0, int z0, int x1, int z1) {
        return !pieces.isEmpty() && x1 >= minX && x0 <= maxX && z1 >= minZ && z0 <= maxZ;
    }

    /** Draws every piece that reaches the canvas's columns, in build order; returns how many. */
    public int build(Canvas canvas) {
        if (!touches(canvas.minX(), canvas.minZ(), canvas.maxX(), canvas.maxZ())) {
            return 0;
        }
        int[] ids = piecesIn(canvas.minX(), canvas.minZ(), canvas.maxX(), canvas.maxZ());
        Draw d = new Draw(canvas, spec, seed);
        int n = 0;
        for (int id : ids) {
            Piece p = pieces.get(id);
            if (p.touches(canvas)) {
                p.build(d);
                n++;
            }
        }
        return n;
    }

    /** Ids of the pieces whose cells meet these columns, in build order (order, then plan order). */
    int[] piecesIn(int x0, int z0, int x1, int z1) {
        int[] all = new int[0];
        int size = 0;
        for (int c = Math.floorDiv(x0 - ox, cell); c <= Math.floorDiv(x1 - ox, cell); c++) {
            for (int r = Math.floorDiv(z0 - oz, cell); r <= Math.floorDiv(z1 - oz, cell); r++) {
                int[] ids = index.get(key(c, r));
                if (ids == null) {
                    continue;
                }
                if (size + ids.length > all.length) {
                    all = Arrays.copyOf(all, Math.max(16, (size + ids.length) * 2));
                }
                System.arraycopy(ids, 0, all, size, ids.length);
                size += ids.length;
            }
        }
        int[] ids = Arrays.stream(all, 0, size).distinct().toArray();
        Integer[] boxed = Arrays.stream(ids).boxed().toArray(Integer[]::new);
        Arrays.sort(boxed, (p, q) -> {
            int o = Integer.compare(pieces.get(p).order, pieces.get(q).order);
            return o != 0 ? o : Integer.compare(p, q);
        });
        return Arrays.stream(boxed).mapToInt(Integer::intValue).toArray();
    }

    public boolean routeComplete() {
        return routeComplete;
    }

    /** The route as {x, y, z} per node, gate to gate. */
    public List<int[]> routePoints() {
        List<int[]> out = new ArrayList<>();
        for (Node n : route) {
            out.add(new int[] {n.cx, n.y, n.cz});
        }
        return out;
    }

    /** Whether a block lies inside one of the delve's pieces (walls included): "in the delve" for spawning. */
    public boolean inside(int x, int y, int z) {
        if (!touches(x, z, x, z) || y < minY || y > maxY) {
            return false;
        }
        int[] ids = index.get(key(Math.floorDiv(x - ox, cell), Math.floorDiv(z - oz, cell)));
        if (ids == null) {
            return false;
        }
        for (int id : ids) {
            Piece p = pieces.get(id);
            if (x >= p.x0 && x <= p.x1 && y >= p.y0 && y <= p.y1 && z >= p.z0 && z <= p.z1) {
                return true;
            }
        }
        return false;
    }

    /**
     * The zone of the most specific piece holding a block (later-built pieces first): {@code town}, {@code throne},
     * {@code gollum_lake}...; "" if it is in the delve but in no zoned piece, null if not in the delve.
     */
    public String zoneAt(int x, int y, int z) {
        if (!touches(x, z, x, z) || y < minY || y > maxY) {
            return null;
        }
        int[] ids = index.get(key(Math.floorDiv(x - ox, cell), Math.floorDiv(z - oz, cell)));
        if (ids == null) {
            return null;
        }
        String found = null;
        int bestOrder = Integer.MIN_VALUE;
        for (int id : ids) {
            Piece p = pieces.get(id);
            if (p.contains(x, y, z)) {
                if (found == null) {
                    found = "";
                }
                if (p.zone != null && p.order >= bestOrder) {
                    bestOrder = p.order;
                    found = p.zone;
                }
            }
        }
        return found;
    }

    /** A gate's doorway {x, y (floor), z, facing side}, or null. */
    public int[] doorway(String setPiece) {
        int[] d = doorways.get(setPiece);
        return d == null ? null : d.clone();
    }

    /** A set piece's interior {x0, y, z0, x1, y + height - 1, z1} on its own level, or null if it wasn't placed. */
    public int[] setPiece(String id) {
        for (Node n : nodes) {
            if (n.set != null && n.set.id().equals(id)) {
                return new int[] {n.x0(), n.y, n.z0(), n.x1(), n.y + n.h - 1, n.z1()};
            }
        }
        return null;
    }

    /** Every maze room and junction (not set pieces): {x0, y, z0, x1, y + height - 1, z1}. */
    public List<int[]> mazeRooms() {
        List<int[]> out = new ArrayList<>();
        for (Node n : nodes) {
            if (n.set == null && !n.kind.equals("stair")) {
                out.add(new int[] {n.x0(), n.y, n.z0(), n.x1(), n.y + n.h - 1, n.z1()});
            }
        }
        return out;
    }

    /** How many levels the hidden route passes through. */
    public int routeLevels() {
        return (int) route.stream().map(n -> n.level.name()).distinct().count();
    }

    /**
     * What is wrong with the roads, empty if nothing: the great road must run the whole hidden route with arrows,
     * every set piece the data names must sit on a road, and from every room and junction the waymarks (each
     * node's way home) must lead to a road without going round in circles.
     */
    public List<String> roadProblems() {
        List<String> out = new ArrayList<>();
        DelveSpec.Roads roads = spec.roads;
        if (roads == null) {
            return out;
        }
        for (Edge e : edges) {
            if (e.route && (e.tier != 2 || e.forward == 0)) {
                out.add("route edge " + e.a + " - " + e.b + " is not great road with arrows");
            }
        }
        for (String id : roads.to()) {
            boolean placed = false;
            boolean reached = false;
            for (Node n : nodes) {
                if (n.set != null && n.set.id().equals(id)) {
                    placed = true;
                    reached |= n.road;
                }
            }
            if (placed && !reached) {
                out.add("set piece " + id + " is on no road");
            }
        }
        java.util.Set<Node> kept = new java.util.HashSet<>(nodes);
        int lost = 0;
        for (Node n : nodes) {
            Node at = n;
            int steps = 0;
            while (!at.road && at.home != null && steps <= nodes.size()) {
                at = at.home.other(at);
                steps++;
            }
            if (!at.road || !kept.contains(at)) {
                lost++;
            }
        }
        if (lost > 0) {
            out.add(lost + " nodes whose waymarks lead to no road");
        }
        return out;
    }

    /** How many times the great road changes heading, and how many corridors it runs (stairs not counted). */
    public int[] routeTurns() {
        int turns = 0;
        int runs = 0;
        int heading = -1;
        for (int i = 0; i + 1 < route.size(); i++) {
            Node a = route.get(i);
            Node b = route.get(i + 1);
            if (a.level != b.level) {
                heading = -1;
                continue;
            }
            int dx = Integer.signum(b.col - a.col);
            int dz = Integer.signum(b.row - a.row);
            int h = dx > 0 ? 1 : dx < 0 ? 3 : dz > 0 ? 2 : 0;
            if (heading >= 0 && h != heading) {
                turns++;
            }
            heading = h;
            runs++;
        }
        return new int[] {turns, runs};
    }

    public int nodeCount() {
        return nodes.size();
    }

    public int pieceCount() {
        return pieces.size();
    }
}
