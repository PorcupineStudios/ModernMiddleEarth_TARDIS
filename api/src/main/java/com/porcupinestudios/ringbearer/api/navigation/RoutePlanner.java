package com.porcupinestudios.ringbearer.api.navigation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Routes for big creatures that climb (phase 3 of {@code docs/plans/large-creature-navigation.md}): walking, stepping,
 * dropping, climbing a wall head first and going head first down a cliff, in one search, so a chasmfiend works out
 * for itself whether to walk round, climb out or go down to reach what it wants. Plain Java over a {@link Voxels}
 * view of the world, so the game ({@code LevelVoxels}), the offline course ({@code api/tools/rig_course}) and the
 * tests all plan with the same code.
 *
 * <p>The search is A* over the spots its body can stand on: a column whose block below is solid, with room for its
 * core box (its {@link Ability#width} and {@link Ability#height}) above. From a spot it can:
 * <ul>
 * <li>walk to any of the 8 neighbours whose floor is at most {@code step} up or {@code drop} down (diagonals only when
 * both sides are open too, so it never cuts a corner);</li>
 * <li>climb: where the way ahead is a wall higher than its step, up the face to the first spot on top within
 * {@code climb} blocks, if the face is clear in front of it all the way up (no overhang in its way) and there is room
 * on top to come level ({@code landing});</li>
 * <li>go down: where the ground ahead falls away more than {@code drop}, head first down to the first floor within
 * {@code climb} blocks, if the drop is clear and there is room straight ahead at the bottom to level out (it can't
 * turn while nose down without its belly swinging off the rock, so a chasm narrower than half its length is gone down
 * somewhere wider).</li>
 * </ul>
 * Each costs time ({@code walk}, {@code climb_cost} and {@code down_cost} a block), so it climbs when walking round
 * is longer. A goal it can't reach gives the route to the spot nearest it ({@link Route#reached} false).
 */
public final class RoutePlanner {
    private RoutePlanner() {
    }


    /** The world as the planner sees it: which blocks stop a body. */
    public interface Voxels {
        boolean solid(int x, int y, int z);
    }

    /**
     * What the creature can do, in blocks at its present size.
     *
     * @param width its core box's width (the columns it needs free)
     * @param height its core box's height
     * @param step the most it walks up
     * @param drop the most it walks down
     * @param climb the most it climbs up a wall or down a cliff (0: it doesn't climb)
     * @param landing how much flat ground it needs at the top or bottom of a climb to come level (about its length)
     * @param climbCost what a block of climbing costs, against a block of walking (1)
     * @param downCost what a block of going down costs
     */
    public record Ability(double width, double height, double step, double drop, double climb, double landing,
            double climbCost, double downCost) {
        int radius() {
            return Math.max(0, (int) Math.ceil(width / 2 - 0.5));
        }

        int tall() {
            return Math.max(1, (int) Math.ceil(height));
        }
    }

    public enum Kind { WALK, CLIMB_UP, CLIMB_DOWN }

    /**
     * One part of a route: a walk to (x, y, z) (y the floor), or a climb up or down along (dx, dz) from where the last
     * move ended to (x, y, z), the first spot past the top or at the foot.
     */
    public record Move(Kind kind, int x, int y, int z, int dx, int dz) {
    }

    /** A route: its moves from the start, whether its end is at the goal, and how many spots the search looked at. */
    public record Route(List<Move> moves, boolean reached, int visited) {
        public boolean climbs() {
            return moves.stream().anyMatch(m -> m.kind != Kind.WALK);
        }
    }

    /** How far out from its line it leans over a ledge on the face it climbs (blocks). */
    static final int STAND_OFF = 3;

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /**
     * The cheapest route from the spot nearest (sx, sy, sz) to within {@code near} blocks of (gx, gy, gz), searching at
     * most {@code maxNodes} spots within {@code range} blocks of the start; or, when there is none, to the spot
     * nearest the goal it can reach. Null when it isn't standing anywhere it can stand.
     */
    public static Route plan(Voxels v, Ability a, double sx, double sy, double sz, double gx, double gy, double gz,
            double near, int range, int maxNodes) {
        Search s = new Search(v, a, (int) Math.floor(sx), (int) Math.floor(sz), range);
        int[] start = s.standNear((int) Math.floor(sx), (int) Math.floor(sy + 0.01), (int) Math.floor(sz));
        if (start == null) {
            return null;
        }
        return s.run(start, gx, gy, gz, near, maxNodes);
    }

    private static final class Search {
        final Voxels v;
        final Ability a;
        final int r;
        final int tall;
        final int ox;
        final int oz;
        final int range;
        final Map<Long, Boolean> standCache = new HashMap<>();

        Search(Voxels v, Ability a, int ox, int oz, int range) {
            this.v = v;
            this.a = a;
            this.r = a.radius();
            this.tall = a.tall();
            this.ox = ox;
            this.oz = oz;
            this.range = range;
        }

        static long key(int x, int y, int z) {
            return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
        }

        boolean inRange(int x, int z) {
            return Math.abs(x - ox) <= range && Math.abs(z - oz) <= range;
        }

        /**
         * Whether its body stands at (x, y, z), y the floor: solid under the middle, and its core box free above (the
         * middle column from the floor up, the rest from a block up, so a one-block bump under its side is stepped over).
         */
        boolean stand(int x, int y, int z) {
            return standCache.computeIfAbsent(key(x, y, z), k -> {
                if (!v.solid(x, y - 1, z)) {
                    return false;
                }
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        int from = dx == 0 && dz == 0 ? y : y + 1;
                        for (int yy = from; yy < y + tall; yy++) {
                            if (v.solid(x + dx, yy, z + dz)) {
                                return false;
                            }
                        }
                    }
                }
                return true;
            });
        }

        /** The spot it stands on nearest (x, y, z): a few blocks up or down. */
        /**
         * The spot it stands on: its own column, a few blocks down or up, or failing that the nearest column round it
         * (a body pressed to a wall has its middle less than its half-width from the rock).
         */
        int[] standNear(int x, int y, int z) {
            for (int ring = 0; ring <= r + 1; ring++) {
                for (int d = 0; d <= 4; d++) {
                    for (int i = -ring; i <= ring; i++) {
                        for (int j = -ring; j <= ring; j++) {
                            if (Math.max(Math.abs(i), Math.abs(j)) != ring) {
                                continue;
                            }
                            if (stand(x + i, y - d, z + j)) {
                                return new int[] {x + i, y - d, z + j};
                            }
                            if (d > 0 && stand(x + i, y + d, z + j)) {
                                return new int[] {x + i, y + d, z + j};
                            }
                        }
                    }
                }
            }
            return null;
        }

        /** Its core's columns across (dx, dz) at (x, z), at height y, free. */
        boolean free(int x, int y, int z, int dx, int dz) {
            int px = -dz;
            int pz = dx;
            for (int k = -r; k <= r; k++) {
                if (v.solid(x + px * k, y, z + pz * k)) {
                    return false;
                }
            }
            return true;
        }

        /**
         * The space a climb moves it through, from y0 to y1 (exclusive), in front of the rock that lies along (dx, dz) from
         * (x, z): at every height its core fits there, or up to {@link #STAND_OFF} blocks further back (it leans out over
         * a strata ledge, as the rig holds its body off the rock). Rock jutting out further (an overhang) stops the climb.
         */
        boolean clear(int x, int z, int y0, int y1, int dx, int dz) {
            for (int y = y0; y < y1; y++) {
                boolean ok = false;
                for (int k = 0; k <= STAND_OFF && !ok; k++) {
                    ok = free(x - dx * k, y, z - dz * k, dx, dz);
                }
                if (!ok) {
                    return false;
                }
            }
            return true;
        }

        /** The highest floor it stands on in column (x, z) from {@code hi} down to {@code lo}, or MIN_VALUE. */
        int floorIn(int x, int z, int hi, int lo) {
            for (int y = hi; y >= lo; y--) {
                if (stand(x, y, z)) {
                    return y;
                }
            }
            return Integer.MIN_VALUE;
        }

        /**
         * Whether there is room to come level beyond (x, y, z) along (dx, dz): {@code share} of its {@code landing} of
         * nearly flat ground (a block up or down a column) it fits on, so its jaws, still nose down or up, meet no rubble
         * or far wall. Over a top it needs half; at the foot of a cliff all of it, as it levels out straight ahead (in a
         * chasm narrower than that its head would go into the far wall).
         */
        boolean room(int x, int y, int z, int dx, int dz, double share) {
            int need = (int) Math.ceil(a.landing() * share);
            for (int k = 1; k <= need; k++) {
                if (floorIn(x + dx * k, z + dz * k, y + 1, y - 1) == Integer.MIN_VALUE) {
                    return false;
                }
            }
            return true;
        }

        record Node(int x, int y, int z, double g, double f, Node from, Kind kind, int dx, int dz) {
        }

        Route run(int[] s, double gx, double gy, double gz, double near, int maxNodes) {
            PriorityQueue<Node> open = new PriorityQueue<>((p, q) -> Double.compare(p.f, q.f));
            Map<Long, Double> best = new HashMap<>();
            Node first = new Node(s[0], s[1], s[2], 0, h(s[0], s[1], s[2], gx, gy, gz), null, Kind.WALK, 0, 0);
            open.add(first);
            best.put(key(s[0], s[1], s[2]), 0.0);
            Node closest = first;
            double closestD = dist(first, gx, gy, gz);
            int visited = 0;
            int up = (int) Math.floor(a.step());
            int down = (int) Math.floor(a.drop());
            int climb = (int) Math.floor(a.climb());
            while (!open.isEmpty() && visited < maxNodes) {
                Node n = open.poll();
                Double known = best.get(key(n.x, n.y, n.z));
                if (known != null && known < n.g - 1e-9) {
                    continue;
                }
                visited++;
                double d = dist(n, gx, gy, gz);
                if (d < closestD) {
                    closestD = d;
                    closest = n;
                }
                if (horizontal(n, gx, gz) <= near && Math.abs(n.y - gy) <= Math.max(3, a.height())) {
                    return route(n, true, visited);
                }
                for (int[] dir : DIRS) {
                    int dx = dir[0];
                    int dz = dir[1];
                    int x = n.x + dx;
                    int z = n.z + dz;
                    if (!inRange(x, z)) {
                        continue;
                    }
                    boolean diag = dx != 0 && dz != 0;
                    double len = diag ? Math.sqrt(2) : 1;
                    int f = floorIn(x, z, n.y + up, n.y - down);
                    if (f != Integer.MIN_VALUE) {
                        if (diag && (floorIn(n.x + dx, n.z, Math.max(n.y, f) + up, Math.min(n.y, f) - down) == Integer.MIN_VALUE
                                || floorIn(n.x, n.z + dz, Math.max(n.y, f) + up, Math.min(n.y, f) - down) == Integer.MIN_VALUE)) {
                            continue;
                        }
                        // a step down costs a little: it takes care with its weight
                        push(open, best, n, x, f, z, len + Math.max(0, n.y - f) * 0.25, Kind.WALK, dx, dz, gx, gy, gz);
                        continue;
                    }
                    if (climb <= 0 || diag) {
                        continue; // climbs and descents square to the rock: up or down along an axis
                    }
                    // the rock its front meets: just past its core's half width
                    int wx = n.x + dx * (r + 1);
                    int wz = n.z + dz * (r + 1);
                    if (v.solid(wx, n.y + up + 1, wz) || v.solid(wx, n.y + 1, wz) && v.solid(wx, n.y + up, wz)) {
                        climbUp(open, best, n, dx, dz, up, climb, gx, gy, gz);
                    } else {
                        climbDown(open, best, n, dx, dz, down, climb, gx, gy, gz);
                    }
                }
            }
            return route(closest, false, visited);
        }

        /** Up the wall ahead: to the first spot on top within its climb, the face clear in front of it all the way. */
        void climbUp(PriorityQueue<Node> open, Map<Long, Double> best, Node n, int dx, int dz, int up, int climb,
                double gx, double gy, double gz) {
            for (int k = r + 1; k <= r + 4; k++) { // the top: on the face's column, or in from it (a wall leaning back)
                int x = n.x + dx * k;
                int z = n.z + dz * k;
                int top = Integer.MIN_VALUE;
                for (int y = n.y + up + 1; y <= n.y + climb; y++) {
                    if (stand(x, y, z)) {
                        top = y;
                        break;
                    }
                }
                if (top == Integer.MIN_VALUE) {
                    continue;
                }
                // in front of the face, from its floor to a body's height over the top
                if (!clear(n.x, n.z, n.y, top + tall, dx, dz)) {
                    return;
                }
                if (!room(x, top, z, dx, dz, 0.5)) {
                    return;
                }
                push(open, best, n, x, top, z, 4 + (top - n.y) * a.climbCost(), Kind.CLIMB_UP, dx, dz, gx, gy, gz);
                return;
            }
        }

        /** Down the cliff ahead: to the first floor within its climb, the drop clear and room at its foot to level out. */
        void climbDown(PriorityQueue<Node> open, Map<Long, Double> best, Node n, int dx, int dz, int down, int climb,
                double gx, double gy, double gz) {
            int x = n.x + dx;
            int z = n.z + dz;
            if (!inRange(x, z)) {
                return;
            }
            for (int k = 1; k <= r + 2; k++) { // the foot: just past the edge, or further out (its core clear of the face)
                int fx = n.x + dx * k;
                int fz = n.z + dz * k;
                int foot = floorIn(fx, fz, n.y - down - 1, n.y - climb);
                if (foot == Integer.MIN_VALUE) {
                    continue;
                }
                if (!clear(x, z, foot, n.y + tall, -dx, -dz)) {
                    return;
                }
                if (!room(fx, foot, fz, dx, dz, 1)) { // it levels out straight ahead: turning while nose down twists it off the rock
                    return;
                }
                push(open, best, n, fx, foot, fz, 4 + (n.y - foot) * a.downCost(), Kind.CLIMB_DOWN, dx, dz, gx, gy, gz);
                return;
            }
        }

        void push(PriorityQueue<Node> open, Map<Long, Double> best, Node from, int x, int y, int z, double cost, Kind kind,
                int dx, int dz, double gx, double gy, double gz) {
            // turning costs a little, so it keeps a heading rather than zigzag
            if (from.from != null && (from.dx != dx || from.dz != dz)) {
                cost += 0.15;
            }
            double g = from.g + cost;
            long k = key(x, y, z);
            Double known = best.get(k);
            if (known != null && known <= g) {
                return;
            }
            best.put(k, g);
            open.add(new Node(x, y, z, g, g + h(x, y, z, gx, gy, gz), from, kind, dx, dz));
        }

        static double h(int x, int y, int z, double gx, double gy, double gz) {
            return Math.sqrt((x + 0.5 - gx) * (x + 0.5 - gx) + (z + 0.5 - gz) * (z + 0.5 - gz));
        }

        static double horizontal(Node n, double gx, double gz) {
            return Math.sqrt((n.x + 0.5 - gx) * (n.x + 0.5 - gx) + (n.z + 0.5 - gz) * (n.z + 0.5 - gz));
        }

        static double dist(Node n, double gx, double gy, double gz) {
            return Math.sqrt(horizontal(n, gx, gz) * horizontal(n, gx, gz) + (n.y - gy) * (n.y - gy));
        }

        static Route route(Node end, boolean reached, int visited) {
            List<Move> moves = new ArrayList<>();
            for (Node n = end; n.from != null; n = n.from) {
                moves.add(new Move(n.kind, n.x, n.y, n.z, n.dx, n.dz));
            }
            Collections.reverse(moves);
            return new Route(moves, reached, visited);
        }
    }
}
