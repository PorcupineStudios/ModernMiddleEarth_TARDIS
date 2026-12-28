package com.porcupinestudios.tardisrb.wiring;

import com.mojang.serialization.Codec;
import com.porcupinestudios.ringbearer.api.logic.LogicTuning;
import com.porcupinestudios.ringbearer.api.logic.Signal;
import com.porcupinestudios.ringbearer.api.logic.SignalPorts;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.net.WiringNet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Every wire of one world. Each tick a wire whose ends are loaded carries its output's value to its input, and only
 * when it changed. A wire whose way is built over, or whose floor is taken away, finds a new way; with none left, or
 * with an end gone, it is cut and its input told there is no signal. A {@link Bus} is laid the same way and joins every
 * port of its two machines that fits together, now and whenever they change.
 *
 * <p>Timing never depends on order: boards run in the level's tick and only see what wires brought them before it, and
 * after it every wire is read before any is written. One wire is one tick, however slow the server is.
 */
public final class WireNet extends SavedData {
    private static final String NAME = "tardis_rb_wires";
    private static final int VERSION = 1;
    /** How often a wire checks that both its machines still stand, in ticks. */
    private static final int CHECK = 20;

    /** A wire and what it carries right now. */
    private static final class Live {
        Wire wire;
        double value = Signal.NONE;
        /** False until the first write after loading, so inputs always get their value once. */
        boolean told;
        /** What it read this tick, and whether that has to be written. */
        double next;
        boolean ready;

        Live(Wire w) {
            wire = w;
        }
    }

    private final Map<Integer, Live> wires = new LinkedHashMap<>();
    private final Map<Integer, Bus> buses = new LinkedHashMap<>();
    private Map<Wire.Step, Double> lifts = Map.of();
    /** Blocks that matter to a wire (it lies in them or on them) and the wires they matter to. */
    private final Map<BlockPos, Set<Integer>> along = new HashMap<>();
    private final Set<Integer> disturbed = new HashSet<>();
    private final Map<Integer, Double> news = new HashMap<>();
    private final DisplayNews screens = new DisplayNews();
    private int nextId = 1;
    private long ticks;

