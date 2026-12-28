package com.porcupinestudios.tardisrb.wiring;

import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Lays a wire on the block grid: along floors, walls and ceilings, round corners inside and out, never through the
 * air. It takes the shortest way with the fewest turns, and the first of 8 lanes that no other wire uses there.
 * Used by the server for real wires and by the client for the see-through preview, with the same result.
 */
public final class WirePath {
    /** A pixel. Every cable is exactly one wide and one tall. */
    public static final double PX = 1 / 16.0;
    /** Lanes from the middle of the surface outward, so a few wires stay together. */
    private static final int[] LANE_ORDER = {3, 4, 2, 5, 1, 6, 0, 7};
    private static final int LIMIT = 60000;
    /** How many ways are tried when every lane of the first would touch another wire, and what going the same way costs. */
    private static final int TRIES = 5;
    private static final int SAME_WAY = 12;

    private WirePath() {}

    public record Laid(List<Wire.Step> path, int lane) {}

    private record Node(BlockPos cell, Direction face, Direction dir) {}

    private record Open(Node node, int cost, int guess) {}

    /** A lane of one surface of one block, along one axis: what two wires must not share. */
    private record Slot(BlockPos cell, Direction face, Direction.Axis axis, int lane) {}

    /**
     * What already lies on the surfaces. Wires keep off buses and buses off wires and each other, except that a wire
     * may pass straight over a bus that runs straight the other way; it then steps up over the casing.
     */
    public static final class Ground {
        private final Set<Wire.Step> shut = new HashSet<>();
        private final Map<Wire.Step, Direction.Axis> cross = new HashMap<>();

        /** What is in the way of a wire: buses. */
        public static Ground forWire(Iterable<Bus> buses) {
            Ground g = new Ground();
            buses.forEach(b -> g.add(b.path(), true));
            return g;
        }

        /** What is in the way of a bus: wires, and other buses. */
        public static Ground forBus(Iterable<Wire> wires, Iterable<Bus> buses) {
            Ground g = new Ground();
            wires.forEach(w -> g.add(w.path(), true));
            buses.forEach(b -> g.add(b.path(), false));
            return g;
        }

        private void add(List<Wire.Step> path, boolean crossed) {
            for (int i = 0; i < path.size(); i++) {
                Wire.Step s = path.get(i);
                Direction in = i == 0 ? null : arrive(path.get(i - 1), s);
                Direction go = i + 1 == path.size() ? null : leave(s, path.get(i + 1));
                if (!crossed || in == null || in != go
                        || cross.getOrDefault(s, in.getAxis()) != in.getAxis()) {
                    shut.add(s);
                } else {
                    cross.put(s, in.getAxis());
                }
            }
        }

        private boolean free(Wire.Step s) {
            return !shut.contains(s) && !cross.containsKey(s);
        }

        /** Whether something that came into a step along {@code in} may go on along {@code go}. */
        private boolean on(Wire.Step s, Direction in, Direction go) {
            Direction.Axis a = cross.get(s);
            return a == null || in == go && go.getAxis() != a;
        }
    }

    /** How much higher than usual a wire lies on a step: the height of the bus it passes over there. */
    public static Map<Wire.Step, Double> lifts(Iterable<Bus> buses) {
        Map<Wire.Step, Double> out = new HashMap<>();
        buses.forEach(b -> b.path().forEach(s -> out.put(s, b.height())));
        return out;
    }

    /** Wires' lanes in the way of new ones. */
    public static final class Lanes {
        private final Set<Slot> taken = new HashSet<>();

        private final Collection<Wire> wires;
        private final Function<Wire, List<Vec3>> lines;

        /** {@code lines} gives a wire's corners, or null while its machines are out of reach. */
        public Lanes(Collection<Wire> wires, Function<Wire, List<Vec3>> lines) {
            this.wires = wires;
            this.lines = lines;
            wires.forEach(w -> taken.addAll(slots(w.path(), w.lane())));
        }