    public static WireNet get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(WireNet::new, WireNet::load), NAME);
    }

    /** Which values on screens players have yet to hear of. */
    DisplayNews screens() {
        return screens;
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                WireNet net = get(level);
                net.tick(level);
                net.screens.send(level);
            }
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.NeighborNotifyEvent e) -> {
            if (e.getLevel() instanceof ServerLevel level) {
                get(level).changed(e.getPos());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> sendAll(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> sendAll(e.getEntity()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> sendAll(e.getEntity()));
    }

    private static void sendAll(net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer sp) {
            WireNet net = get(sp.serverLevel());
            WiringNet.sendWires(sp, true, List.copyOf(net.buses.values()), net.wires.values().stream().map(l -> l.wire)
                    .toList(), List.of());
            Map<Integer, Double> now = new HashMap<>();
            net.wires.forEach((id, l) -> now.put(id, l.value));
            WiringNet.sendValues(sp, now);
        }
    }

    // ------------------------------------------------------------------ building

    public Collection<Wire> wires() {
        return wires.values().stream().map(l -> l.wire).toList();
    }

    public Optional<Wire> into(End to) {
        return wires.values().stream().map(l -> l.wire).filter(w -> w.to().equals(to)).findFirst();
    }

    public double value(int id) {
        Live l = wires.get(id);
        return l == null ? Signal.NONE : l.value;
    }

    /** What stops a wire from being laid, in words for the player; empty when it was laid. */
    public Optional<Component> lay(ServerLevel level, End from, End to, int color, List<BlockPos> via) {
        SignalPorts a = Ports.of(level, from.pos());
        SignalPorts b = Ports.of(level, to.pos());
        SignalPorts.Port out = a == null ? null : a.port(from.port());
        SignalPorts.Port in = b == null ? null : b.port(to.port());
        if (out == null || in == null || !out.output() || in.output()) {
            return Optional.of(Component.translatable("tardis_rb.wire.no_port"));
        }
        if (!in.kind().takes(strand(out))) {
            return Optional.of(Component.translatable("tardis_rb.wire.wrong_kind", in.name(),
                    Component.translatable("logic.kind." + in.kind().getSerializedName()),
                    Component.translatable("logic.kind." + out.kind().getSerializedName())));
        }
        if (into(to).isPresent()) {
            return Optional.of(Component.translatable("tardis_rb.wire.taken", in.name()));
        }
        Optional<WirePath.Laid> way = WirePath.find(level, from.pos(), out, to.pos(), in, via,
                new WirePath.Lanes(loose(0), w -> line(level, w)), buses(), LogicTuning.get().wireReach());
        if (way.isEmpty()) {
            return Optional.of(Component.translatable("tardis_rb.wire.no_way", LogicTuning.get().wireReach()));
        }
        Wire w = new Wire(nextId++, from, to, strand(out), color,
                way.get().lane(), way.get().path(), List.copyOf(via));
        boolean fresh = b.blank(to.port());
        boolean unsaid = a.blank(from.port());
        put(new Live(w));
        b.wired(to.port(), w.kind());
        if (fresh && !unsaid) {
            b.adopt(to.port(), out.name(), w.kind());
        } else if (unsaid && !fresh) {
            a.adopt(from.port(), in.name(), w.kind());
        }
        WiringNet.sendWires(level, List.of(w), List.of());
        setDirty();
        return Optional.empty();
    }

    /** The wires with a way of their own: not the strands in buses, and not wire {@code but}. */
    private List<Wire> loose(int but) {
        return wires.values().stream().map(l -> l.wire).filter(w -> w.runs().isEmpty() && w.id() != but).toList();
    }

    public List<Vec3> line(Level level, Wire w) {
        return line(level, w, lifts);
    }

    /**
     * A loose wire's corners from port to port, or null while one of its machines isn't there. {@code lifts} is where it
     * passes over buses.
     */
    public static List<Vec3> line(Level level, Wire w, Map<Wire.Step, Double> lifts) {
        if (!level.isLoaded(w.from().pos()) || !level.isLoaded(w.to().pos())) {
            return null;
        }
        SignalPorts a = Ports.of(level, w.from().pos());
        SignalPorts b = Ports.of(level, w.to().pos());
        SignalPorts.Port out = a == null ? null : a.port(w.from().port());
        SignalPorts.Port in = b == null ? null : b.port(w.to().port());
        return out == null || in == null ? null
                : WirePath.line(w.path(), w.lane(), w.from().pos(), out, w.to().pos(), in, lifts);
    }

    /** The loose wire a player looks at, given what they clicked behind it. */
    Optional<Wire> aimed(ServerLevel level, Vec3 eye, Vec3 hit) {
        Vec3 end = hit.add(hit.subtract(eye).normalize().scale(0.1));
        Wire best = null;
        double near = Double.MAX_VALUE;
        for (Wire w : loose(0)) {
            List<Vec3> line = w.path().stream().anyMatch(s -> s.cell().closerToCenterThan(hit, 3)) ? line(level, w)
                    : null;
            Vec3 p = line == null ? null : WirePath.meets(line, eye, end);
            if (p != null && p.distanceToSqr(eye) < near) {
                near = p.distanceToSqr(eye);
                best = w;
            }
        }
        return Optional.ofNullable(best);
    }

    /** Takes away every loose wire on one port (a bus is taken off whole); returns how many. */
    public int cut(ServerLevel level, End end) {
        List<Integer> gone = loose(0).stream().filter(w -> w.from().equals(end) || w.to().equals(end)).map(Wire::id)
                .toList();
        gone.forEach(id -> cut(level, id));
        return gone.size();
    }

    public void cut(ServerLevel level, int id) {
        Live l = wires.remove(id);
        if (l == null) {
            return;
        }
        ships = null;
        unmark(id);
        news.remove(id);
        if (level.isLoaded(l.wire.to().pos())) {
            SignalPorts to = Ports.of(level, l.wire.to().pos());
            SignalPorts.Port in = to == null ? null : to.port(l.wire.to().port());
            if (in != null && !in.keeps()) {
                to.write(in.id(), Signal.NONE);
            }
        }
        WiringNet.sendWires(level, List.of(), List.of(id));
        setDirty();
    }

    private void put(Live l) {
        wires.put(l.wire.id(), l);
        ships = null;
        mark(l.wire.id(), l.wire.path());
    }

    private void mark(int id, List<Wire.Step> path) {
        for (Wire.Step s : path) {
            along.computeIfAbsent(s.cell(), k -> new HashSet<>()).add(id);
            along.computeIfAbsent(s.cell().relative(s.face()), k -> new HashSet<>()).add(id);
        }
    }

    private void unmark(int id) {
        along.values().forEach(s -> s.remove(id));
        along.values().removeIf(Set::isEmpty);
    }

    // ------------------------------------------------------------------ buses

    public List<Bus> buses() {
        return List.copyOf(buses.values());
    }

    /** The strands in a bus, by line. Strands from one output share a line. */
    public List<Wire> strands(int bus) {
        return wires.values().stream().map(l -> l.wire).filter(w -> w.lane(bus) >= 0)
                .sorted(java.util.Comparator.comparingInt(w -> w.lane(bus))).toList();
    }

    /** How high the highest bus in a block stands off its surface, or 0. */
    double high(BlockPos cell) {
        return buses.values().stream().filter(b -> b.path().stream().anyMatch(s -> s.cell().equals(cell)))
                .mapToDouble(Bus::height).max().orElse(0);
    }

    /** How many of a bus's lines are used. */
    public int used(int bus) {
        return (int) strands(bus).stream().mapToInt(w -> w.lane(bus)).distinct().count();
    }

    /** One port of a machine, or of anything that machine is joined to. */
    private record Spot(End end, SignalPorts.Port port, boolean blank, boolean line, boolean chosen, int group) {
        String name() {
            return port.name().getString().strip().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** What could be laid: a strand, and which end takes the other's name, if either does. */
    private record Plan(Wire wire, End adopt) {}

    /**
     * Buses that hang together through hubs, and the machines at their ends. What two of them have in common (a row of
     * consoles) makes them one group; strands only run between groups.
     */
    private final class Trunk {
        final ServerLevel level;
        final Map<Integer, Bus> all = new LinkedHashMap<>();
        /** The group at an end of a bus; a hub is in none. */
        final Map<BlockPos, Integer> groups = new HashMap<>();
        final List<Spot> spots = new ArrayList<>();
        /** The most lines wanted of any bus, and what that one holds, if some did not fit. */
        int wanted;
        int room;
        /** The bus this one would take the place of: its strands go with it, so what they held is free. */
        final Bus replaced;

        Trunk(ServerLevel level, Bus from, Bus replaced) {
            this.level = level;
            this.replaced = replaced;
            all.put(from.id(), from);
            java.util.ArrayDeque<Bus> todo = new java.util.ArrayDeque<>(List.of(from));
            Set<BlockPos> hubs = new HashSet<>();
            List<List<BlockPos>> banks = new ArrayList<>();
            while (!todo.isEmpty()) {
                Bus b = todo.poll();
                for (BlockPos end : List.of(b.a(), b.b())) {
                    SignalPorts m = level.isLoaded(end) ? Ports.of(level, end) : null;
                    if (m == null) {
                        continue;
                    }
                    if (!m.hub()) {
                        List<BlockPos> bank = m.bank(end);
                        int g = 0;
                        while (g < banks.size() && java.util.Collections.disjoint(banks.get(g), bank)) {
                            g++;
                        }
                        if (g == banks.size()) {
                            banks.add(bank);
                        }
                        groups.put(end, g);
                    } else if (hubs.add(end)) {
                        for (Bus o : buses.values()) {
                            if ((o.a().equals(end) || o.b().equals(end)) && o != replaced && !all.containsKey(o.id())) {
                                all.put(o.id(), o);
                                todo.add(o);
                            }
                        }
                    }
                }
            }
            for (int g = 0; g < banks.size(); g++) {
                for (BlockPos p : banks.get(g)) {
                    SignalPorts one = level.isLoaded(p) ? Ports.of(level, p) : null;
                    if (one != null) {
                        int group = g;
                        one.ports().forEach(x -> spots.add(new Spot(new End(p, x.id()), x, one.blank(x.id()),
                                x.output() && one.line(x.id()), one.chosen(x.id()), group)));
                    }
                }
            }
        }

        boolean holds(BlockPos machine) {
            return groups.keySet().stream().anyMatch(p -> Ports.of(level, p).bank(p).contains(machine));
        }

        /** The buses from one group to another, or null. */
        private List<Bus> way(int from, int to) {
            Map<BlockPos, List<Bus>> known = new HashMap<>();
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            groups.forEach((p, g) -> {
                if (g == from) {
                    known.put(p, List.of());
                    todo.add(p);
                }
            });
            while (!todo.isEmpty()) {
                BlockPos p = todo.poll();
                for (Bus b : all.values()) {
                    BlockPos q = b.a().equals(p) ? b.b() : b.b().equals(p) ? b.a() : null;
                    if (q != null && !known.containsKey(q)) {
                        List<Bus> l = new ArrayList<>(known.get(p));
                        l.add(b);
                        known.put(q, l);
                        if (groups.getOrDefault(q, -1) == to) {
                            return l;
                        }
                        if (!groups.containsKey(q)) {
                            todo.add(q); // on through a hub, never through a machine
                        }
                    }
                }
            }
            return null;
        }

        /**
         * What the trunk should carry beside the strands it {@code has}. First the {@code pairs} asked for; then an
         * output goes to every free input of its name (one each, in order, when several outputs share the name); what
         * is left goes to blank ports, which take its name. Ports a player joined by hand are only looked at again for
         * a bus that is {@code fresh}.
         */
        List<Plan> plan(List<Wire> has, List<Wire> pairs, Bus fresh) {
            wanted = 0;
            Set<End> taken = new HashSet<>();
            wires.values().stream().map(l -> l.wire).filter(w -> replaced == null || w.lane(replaced.id()) < 0)
                    .filter(w -> w.runs().isEmpty() || w.runs().stream()
                    .noneMatch(r -> all.containsKey(r.bus()) || !buses.containsKey(r.bus()))
                    || has.contains(w)).forEach(w -> taken.add(w.to()));
            List<Wire> sum = new ArrayList<>(has);
            List<Plan> out = new ArrayList<>();
            Set<End> done = new HashSet<>();
            has.forEach(w -> done.add(w.from()));
            for (Wire w : pairs) {
                Spot o = spot(w.from());
                Spot i = spot(w.to());
                if (o != null && i != null && o.port().output() && !i.port().output() && o.group() != i.group()
                        && !taken.contains(i.end()) && i.port().kind().takes(strand(o.port()))) {
                    add(o, i, null, sum, out, taken, done);
                }
            }
            Map<String, Integer> namesakes = new HashMap<>();
            spots.stream().filter(s -> s.port().output() && !s.blank()).forEach(s -> namesakes.merge(s.name(), 1,
                    Integer::sum));
            for (Spot o : spots) {
                if (!o.port().output() || o.blank() || namesakes.get(o.name()) > 1 && done.contains(o.end())) {
                    continue;
                }
                for (Spot i : spots) {
                    if (!i.port().output() && !i.blank() && i.group() != o.group() && i.name().equals(o.name())
                            && !taken.contains(i.end()) && open(o, i, fresh) && i.port().kind().takes(strand(o.port()))) {
                        add(o, i, null, sum, out, taken, done);
                        if (namesakes.get(o.name()) > 1) {
                            break;
                        }
                    }
                }
            }
            // "Throttle" also goes to "Throttle 1" and "Throttle 2" when nothing else is meant for them
            for (Spot i : spots) {
                String name = i.name().replaceFirst(" \\d+$", "");
                if (!i.port().output() && !i.blank() && !taken.contains(i.end()) && !name.equals(i.name())
                        && !namesakes.containsKey(i.name()) && namesakes.getOrDefault(name, 0) == 1) {
                    spots.stream().filter(o -> o.port().output() && !o.blank() && o.name().equals(name)
                            && o.group() != i.group() && open(o, i, fresh) && i.port().kind().takes(strand(o.port()))).findFirst()
                            .ifPresent(o -> add(o, i, null, sum, out, taken, done));
                }
            }
            for (Spot o : spots) {
                if (!o.port().output() || done.contains(o.end())) {
                    continue;
                }
                for (Spot i : spots) {
                    if (i.port().output() || i.group() == o.group() || taken.contains(i.end()) || !open(o, i, fresh)) {
                        continue;
                    }
                    // two blank ports have nothing to say to each other, but a control's line may go to any blank one;
                    // where it goes among named ones is never guessed
                    boolean unsaid = o.blank() && o.line();
                    if (unsaid ? i.blank() && i.port().kind().takes(strand(o.port())) : i.blank() != o.blank()) {
                        add(o, i, unsaid ? null : o.blank() ? o.end() : i.end(), sum, out, taken, done);
                        break;
                    }
                }
            }
            return out;
        }

        Spot spot(End end) {
            return spots.stream().filter(s -> s.end().equals(end)).findFirst().orElse(null);
        }

        /** Whether these two may be joined without being asked to. */
        private boolean open(Spot o, Spot i, Bus fresh) {
            if (!o.chosen() && !i.chosen()) {
                return true;
            }
            List<Bus> way = fresh == null ? null : way(o.group(), i.group());
            return way != null && way.contains(fresh);
        }

        private void add(Spot o, Spot i, End adopt, List<Wire> sum, List<Plan> out, Set<End> taken, Set<End> done) {
            List<Bus> way = way(o.group(), i.group());
            if (way == null) {
                return;
            }
            List<Wire.Run> runs = new ArrayList<>();
            BlockPos at = null;
            boolean fits = true;
            for (int k = 0; k < way.size(); k++) {
                Bus b = way.get(k);
                boolean back;
                if (at != null) {
                    back = b.b().equals(at);
                } else if (way.size() > 1) {
                    Bus n = way.get(1);
                    back = b.a().equals(n.a()) || b.a().equals(n.b());
                } else {
                    back = groups.get(b.b()) == o.group();
                }
                at = back ? b.a() : b.b();
                int lane = -1;
                Set<Integer> lanes = new HashSet<>();
                for (Wire w : sum) {
                    int l = w.lane(b.id());
                    lanes.add(l);
                    if (l >= 0 && w.from().equals(o.end())) {
                        lane = l;
                    }
                }
                if (lane < 0) {
                    lane = 0;
                    while (lanes.contains(lane)) {
                        lane++;
                    }
                }
                if (lane >= b.size()) {
                    fits = false;
                    room = lane + 1 > wanted ? b.size() : room;
                    wanted = Math.max(wanted, lane + 1);
                }
                runs.add(new Wire.Run(b.id(), Math.min(lane, LogicTuning.LINES * 16), back));
            }
            int color = sum.stream().filter(w -> w.from().equals(o.end())).findFirst().map(Wire::color)
                    .orElseGet(() -> color(level, o.end(), i.end(), runs.get(0).lane()));
            Wire w = new Wire(0, o.end(), i.end(), o.blank() ? i.port().kind() : strand(o.port()), color, 0, List.of(),
                    List.of(), runs);
            sum.add(w); // counted even if it doesn't fit, to know how many lines it would take
            taken.add(i.end());
            done.add(o.end());
            if (fits) {
                out.add(new Plan(w, adopt));
            }
        }
    }

    /** The colour of a strand in a bus: its output's own, or else its input's, or else one for its line. */
    private static int color(ServerLevel level, End from, End to, int lane) {
        SignalPorts a = Ports.of(level, from.pos());
        SignalPorts b = Ports.of(level, to.pos());
        int c = a == null ? -1 : a.color(from.port());
        c = c >= 0 || b == null ? c : b.color(to.port());
        return c >= 0 ? c : WireSpoolItem.COLORS[lane % WireSpoolItem.COLORS.length];
    }

    private List<Wire> carried(Trunk t) {
        return wires.values().stream().map(l -> l.wire).filter(w -> w.runs().stream()
                .anyMatch(r -> t.all.containsKey(r.bus()))).toList();
    }

    /** What stops a bus from being laid, in words for the player; empty when it was laid. */
    public Optional<Component> layBus(ServerLevel level, BlockPos a, BlockPos b, int size, List<BlockPos> via) {
        SignalPorts from = Ports.of(level, a);
        SignalPorts to = Ports.of(level, b);
        if (from == null || to == null || from.bank(a).contains(b)) {
            return Optional.of(Component.translatable("tardis_rb.bus.no_machine"));
        }
        Bus old = buses.values().stream().filter(x -> from.bank(a).stream().anyMatch(p -> to.bank(b).stream()
                .anyMatch(q -> x.joins(p, q)))).findFirst().orElse(null);
        // try it out first: nothing changes unless all of it fits
        Bus trial = new Bus(0, a, b, size, List.of(), net.minecraft.core.Direction.UP,
                net.minecraft.core.Direction.UP, List.of());
        Trunk t = new Trunk(level, trial, old);
        // a bus in the place of another carries on with what that one joined
        List<Wire> before = old == null ? List.of() : strands(old.id());
        t.plan(carried(t).stream().filter(w -> old == null || w.lane(old.id()) < 0).toList(), before,
                old == null ? trial : null);
        if (t.wanted > 0) {
            BusItem fits = BusItem.holding(t.wanted);
            return Optional.of(fits == null ? Component.translatable("tardis_rb.bus.too_many", t.wanted, t.room)
                    : Component.translatable("tardis_rb.bus.too_small", t.wanted, t.room, fits.getDescription()));
        }
        Optional<Bus> way = WirePath.findBus(level, a, b, size, via, WirePath.Ground.forBus(loose(0),
                buses.values().stream().filter(x -> x != old).toList()), LogicTuning.get().wireReach());
        if (way.isEmpty()) {
            return Optional.of(Component.translatable("tardis_rb.bus.no_way", LogicTuning.get().wireReach()));
        }
        if (old != null) {
            cutBus(level, old.id());
        }
        Bus w = way.get();
        Bus bus = new Bus(nextId++, a, b, size, w.path(), w.head(), w.tail(), w.via());
        put(bus);
        WiringNet.sendWires(level, List.of(bus), List.of(), List.of());
        lay(level, new Trunk(level, bus, null), before, old == null ? bus : null);
        setDirty();
        return Optional.empty();
    }

    private void put(Bus b) {
        buses.put(b.id(), b);
        ships = null;
        mark(b.id(), b.path());
        lifts = WirePath.lifts(buses.values());
    }

    /** Lays whatever the machines on a bus, and on all it is joined to by hubs, have that now fits together. */
    private void match(ServerLevel level, Bus bus) {
        lay(level, new Trunk(level, bus, null), List.of(), null);
    }

    private void lay(ServerLevel level, Trunk t, List<Wire> pairs, Bus fresh) {
        List<Wire> laid = new ArrayList<>();
        for (Plan p : t.plan(carried(t), pairs, fresh)) {
            Wire n = p.wire();
            if (p.adopt() != null) {
                End other = p.adopt().equals(n.from()) ? n.to() : n.from();
                Ports.of(level, p.adopt().pos()).adopt(p.adopt().port(), Ports.name(level, other), n.kind());
            }
            Wire w = new Wire(nextId++, n.from(), n.to(), n.kind(), n.color(), 0, List.of(), List.of(), n.runs());
            put(new Live(w));
            Ports.of(level, w.to().pos()).wired(w.to().port(), w.kind());
            laid.add(w);
        }
        if (!laid.isEmpty()) {
            WiringNet.sendWires(level, laid, List.of());
            setDirty();
        }
    }

    /** How many lines too few the buses on this machine have for all that fits together, or 0. */
    public int unmatched(ServerLevel level, BlockPos home) {
        SignalPorts machine = Ports.of(level, home);
        int most = 0;
        for (Bus b : on(machine == null ? List.of() : machine.bank(home))) {
            Trunk t = new Trunk(level, b, null);
            t.plan(carried(t), List.of(), null);
            most = Math.max(most, t.wanted - t.room);
        }
        return most;
    }

    /** A port that a line could be joined to over the buses there are: where it is, and whether it is joined already. */
    public record Choice(End end, Component machine, Component name, boolean on, boolean taken) {}

    /** Everything a port on a console could be joined to over the buses on it; what it takes or gives has to fit. */
    public List<Choice> choices(ServerLevel level, End end) {
        Map<End, Choice> all = new LinkedHashMap<>();
        SignalPorts machine = Ports.of(level, end.pos());
        for (Bus b : on(machine == null ? List.of() : machine.bank(end.pos()))) {
            Trunk t = new Trunk(level, b, null);
            Spot me = t.spot(end);
            if (me == null) {
                continue;
            }
            for (Spot s : t.spots) {
                Spot o = me.port().output() ? me : s;
                Spot i = me.port().output() ? s : me;
                if (s.port().output() != me.port().output() && s.group() != me.group()
                        && i.port().kind().takes(strand(o.port()))) {
                    boolean on = joined(o.end(), i.end()) != null;
                    all.put(s.end(), new Choice(s.end(), level.getBlockState(s.end().pos()).getBlock().getName(),
                            s.port().name(), on, !on && into(i.end()).isPresent()));
                }
            }
        }
        return List.copyOf(all.values());
    }

    private Wire joined(End from, End to) {
        return into(to).filter(w -> w.from().equals(from)).orElse(null);
    }

    /**
     * A player picks by hand what a port on a console is joined to: joins it to {@code other} over the buses, or takes
     * that off again. An input that had another line gets this one instead. What stops it, in words; empty when done.
     */
    public Optional<Component> choose(ServerLevel level, End end, End other) {
        SignalPorts here = Ports.of(level, end.pos());
        SignalPorts there = Ports.of(level, other.pos());
        SignalPorts.Port mine = here == null ? null : here.port(end.port());
        SignalPorts.Port its = there == null ? null : there.port(other.port());
        if (mine == null || its == null || choices(level, end).stream().noneMatch(c -> c.end().equals(other))) {
            return Optional.of(Component.translatable("tardis_rb.wire.no_port"));
        }
        End from = mine.output() ? end : other;
        End to = mine.output() ? other : end;
        Wire had = into(to).orElse(null);
        if (had != null && had.runs().isEmpty()) {
            return Optional.of(Component.translatable("tardis_rb.wire.taken", (mine.output() ? its : mine).name()));
        }
        if (had != null && had.from().equals(from)) {
            cut(level, had.id());
            here.choose(end.port(), null);
            there.choose(other.port(), null);
            return Optional.empty();
        }
        Wire pair = new Wire(0, from, to, strand(mine.output() ? mine : its), 0, 0, List.of(), List.of());
        for (Bus b : on(here.bank(end.pos()))) {
            Trunk t = new Trunk(level, b, null);
            if (t.spot(from) == null || t.spot(to) == null) {
                continue;
            }
            t.plan(carried(t).stream().filter(w -> w != had).toList(), List.of(pair), null);
            if (t.wanted > 0) {
                return Optional.of(Component.translatable("tardis_rb.desk.bus_full", t.wanted - t.room));
            }
            if (had != null) {
                cut(level, had.id());
            }
            boolean named = !there.blank(other.port());
            here.choose(end.port(), named ? its.name() : Component.empty());
            there.choose(other.port(), here.blank(end.port()) ? Component.empty() : mine.name());
            lay(level, new Trunk(level, b, null), List.of(pair), null);
            return Optional.empty();
        }
        return Optional.of(Component.translatable("tardis_rb.wire.no_port"));
    }

    /** The ports on a bus, and on all it is joined to by hubs, that nothing is wired to: outputs or inputs. */
    public List<Component> loose(ServerLevel level, Bus bus, boolean outputs) {
        Set<End> used = new HashSet<>();
        wires.values().forEach(l -> {
            used.add(l.wire.from());
            used.add(l.wire.to());
        });
        // blank sockets of panels and screens are only spare, not left out
        return new Trunk(level, bus, null).spots.stream().filter(s -> s.port().output() == outputs
                && !used.contains(s.end()) && (!s.blank() || s.line())).map(s -> s.port().name()).toList();
    }

    private List<Bus> on(List<BlockPos> bank) {
        return buses.values().stream().filter(b -> bank.contains(b.a()) || bank.contains(b.b())).toList();
    }

    /** Takes away every bus on a machine or what it is joined to; returns how many. */
    public int cutBuses(ServerLevel level, BlockPos home) {
        SignalPorts machine = Ports.of(level, home);
        List<Bus> gone = on(machine == null ? List.of(home) : machine.bank(home));
        gone.forEach(b -> cutBus(level, b.id()));
        return gone.size();
    }

    public void cutBus(ServerLevel level, int id) {
        if (buses.remove(id) == null) {
            return;
        }
        Set<Integer> others = new HashSet<>();
        strands(id).forEach(w -> {
            w.runs().forEach(r -> others.add(r.bus()));
            cut(level, w.id());
        });
        ships = null;
        unmark(id);
        lifts = WirePath.lifts(buses.values());
        WiringNet.sendWires(level, List.of(), List.of(id));
        setDirty();
        // what went through a hub to other buses may have another way
        others.stream().map(buses::get).filter(java.util.Objects::nonNull).toList().forEach(b -> match(level, b));
    }

    /** Its machines still stand and are joined to what its strands need; strands that lost their end are cut. */
    private void check(ServerLevel level, Bus b) {
        if (!level.isLoaded(b.a()) || !level.isLoaded(b.b())) {
            return;
        }
        if (Ports.of(level, b.a()) == null || Ports.of(level, b.b()) == null) {
            cutBus(level, b.id());
            return;
        }
        List<Wire> mine = strands(b.id());
        if (!mine.isEmpty()) {
            Trunk t = new Trunk(level, b, null);
            mine.stream().filter(w -> level.isLoaded(w.from().pos()) && level.isLoaded(w.to().pos())
                    && !(t.holds(w.from().pos()) && t.holds(w.to().pos()))).forEach(w -> cut(level, w.id()));
        }
    }

    /**
     * A port got a new name. What a bus joins it to follows, if it had taken the old name; then the buses look again
     * for what fits together.
     */
    public void renamed(ServerLevel level, End end, String old) {
        SignalPorts here = Ports.of(level, end.pos());
        SignalPorts.Port port = here == null ? null : here.port(end.port());
        if (port == null) {
            return;
        }
        for (Live l : new ArrayList<>(wires.values())) {
            Wire w = l.wire;
            if (!w.runs().isEmpty() && (w.from().equals(end) || w.to().equals(end))) {
                End other = w.from().equals(end) ? w.to() : w.from();
                SignalPorts there = level.isLoaded(other.pos()) ? Ports.of(level, other.pos()) : null;
                if (there != null && there.port(other.port()) != null && there.port(other.port()).name().getString()
                        .equalsIgnoreCase(old)) {
                    there.adopt(other.port(), port.name(), w.kind());
                }
            }
        }
        refresh(level, end.pos());
    }

    /** The places where wires leave a machine changed: its own wires, and its buses if {@code bus}, find a new way. */
    public void moved(ServerLevel level, BlockPos home, boolean bus) {
        loose(0).stream().filter(w -> w.from().pos().equals(home) || w.to().pos().equals(home)).map(Wire::id).toList()
                .forEach(id -> route(level, id));
        SignalPorts machine = Ports.of(level, home);
        if (bus && machine != null) {
            on(machine.bank(home)).forEach(b -> routeBus(level, b.id()));
        }
    }

    private void rerouteBus(ServerLevel level, int id) {
        Bus b = buses.get(id);
        if (b != null && !WirePath.stands(level, b.path())) {
            routeBus(level, id);
        }
    }

    private void routeBus(ServerLevel level, int id) {
        Bus b = buses.get(id);
        WirePath.Ground ground = WirePath.Ground.forBus(loose(0), buses.values().stream().filter(x -> x != b).toList());
        int reach = LogicTuning.get().wireReach();
        Optional<Bus> way = WirePath.findBus(level, b.a(), b.b(), b.size(), b.via(), ground, reach);
        if (way.isEmpty() && !b.via().isEmpty()) {
            way = WirePath.findBus(level, b.a(), b.b(), b.size(), List.of(), ground, reach);
        }
        if (way.isEmpty()) {
            cutBus(level, id);
            return;
        }
        unmark(id);
        Bus n = way.get();
        n = new Bus(id, b.a(), b.b(), b.size(), n.path(), n.head(), n.tail(), n.via());
        put(n);
        WiringNet.sendWires(level, List.of(n), List.of(), List.of());
        setDirty();
    }

    // ------------------------------------------------------------------ half-loaded ships

    /** Machines that hang together by wires and buses, worked out again when one is laid or cut. */
    private List<Set<BlockPos>> ships;
    private final Set<BlockPos> resting = new HashSet<>();
    private long looked = -1;
    /** For tests: places that count as not running although their chunk is. */
    public static final Set<BlockPos> ASLEEP = new HashSet<>();

    /**
     * Whether a machine has to wait, because something it is wired to, however far along, isn't running: its chunk is
     * not loaded or too far from anyone. All of it stops in the same tick and goes on in the same tick, so no part ever
     * runs ahead of another.
     */
    public boolean resting(ServerLevel level, BlockPos pos) {
        if (level.getGameTime() != looked) {
            looked = level.getGameTime();
            resting.clear();
            for (Set<BlockPos> ship : ships()) {
                if (ship.stream().anyMatch(p -> !level.shouldTickBlocksAt(p) || ASLEEP.contains(p))) {
                    resting.addAll(ship);
                }
            }
        }
        return resting.contains(pos);
    }

    private List<Set<BlockPos>> ships() {
        if (ships == null) {
            Map<BlockPos, Set<BlockPos>> of = new HashMap<>();
            wires.values().forEach(l -> join(of, l.wire.from().pos(), l.wire.to().pos()));
            buses.values().forEach(b -> join(of, b.a(), b.b()));
            ships = new ArrayList<>();
            Set<Set<BlockPos>> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            of.values().forEach(s -> {
                if (seen.add(s)) {
                    ships.add(s);
                }
            });
        }
        return ships;
    }

    private static void join(Map<BlockPos, Set<BlockPos>> of, BlockPos a, BlockPos b) {
        Set<BlockPos> x = of.computeIfAbsent(a, k -> new HashSet<>(Set.of(k)));
        Set<BlockPos> y = of.computeIfAbsent(b, k -> new HashSet<>(Set.of(k)));
        if (x != y) {
            Set<BlockPos> big = x.size() >= y.size() ? x : y;
            Set<BlockPos> small = big == x ? y : x;
            big.addAll(small);
            small.forEach(p -> of.put(p, big));
        }
    }

    // ------------------------------------------------------------------ running

    private void changed(BlockPos pos) {
        Set<Integer> near = along.get(pos);
        if (near != null) {
            disturbed.addAll(near);
        }
    }

    private void tick(ServerLevel level) {
        if (wires.isEmpty()) {
            return;
        }
        ticks++;
        if (!disturbed.isEmpty()) {
            List<Integer> check = new ArrayList<>(disturbed);
            disturbed.clear();
            check.forEach(id -> {
                reroute(level, id);
                rerouteBus(level, id);
            });
        }
        for (Bus b : buses()) {
            if ((ticks + b.id()) % CHECK == 0) {
                check(level, b);
            }
        }
        // every wire reads before any writes, so what a splitter passes on never depends on which wire was laid first
        for (Live l : new ArrayList<>(wires.values())) {
            read(level, l);
        }
        for (Live l : new ArrayList<>(wires.values())) {
            write(level, l);
        }
        if (ticks % 2 == 0 && !news.isEmpty()) {
            WiringNet.sendValues(level, news);
            news.clear();
        }
    }

    private void read(ServerLevel level, Live l) {
        Wire w = l.wire;
        l.ready = false;
        if (resting(level, w.from().pos()) || !level.isLoaded(w.from().pos()) || !level.isLoaded(w.to().pos())) {
            return;
        }
        SignalPorts from = Ports.of(level, w.from().pos());
        if ((ticks + w.id()) % CHECK == 0 || from == null) {
            if (!check(level, l)) {
                return;
            }
            w = l.wire;
        }
        l.next = w.kind().clean(from.read(w.from().port()));
        l.ready = !l.told || !Signal.same(l.next, l.value);
    }

    private void write(ServerLevel level, Live l) {
        if (!l.ready || wires.get(l.wire.id()) != l) {
            return;
        }
        Wire w = l.wire;
        double v = l.next;
        SignalPorts to = Ports.of(level, w.to().pos());
        SignalPorts.Port in = to == null ? null : to.port(w.to().port());
        if (in != null) {
            to.write(w.to().port(), w.kind().convert(v, in.kind()));
            l.value = v;
            l.told = true;
            news.put(w.id(), v);
        }
    }

    /** Both ends still there and the strand still fits them; follows its output if that changed kind. False: cut. */
    private boolean check(ServerLevel level, Live l) {
        Wire w = l.wire;
        SignalPorts from = Ports.of(level, w.from().pos());
        SignalPorts to = Ports.of(level, w.to().pos());
        SignalPorts.Port out = from == null ? null : from.port(w.from().port());
        SignalPorts.Port in = to == null ? null : to.port(w.to().port());
        if (out == null || in == null || !out.output() || in.output() || !in.kind().takes(strand(out))) {
            cut(level, w.id());
            return false;
        }
        int color = w.runs().isEmpty() ? w.color() : color(level, w.from(), w.to(), w.runs().get(0).lane());
        if (color != w.color()) {
            l.wire = w = new Wire(w.id(), w.from(), w.to(), w.kind(), color, w.lane(), w.path(), w.via(), w.runs());
            WiringNet.sendWires(level, List.of(w), List.of());
            setDirty();
        }
        if (strand(out) != w.kind()) {
            l.wire = w.of(strand(out));
            l.told = false;
            to.wired(w.to().port(), l.wire.kind());
            WiringNet.sendWires(level, List.of(l.wire), List.of());
            setDirty();
        }
        return true;
    }

    /** What a strand from this output is: a socket that takes anything gives numbers until it knows better. */
    static Signal strand(SignalPorts.Port out) {
        return out.kind() == Signal.ANY ? Signal.NUMBER : out.kind();
    }

    /** A machine's ports changed: its wires follow at once, or fall off if they no longer fit. */
    public void refresh(ServerLevel level, BlockPos pos) {
        for (Live l : new ArrayList<>(wires.values())) {
            if ((l.wire.from().pos().equals(pos) || l.wire.to().pos().equals(pos))
                    && level.isLoaded(l.wire.from().pos()) && level.isLoaded(l.wire.to().pos())) {
                check(level, l);
            }
        }
        for (Bus b : buses()) {
            if (level.isLoaded(b.a()) && level.isLoaded(b.b())) {
                SignalPorts x = Ports.of(level, b.a());
                SignalPorts y = Ports.of(level, b.b());
                if (x == null || y == null || x.bank(b.a()).contains(pos) || y.bank(b.b()).contains(pos)) {
                    check(level, b);
                    if (buses.containsKey(b.id())) {
                        match(level, b);
                    }
                }
            }
        }
    }

    private void reroute(ServerLevel level, int id) {
        Live l = wires.get(id);
        if (l != null && !WirePath.stands(level, l.wire.path())) {
            route(level, id);
        }
    }

    private void route(ServerLevel level, int id) {
        Live l = wires.get(id);
        Wire w = l.wire;
        SignalPorts a = Ports.of(level, w.from().pos());
        SignalPorts b = Ports.of(level, w.to().pos());
        SignalPorts.Port out = a == null ? null : a.port(w.from().port());
        SignalPorts.Port in = b == null ? null : b.port(w.to().port());
        Optional<WirePath.Laid> way = Optional.empty();
        List<BlockPos> via = w.via();
        if (out != null && in != null) {
            WirePath.Lanes others = new WirePath.Lanes(loose(id), x -> line(level, x));
            way = WirePath.find(level, w.from().pos(), out, w.to().pos(), in, via, others, buses(),
                    LogicTuning.get().wireReach());
            if (way.isEmpty() && !via.isEmpty()) {
                via = List.of();
                way = WirePath.find(level, w.from().pos(), out, w.to().pos(), in, via, others, buses(),
                        LogicTuning.get().wireReach());
            }
        }
        if (way.isEmpty()) {
            cut(level, id);
            return;
        }
        unmark(id);
        l.wire = new Wire(id, w.from(), w.to(), w.kind(), w.color(), way.get().lane(), way.get().path(), via);
        put(l);
        WiringNet.sendWires(level, List.of(l.wire), List.of());
        setDirty();
    }

    // ------------------------------------------------------------------ saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", VERSION);
        tag.putInt("next", nextId);
        Codec<List<Wire>> list = Wire.CODEC.listOf();
        tag.put("wires", list.encodeStart(NbtOps.INSTANCE, new ArrayList<>(wires())).getOrThrow());
        tag.put("buses", Bus.CODEC.listOf().encodeStart(NbtOps.INSTANCE, buses()).getOrThrow());
        return tag;
    }

    private static WireNet load(CompoundTag tag, HolderLookup.Provider registries) {
        WireNet net = new WireNet();
        net.nextId = tag.getInt("next");
        Wire.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("wires"))
                .resultOrPartial(e -> TardisRB.LOG.error("[wiring] {}", e))
                .ifPresent(l -> l.forEach(w -> net.put(new Live(w))));
        if (tag.contains("buses")) {
            Bus.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("buses"))
                    .resultOrPartial(e -> TardisRB.LOG.error("[wiring] {}", e)).ifPresent(l -> l.forEach(net::put));
        }
        return net;
    }
}