        /** How much of a line lies inside wires that share a machine with it, where they fan out to their ports. */
        private double overlap(List<Vec3> line, BlockPos from, BlockPos to) {
            double sum = 0;
            for (Wire w : wires) {
                if (Stream.of(w.from().pos(), w.to().pos()).anyMatch(p -> p.equals(from) || p.equals(to))) {
                    List<Vec3> other = lines.apply(w);
                    sum += other == null ? 0 : touching(line, other);
                }
            }
            return sum;
        }

        private boolean free(List<Wire.Step> path, int lane) {
            return Collections.disjoint(taken, slots(path, lane));
        }
    }

    /** How much of two wires' cables lie in the same place, in blocks of length. */
    public static double touching(List<Vec3> a, List<Vec3> b) {
        double sum = 0;
        double h = 0.49 * PX;
        for (int i = 0; i + 1 < a.size(); i++) {
            AABB x = new AABB(a.get(i), a.get(i + 1)).inflate(h);
            for (int j = 0; j + 1 < b.size(); j++) {
                AABB y = new AABB(b.get(j), b.get(j + 1)).inflate(h);
                if (x.intersects(y)) {
                    AABB both = x.intersect(y);
                    sum += Math.max(both.getXsize(), Math.max(both.getYsize(), both.getZsize()));
                }
            }
        }
        return sum;
    }

    /** Where a look from {@code eye} to {@code end} first meets a cable (within a pixel or so of it), or null. */
    public static Vec3 meets(List<Vec3> line, Vec3 eye, Vec3 end) {
        Vec3 best = null;
        for (int i = 0; i + 1 < line.size(); i++) {
            Vec3 p = new AABB(line.get(i), line.get(i + 1)).inflate(1.1 * PX).clip(eye, end).orElse(null);
            if (p != null && (best == null || p.distanceToSqr(eye) < best.distanceToSqr(eye))) {
                best = p;
            }
        }
        return best;
    }

    private static Set<Slot> slots(List<Wire.Step> path, int lane) {
        Set<Slot> out = new HashSet<>();
        for (int i = 0; i < path.size(); i++) {
            Wire.Step s = path.get(i);
            Direction in = i == 0 ? null : arrive(path.get(i - 1), s);
            Direction go = i + 1 == path.size() ? null : leave(s, path.get(i + 1));
            for (Direction d : new Direction[] {in, go}) {
                if (d != null) {
                    out.add(new Slot(s.cell(), s.face(), d.getAxis(),
                            d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? lane : Wire.LANES - 1 - lane));
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ surfaces

    /** Whether a cable may lie in this block: nothing solid and no liquid in it, or only plates that hide wires. */
    static boolean open(Level level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.isAir() || s.getBlock() instanceof CoverBlock || s.getFluidState().isEmpty() && s.getCollisionShape(level, p).isEmpty();
    }

    static boolean holds(Level level, BlockPos cell, Direction face) {
        BlockPos p = cell.relative(face);
        return level.getBlockState(p).isFaceSturdy(level, p, face.getOpposite());
    }

    /** Whether a laid wire still has room and something to lie on, all along. */
    public static boolean stands(Level level, List<Wire.Step> path) {
        for (Wire.Step s : path) {
            if (level.isLoaded(s.cell()) && (!open(level, s.cell()) || !holds(level, s.cell(), s.face()))) {
                return false;
            }
        }
        return true;
    }

    /** The direction a wire leaves step {@code a} toward step {@code b}. */
    public static Direction leave(Wire.Step a, Wire.Step b) {
        if (a.cell().equals(b.cell())) {
            return b.face(); // inside corner: it runs up to the wall, then along it
        }
        if (a.face() == b.face()) {
            BlockPos d = b.cell().subtract(a.cell());
            return Direction.getNearest(d.getX(), d.getY(), d.getZ());
        }
        return b.face().getOpposite(); // outside corner: over the edge
    }

    /** The direction it runs when it comes into step {@code b} from step {@code a}. */
    public static Direction arrive(Wire.Step a, Wire.Step b) {
        if (a.cell().equals(b.cell())) {
            return a.face().getOpposite();
        }
        return a.face() == b.face() ? leave(a, b) : a.face();
    }

    // ------------------------------------------------------------------ finding the way

    /**
     * The way from one machine to another past every {@code via}, or empty when there is none within reach. If it would
     * touch another wire in every lane, a few ways round are tried and the one that touches least is taken.
     */
    public static Optional<Laid> find(Level level, BlockPos from, SignalPorts.Port out, BlockPos to,
            SignalPorts.Port in, List<BlockPos> via, Lanes lanes, Iterable<Bus> buses, int reach) {
        Ground ground = Ground.forWire(buses);
        Map<Wire.Step, Double> lifts = lifts(buses);
        Laid best = null;
        double least = Double.MAX_VALUE;
        Set<Wire.Step> shun = new HashSet<>();
        for (int i = 0; i < TRIES && least > 1e-6; i++) {
            List<Wire.Step> way = way(level, from, out, to, in, via, reach, shun, ground);
            if (way == null) {
                break;
            }
            for (int lane : LANE_ORDER) {
                if (lanes.free(way, lane)) {
                    double over = lanes.overlap(line(way, lane, from, out, to, in, lifts), from, to);
                    if (over < least - 1e-6) {
                        least = over;
                        best = new Laid(List.copyOf(way), lane);
                    }
                }
            }
            shun.addAll(way);
        }
        return Optional.ofNullable(best);
    }

    private static List<Wire.Step> way(Level level, BlockPos from, SignalPorts.Port out, BlockPos to,
            SignalPorts.Port in, List<BlockPos> via, int reach, Set<Wire.Step> shun, Ground ground) {
        BlockPos first = from.relative(out.side());
        BlockPos last = to.relative(in.side());
        return way(level, around(level, List.of(from), true), around(level, List.of(to), true),
                c -> c.equals(first) ? 0 : 15, c -> c.equals(last) ? 0 : 15, to, via, reach, shun, ground);
    }

    private static List<Wire.Step> way(Level level, Map<Wire.Step, Direction> starts, Map<Wire.Step, Direction> ends,
            ToIntFunction<BlockPos> begin, ToIntFunction<BlockPos> finish, BlockPos to, List<BlockPos> via, int reach,
            Set<Wire.Step> shun, Ground ground) {
        List<Wire.Step> whole = new ArrayList<>();
        for (int i = 0; i <= via.size(); i++) {
            boolean end = i == via.size();
            List<Wire.Step> leg = search(level, starts, end ? ends : around(level, List.of(via.get(i)), true),
                    i == 0 ? begin : c -> 0, end ? finish : c -> 0, end ? to : via.get(i), reach - whole.size(), shun,
                    ground);
            if (leg == null) {
                return null;
            }
            whole.addAll(whole.isEmpty() ? leg : leg.subList(1, leg.size()));
            Map<Wire.Step, Direction> on = new HashMap<>();
            on.put(whole.get(whole.size() - 1), null); // it may turn back from a via; unloop tidies that
            starts = on;
        }
        return unloop(whole);
    }

    /**
     * The way of a bus from one machine to another. It may end at any block beside anything the machines are joined to
     * ({@link SignalPorts#bank}), rather not where their wires leave, and always sets off away from them.
     */
    public static Optional<Bus> findBus(Level level, BlockPos a, BlockPos b, int size, List<BlockPos> via,
            Ground ground, int reach) {
        // a side a player chose is a wish: with no way from there, the bus takes any other
        Optional<Bus> way = findBus(level, a, b, size, via, ground, reach, true);
        return way.isPresent() ? way : findBus(level, a, b, size, via, ground, reach, false);
    }

    private static Optional<Bus> findBus(Level level, BlockPos a, BlockPos b, int size, List<BlockPos> via,
            Ground ground, int reach, boolean wished) {
        SignalPorts from = Ports.of(level, a);
        SignalPorts to = Ports.of(level, b);
        if (from == null || to == null) {
            return Optional.empty();
        }
        Map<Wire.Step, Direction> starts = exits(level, from.bank(a), wished);
        Map<Wire.Step, Direction> ends = exits(level, to.bank(b), wished);
        // a start knows the way it came: out of the machine
        Map<Wire.Step, Direction> out = new HashMap<>();
        starts.forEach((s, d) -> out.put(s, d == s.face() ? null : d.getOpposite()));
        Set<BlockPos> wires = new HashSet<>();
        from.ports().forEach(p -> wires.add(a.relative(p.side())));
        to.ports().forEach(p -> wires.add(b.relative(p.side())));
        List<Wire.Step> path = way(level, out, ends, c -> wires.contains(c) ? 15 : 0, c -> wires.contains(c) ? 15 : 0,
                b, via, reach, Set.of(), ground);
        if (path == null) {
            return Optional.empty();
        }
        int n = path.size();
        Direction head = starts.get(path.get(0));
        Direction tail = ends.get(path.get(n - 1));
        if (n > 1 && (leave(path.get(0), path.get(1)) == head
                || arrive(path.get(n - 2), path.get(n - 1)) == tail.getOpposite())) {
            return Optional.empty(); // a via made it run back into its own machine
        }
        return Optional.of(new Bus(0, a, b, size, List.copyOf(path), head, tail, List.copyOf(via)));
    }

    /** Where a bus may start beside a machine: at the sides players chose for it, if they chose any that has room. */
    private static Map<Wire.Step, Direction> exits(Level level, List<BlockPos> bank, boolean wished) {
        Map<Wire.Step, Direction> chosen = new HashMap<>();
        for (BlockPos p : wished ? bank : List.<BlockPos>of()) {
            SignalPorts one = Ports.of(level, p);
            Direction d = one == null ? null : one.exit();
            if (d != null) {
                around(level, p.relative(d), d.getOpposite(), chosen);
            }
        }
        return chosen.isEmpty() ? around(level, bank, false) : chosen;
    }

    /** Takes out any loop that going past a {@code via} and back made. */
    private static List<Wire.Step> unloop(List<Wire.Step> path) {
        List<Wire.Step> out = new ArrayList<>();
        for (Wire.Step s : path) {
            int seen = out.indexOf(s);
            if (seen >= 0) {
                out.subList(seen, out.size()).clear();
            }
            out.add(s);
        }
        return out;
    }

    /**
     * Every surface a wire could start from beside these blocks, or in them when they aren't solid (a lever), with the
     * way from there to the block; {@code any} leaves that out, for wires, which may end in any direction.
     */
    private static Map<Wire.Step, Direction> around(Level level, List<BlockPos> blocks, boolean any) {
        Map<Wire.Step, Direction> out = new HashMap<>();
        for (BlockPos p : blocks) {
            for (Direction d : Direction.values()) {
                around(level, p.relative(d), any ? null : d.getOpposite(), out);
            }
            if (any) {
                around(level, p, null, out);
            }
        }
        return out;
    }

    private static void around(Level level, BlockPos c, Direction to, Map<Wire.Step, Direction> out) {
        if (level.isLoaded(c) && open(level, c)) {
            for (Direction f : Direction.values()) {
                if (holds(level, c, f)) {
                    out.putIfAbsent(new Wire.Step(c.immutable(), f), to);
                }
            }
        }
    }

    /**
     * The cheapest way from any start to any goal. A start's direction is the way it was come into (or null); a goal's is
     * the way on from it, which must not be straight back (or null).
     */
    private static List<Wire.Step> search(Level level, Map<Wire.Step, Direction> starts,
            Map<Wire.Step, Direction> goals, ToIntFunction<BlockPos> begin, ToIntFunction<BlockPos> finish,
            BlockPos aim, int reach, Set<Wire.Step> shun, Ground ground) {
        if (goals.isEmpty() || reach <= 0) {
            return null;
        }
        Map<Node, Integer> cost = new HashMap<>();
        Map<Node, Node> prev = new HashMap<>();
        Map<Long, Boolean> openCells = new HashMap<>();
        // every tie is settled, so the same place always gives the same way, on the server and on every client
        PriorityQueue<Open> todo = new PriorityQueue<>(Comparator.comparingInt(Open::guess)
                .thenComparing(o -> o.node.cell).thenComparing(o -> o.node.face)
                .thenComparingInt(o -> o.node.dir == null ? -1 : o.node.dir.ordinal()).thenComparingInt(Open::cost));
        for (Map.Entry<Wire.Step, Direction> e : starts.entrySet()) {
            Wire.Step s = e.getKey();
            if (!ground.free(s)) {
                continue;
            }
            Node n = new Node(s.cell(), s.face(), e.getValue());
            int c = begin.applyAsInt(s.cell());
            cost.put(n, c);
            todo.add(new Open(n, c, c + guess(s.cell(), aim)));
        }
        Node end = null;
        int best = Integer.MAX_VALUE;
        while (!todo.isEmpty() && cost.size() < LIMIT) {
            Open o = todo.poll();
            Node n = o.node;
            if (o.guess >= best) {
                break;
            }
            if (o.cost > cost.get(n)) {
                continue;
            }
            Wire.Step here = new Wire.Step(n.cell, n.face);
            Direction on = goals.get(here);
            if (goals.containsKey(here) && ground.free(here) && (on == null || n.dir == null || n.dir != on.getOpposite())) {
                int c = o.cost + finish.applyAsInt(n.cell);
                if (c < best) {
                    best = c;
                    end = n;
                }
            }
            for (Direction d : Direction.values()) {
                if (d.getAxis() == n.face.getAxis() || n.dir != null && d == n.dir.getOpposite()
                        || !ground.on(here, n.dir, d)) {
                    continue;
                }
                int turn = n.dir == null || n.dir == d ? 0 : 4;
                BlockPos ahead = n.cell.relative(d);
                if (!level.isLoaded(ahead)) {
                    continue;
                }
                Node to;
                int step;
                if (holds(level, n.cell, d)) {
                    to = new Node(n.cell, d, n.face.getOpposite());
                    step = 6;
                } else if (!openCells.computeIfAbsent(ahead.asLong(), k -> open(level, ahead))) {
                    continue;
                } else if (holds(level, ahead, n.face)) {
                    to = new Node(ahead, n.face, d);
                    step = 10;
                } else {
                    BlockPos over = ahead.relative(n.face);
                    if (!level.isLoaded(over) || !openCells.computeIfAbsent(over.asLong(), k -> open(level, over))
                            || !holds(level, over, d.getOpposite())) {
                        continue;
                    }
                    to = new Node(over, d.getOpposite(), n.face);
                    step = 14;
                }
                Wire.Step there = new Wire.Step(to.cell.immutable(), to.face);
                if (ground.shut.contains(there)) {
                    continue;
                }
                int c = o.cost + step + turn + (shun.contains(there) ? SAME_WAY : 0);
                if (c < cost.getOrDefault(to, Integer.MAX_VALUE) && c <= reach * 10 + 30) {
                    cost.put(to, c);
                    prev.put(to, n);
                    todo.add(new Open(to, c, c + guess(to.cell, aim)));
                }
            }
        }
        if (end == null) {
            return null;
        }
        List<Wire.Step> path = new ArrayList<>();
        for (Node n = end; n != null; n = prev.get(n)) {
            path.add(new Wire.Step(n.cell, n.face));
        }
        Collections.reverse(path);
        return path;
    }

    private static int guess(BlockPos a, BlockPos b) {
        return Math.max(0, a.distManhattan(b) - 1) * 6;
    }

    // ------------------------------------------------------------------ its shape

    /** How far a lane's middle is from the middle of the surface: two pixels a lane, so there is a gap between cables. */
    private static double across(int lane) {
        return (lane - (Wire.LANES - 1) / 2.0) * 2 * PX;
    }

    /** Wires along one axis lie on the surface and those along the other pass over them, so they never touch. */
    private static double above(Direction face, Direction along) {
        Direction.Axis low = face.getAxis() == Direction.Axis.X ? Direction.Axis.Y : Direction.Axis.X;
        return along.getAxis() == low ? 0.5 * PX : 1.5 * PX;
    }

    private static Vec3 vec(Direction d, double by) {
        return new Vec3(d.getStepX() * by, d.getStepY() * by, d.getStepZ() * by);
    }

    /** To the left of a wire that runs along {@code d} on {@code face}, seen from above the surface. */
    private static Vec3 left(Direction face, Direction d) {
        Vec3 n = vec(face, -1);
        return n.cross(vec(d, 1));
    }

    /** The corners of a wire's middle line, from port to port; every stretch runs along one axis. */
    public static List<Vec3> line(List<Wire.Step> path, int lane, BlockPos from, SignalPorts.Port out, BlockPos to,
            SignalPorts.Port in, Map<Wire.Step, Double> lifts) {
        int n = path.size();
        List<Vec3> pts = fan(path.get(0), n == 1 ? null : leave(path.get(0), path.get(1)), lane, from, out);
        middle(pts, path, null, null, across(lane), (s, d) -> above(s.face(), d) + lifts.getOrDefault(s, 0.0));
        List<Vec3> tail = fan(path.get(n - 1), n == 1 ? null : arrive(path.get(n - 2), path.get(n - 1)).getOpposite(),
                Wire.LANES - 1 - lane, to, in);
        Collections.reverse(tail);
        square(pts, tail.get(0));
        pts.addAll(tail);
        return clean(pts);
    }

    private interface Height {
        double at(Wire.Step s, Direction along);
    }

    /** The corners between the first and the last block of a path; {@code come} and {@code on} are the ways in and out. */
    private static void middle(List<Vec3> pts, List<Wire.Step> path, Direction come, Direction on, double across,
            Height height) {
        for (int i = 0; i < path.size(); i++) {
            Wire.Step s = path.get(i);
            Wire.Step t = i + 1 == path.size() ? null : path.get(i + 1);
            Direction go = t == null ? on : leave(s, t);
            Vec3 base = Vec3.atCenterOf(s.cell()).add(vec(s.face(), 0.5));
            if (come != null && go != null && come != go) {
                Vec3 corner = base.add(left(s.face(), come).scale(across)).add(left(s.face(), go).scale(across));
                pts.add(corner.add(vec(s.face(), -height.at(s, come))));
                pts.add(corner.add(vec(s.face(), -height.at(s, go))));
            }
            if (t != null) {
                Vec3 lie = base.add(left(s.face(), go).scale(across));
                double h = height.at(s, go);
                double k = height.at(t, arrive(s, t));
                if (t.face() != s.face()) {
                    boolean inside = s.cell().equals(t.cell());
                    pts.add(lie.add(vec(s.face(), -h)).add(vec(go, inside ? 0.5 - k : 0.5 + k)));
                } else if (Math.abs(h - k) > 1e-6) {
                    // up over a bus, or down again, just outside its casing
                    Vec3 edge = lie.add(vec(go, 0.5 + (h < k ? -0.5 : 0.5) * PX));
                    pts.add(edge.add(vec(s.face(), -h)));
                    pts.add(edge.add(vec(s.face(), -k)));
                }
                come = arrive(s, t);
            }
        }
    }

    /**
     * The corners of something that runs along a whole path at one distance from its middle and one height: a strand in
     * a bus, or a wall of its casing. {@code head} and {@code tail} are the ways to the machines at its ends.
     */
    public static List<Vec3> strip(List<Wire.Step> path, Direction head, Direction tail, double across, double height) {
        List<Vec3> pts = new ArrayList<>();
        int n = path.size();
        Wire.Step s = path.get(0);
        Wire.Step e = path.get(n - 1);
        Direction come = head == s.face() ? null : head.getOpposite();
        Direction on = tail == e.face() ? null : tail;
        Direction go = n > 1 ? leave(s, path.get(1)) : on;
        Direction first = come != null ? come : go;
        Direction last = on != null ? on : n > 1 ? arrive(path.get(n - 2), e) : come;
        if (first == null || last == null) {
            return List.of(Vec3.atCenterOf(s.cell()), Vec3.atCenterOf(e.cell()));
        }
        pts.add(Vec3.atCenterOf(s.cell()).add(vec(s.face(), 0.5 - height)).add(left(s.face(), first).scale(across))
                .add(vec(first, come == null ? 0 : -0.5)));
        middle(pts, path, come, on, across, (x, d) -> height);
        pts.add(Vec3.atCenterOf(e.cell()).add(vec(e.face(), 0.5 - height)).add(left(e.face(), last).scale(across))
                .add(vec(last, on == null ? 0 : 0.5)));
        return clean(pts);
    }

    /**
     * From a port to the wire's lane on the first block it lies on. A strand leaves its row of ports straight, turns
     * along the row at its own lane's distance and then sets off, so strands that leave together never overlap.
     *
     * @param d the way the wire sets off, or null when it stays on this block
     * @param lane counted along {@code d}
     */
    private static List<Vec3> fan(Wire.Step s, Direction d, int lane, BlockPos home, SignalPorts.Port port) {
        Direction.Axis up = s.face().getAxis();
        Direction side = port.side();
        Direction.Axis r = port.row() != up ? port.row() : third(up, side.getAxis()); // along the row of ports
        Direction.Axis q = third(up, r); // away from it
        Vec3 base = Vec3.atCenterOf(s.cell()).add(vec(s.face(), 0.5));
        List<Vec3> out = new ArrayList<>();
        Vec3 p = port.at().add(Vec3.atLowerCornerOf(home));
        out.add(p);
        if (side.getAxis() != up) {
            p = p.add(vec(side, 2 * PX));
            out.add(p);
        }
        p = p.with(up, height(base, s.face(), q));
        out.add(p);
        Vec3 lie = d == null ? base : base.add(left(s.face(), d).scale(across(lane)));
        boolean alongRow = d != null && d.getAxis() == r;
        double turn = alongRow ? lie.get(q) : base.get(q) + across(lane);
        if (alongRow || d == null || Math.abs(p.get(r) - lie.get(r)) > 1e-6) {
            p = p.with(q, turn);
            out.add(p);
            if (d != null) {
                p = p.with(up, height(base, s.face(), r));
                out.add(p);
            }
            if (d != null && !alongRow) {
                p = p.with(r, lie.get(r));
                out.add(p);
                p = p.with(up, height(base, s.face(), q));
                out.add(p);
            }
        }
        if (alongRow && Math.abs(p.get(r) - base.get(r)) > 0.5) {
            out.add(p.with(r, base.get(r))); // the port stands over another block than the one the wire starts on
        }
        return out;
    }

    private static Direction.Axis third(Direction.Axis a, Direction.Axis b) {
        return Direction.Axis.VALUES[3 - a.ordinal() - b.ordinal()];
    }

    private static double height(Vec3 base, Direction face, Direction.Axis along) {
        return base.add(vec(face, -above(face, Direction.fromAxisAndDirection(along,
                Direction.AxisDirection.POSITIVE)))).get(face.getAxis());
    }

    /** Goes on to a point one axis at a time. */
    private static void square(List<Vec3> pts, Vec3 to) {
        Vec3 at = pts.get(pts.size() - 1);
        for (Direction.Axis a : Direction.Axis.values()) {
            if (Math.abs(at.get(a) - to.get(a)) > 1e-6) {
                at = at.with(a, to.get(a));
                pts.add(at);
            }
        }
    }

    /** A bracket over a wire: the middle of the cable it holds, the way it runs and the surface it is fixed to. */
    public record Clip(Vec3 at, Direction along, Direction face, double height) {}

    /** The brackets that hold a wire down: one in each block it runs straight through. */
    public static List<Clip> clips(List<Wire.Step> path, int lane) {
        List<Clip> out = new ArrayList<>();
        for (int i = 1; i + 1 < path.size(); i++) {
            Wire.Step s = path.get(i);
            Direction in = arrive(path.get(i - 1), s);
            if (in == leave(s, path.get(i + 1))) {
                double h = above(s.face(), in);
                out.add(new Clip(Vec3.atCenterOf(s.cell()).add(vec(s.face(), 0.5 - h))
                        .add(left(s.face(), in).scale(across(lane))), in, s.face(), h));
            }
        }
        return out;
    }

    /** Drops points that change nothing: repeats and those in the middle of a straight stretch. */
    private static List<Vec3> clean(List<Vec3> pts) {
        List<Vec3> out = new ArrayList<>();
        for (Vec3 p : pts) {
            int n = out.size();
            if (n > 0 && out.get(n - 1).distanceToSqr(p) < 1e-10) {
                continue;
            }
            if (n > 1) {
                Vec3 a = out.get(n - 1).subtract(out.get(n - 2)).normalize();
                Vec3 b = p.subtract(out.get(n - 1)).normalize();
                if (a.distanceToSqr(b) < 1e-8) {
                    out.set(n - 1, p);
                    continue;
                }
            }
            out.add(p);
        }
        return out;
    }
}
