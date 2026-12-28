package com.porcupinestudios.ringbearer.api.logic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * What is built on a breadboard: parts, the wires between them, and the panel's own sockets (terminals) on its left
 * (inputs) and right (outputs). It never changes; every edit gives a new circuit, so undo is only keeping the old one.
 * Values are not here: they belong to the {@link Board} that runs the circuit.
 *
 * <p>Wire ends name a part by its id (from 1) or a terminal as {@code -1 - index}.
 */
public record Circuit(List<Part> parts, List<Wire> wires, List<Terminal> inputs, List<Terminal> outputs,
        List<Frame> frames, Customs customs) {
    public static final int VERSION = 1;
    public static final int LABEL = 32;
    public static final int FRAMES = 64;
    /** How far from the middle a part may be put; a panel's own size is smaller. */
    private static final int FAR = 512;

    public static final Codec<Circuit> CODEC = RecordCodecBuilder.<Circuit>create(i -> i.group(
            Codec.INT.optionalFieldOf("dataVersion", VERSION).forGetter(c -> VERSION),
            Part.CODEC.listOf(0, 1024).optionalFieldOf("parts", List.of()).forGetter(Circuit::parts),
            Wire.CODEC.listOf(0, 8192).optionalFieldOf("wires", List.of()).forGetter(Circuit::wires),
            Terminal.CODEC.listOf(0, 64).optionalFieldOf("inputs", List.of()).forGetter(Circuit::inputs),
            Terminal.CODEC.listOf(0, 64).optionalFieldOf("outputs", List.of()).forGetter(Circuit::outputs),
            Frame.CODEC.listOf(0, FRAMES).optionalFieldOf("frames", List.of()).forGetter(Circuit::frames),
            Customs.CODEC.optionalFieldOf("nodes", Customs.NONE).forGetter(Circuit::customs))
            .apply(i, (v, p, w, in, out, f, n) -> new Circuit(p, w, in, out, f, n)));

    /**
     * A part on the board: where it sits (in holes), its settings, what its unwired sockets read, and the name the
     * player gave it (a memory's name is its variable name). A custom node's {@code own} type comes from the circuit it is
     * in, which sees to it.
     */
    public record Part(int id, ResourceLocation kind, int x, int y, double[] settings, double[] rests, String label,
            PartType own) {
        private static final Codec<double[]> NUMBERS = Codec.STRING.listOf(0, 64).xmap(l -> l.stream()
                .mapToDouble(Part::read).toArray(), a -> Arrays.stream(a).mapToObj(Double::toString).toList());
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 1 << 20).fieldOf("id").forGetter(Part::id),
                ResourceLocation.CODEC.fieldOf("type").forGetter(Part::kind),
                Codec.intRange(-FAR, FAR).fieldOf("x").forGetter(Part::x),
                Codec.intRange(-FAR, FAR).fieldOf("y").forGetter(Part::y),
                NUMBERS.optionalFieldOf("settings", new double[0]).forGetter(Part::settings),
                NUMBERS.optionalFieldOf("rests", new double[0]).forGetter(Part::rests),
                Codec.string(0, LABEL).optionalFieldOf("label", "").forGetter(Part::label)).apply(i, Part::new));

        private static double read(String s) {
            try {
                return Double.parseDouble(s);
            } catch (NumberFormatException e) {
                return Signal.NONE;
            }
        }

        public Part(int id, ResourceLocation kind, int x, int y, double[] settings, double[] rests, String label) {
            this(id, kind, x, y, settings, rests, label, null);
        }

        public static Part fresh(int id, PartType type, int x, int y) {
            return new Part(id, type.id(), x, y, type.freshSettings(), new double[0], "",
                    Customs.custom(type.id()) ? type : null).tidy();
        }

        public PartType type() {
            return own != null ? own : PartTypes.get(kind);
        }

        public List<PartType.Socket> ins() {
            return type().inputs(settings);
        }

        public List<PartType.Socket> outs() {
            return type().outputs(settings);
        }

        /** Holes the part covers: a title row, one for what it does, then a row per socket. */
        public int height() {
            return BoardRoutes.FACE + Math.max(1, Math.max(ins().size(), outs().size()));
        }

        public Part at(int nx, int ny) {
            return new Part(id, kind, nx, ny, settings, rests, label, own);
        }

        /** Whether two parts cover any hole both. */
        public boolean overlaps(Part o) {
            return x < o.x + BoardRoutes.PART_WIDTH && o.x < x + BoardRoutes.PART_WIDTH && y < o.y + o.height()
                    && o.y < y + height();
        }

        Part of(ResourceLocation k, PartType t) {
            return new Part(id, k, x, y, settings, rests, label, t);
        }

        /** Without the socket {@code i}, whose value the player may have set. */
        private Part lessRest(int i) {
            double[] r = new double[Math.max(0, rests.length - 1)];
            for (int k = 0; k < r.length; k++) {
                r[k] = rests[k < i ? k : k + 1];
            }
            return new Part(id, kind, x, y, settings, r, label, own);
        }

        public Part named(String name) {
            return new Part(id, kind, x, y, settings, rests, name, own);
        }

        public Part withId(int n) {
            return new Part(n, kind, x, y, settings, rests, label, own);
        }

        public Part set(int setting, double v) {
            double[] s = settings.clone();
            s[setting] = v;
            return new Part(id, kind, x, y, s, rests, label, own).tidy();
        }

        /** Changes what a socket reads while nothing is wired to it. */
        public Part rest(int socket, double v) {
            double[] r = rests.clone();
            r[socket] = v;
            return new Part(id, kind, x, y, settings, r, label, own).tidy();
        }

        /** Settings and rests made to fit the type: missing ones filled in, others kept within bounds. */
        Part tidy() {
            List<PartType.Setting> want = type().settings();
            double[] s = new double[want.size()];
            for (int i = 0; i < s.length; i++) {
                s[i] = want.get(i).clean(i < settings.length ? settings[i] : want.get(i).start());
            }
            List<PartType.Socket> in = type().inputs(s);
            double[] r = new double[in.size()];
            for (int i = 0; i < r.length; i++) {
                r[i] = in.get(i).kind().clean(i < rests.length ? rests[i] : in.get(i).rest());
            }
            return new Part(id, kind, x, y, s, r, label, own);
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Part p && p.id == id && p.kind.equals(kind) && p.x == x && p.y == y
                    && Arrays.equals(p.settings, settings) && Arrays.equals(p.rests, rests) && p.label.equals(label);
        }

        @Override
        public int hashCode() {
            return id * 31 + kind.hashCode();
        }
    }

    /** A jumper wire from an output hole to an input hole. An input takes one wire; an output feeds any number. */
    public record Wire(int from, int out, int to, int in, int color) {
        static final Codec<Wire> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("from").forGetter(Wire::from), Codec.intRange(0, 63).fieldOf("out").forGetter(Wire::out),
                Codec.INT.fieldOf("to").forGetter(Wire::to), Codec.intRange(0, 63).fieldOf("in").forGetter(Wire::in),
                Codec.intRange(0, 15).optionalFieldOf("color", 0).forGetter(Wire::color)).apply(i, Wire::new));

        public Wire painted(int c) {
            return new Wire(from, out, to, in, c);
        }
    }

    /**
     * One of the panel's own sockets: a wire from the world arrives (input) or leaves (output) here. An input that
     * {@code keeps} holds its last value when its wire is cut; any other goes to no signal at once.
     */
    public record Terminal(String name, Signal kind, int color, boolean keeps) {
        static final Codec<Terminal> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.string(0, LABEL).optionalFieldOf("name", "").forGetter(Terminal::name),
                Signal.CODEC.optionalFieldOf("kind", Signal.LEVEL).forGetter(Terminal::kind),
                Codec.intRange(0, 15).optionalFieldOf("color", 0).forGetter(Terminal::color),
                Codec.BOOL.optionalFieldOf("keeps", false).forGetter(Terminal::keeps)).apply(i, Terminal::new));

        public Terminal(String name, Signal kind, int color) {
            this(name, kind, color, false);
        }

        public Terminal named(String n) {
            return new Terminal(n, kind, color, keeps);
        }

        public Terminal of(Signal k) {
            return new Terminal(name, k, color, keeps);
        }

        public Terminal painted(int c) {
            return new Terminal(name, kind, c, keeps);
        }

        public Terminal keeping(boolean k) {
            return new Terminal(name, kind, color, k);
        }
    }

    /** A coloured box with a title, drawn behind the parts to say what they are for. It does nothing else. */
    public record Frame(int x, int y, int w, int h, String title, int color) {
        static final Codec<Frame> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(-FAR, FAR).fieldOf("x").forGetter(Frame::x),
                Codec.intRange(-FAR, FAR).fieldOf("y").forGetter(Frame::y),
                Codec.intRange(1, FAR).fieldOf("w").forGetter(Frame::w),
                Codec.intRange(1, FAR).fieldOf("h").forGetter(Frame::h),
                Codec.string(0, LABEL).optionalFieldOf("title", "").forGetter(Frame::title),
                Codec.intRange(0, 15).optionalFieldOf("color", 0).forGetter(Frame::color)).apply(i, Frame::new));

        /** Whether a part lies wholly inside, so that it moves along with the frame. */
        public boolean holds(Part p) {
            return p.x >= x && p.y >= y && p.x + BoardRoutes.PART_WIDTH <= x + w && p.y + p.height() <= y + h;
        }

        public Frame at(int nx, int ny) {
            return new Frame(nx, ny, w, h, title, color);
        }

        public Frame sized(int nw, int nh) {
            return new Frame(x, y, nw, nh, title, color);
        }

        public Frame named(String t) {
            return new Frame(x, y, w, h, t, color);
        }

        public Frame painted(int c) {
            return new Frame(x, y, w, h, title, c);
        }
    }

    public Circuit(List<Part> parts, List<Wire> wires, List<Terminal> inputs, List<Terminal> outputs) {
        this(parts, wires, inputs, outputs, List.of());
    }

    public Circuit(List<Part> parts, List<Wire> wires, List<Terminal> inputs, List<Terminal> outputs,
            List<Frame> frames) {
        this(parts, wires, inputs, outputs, frames, Customs.NONE);
    }

    public Circuit {
        parts = linked(parts, customs);
        wires = List.copyOf(wires);
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        frames = List.copyOf(frames);
    }

    /** The parts with every custom node's type as {@code customs} has it now. */
    private static List<Part> linked(List<Part> parts, Customs customs) {
        List<Part> l = null;
        for (int i = 0; i < parts.size(); i++) {
            Part p = parts.get(i);
            PartType t = Customs.custom(p.kind) ? customs.type(p.kind) : null;
            if (t != p.own) {
                l = l == null ? new ArrayList<>(parts) : l;
                l.set(i, t == null ? p.of(p.kind, null) : p.of(p.kind, t).tidy());
            }
        }
        return List.copyOf(l == null ? parts : l);
    }

    private Circuit built(List<Part> p, List<Wire> w) {
        return new Circuit(p, w, inputs, outputs, frames, customs);
    }

    public static Circuit empty(int ins, int outs) {
        return new Circuit(List.of(), List.of(), List.of(), List.of()).fit(ins, outs);
    }

    // ------------------------------------------------------------------ reading

    public Optional<Part> part(int id) {
        for (Part p : parts) {
            if (p.id == id) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    /** The wire on an input hole, if any. */
    public Optional<Wire> into(int to, int in) {
        for (Wire w : wires) {
            if (w.to == to && w.in == in) {
                return Optional.of(w);
            }
        }
        return Optional.empty();
    }

    public int nextId() {
        int n = 0;
        for (Part p : parts) {
            n = Math.max(n, p.id);
        }
        return n + 1;
    }

    /**
     * What the panel has to hold: the sum of its parts' sizes in the tuning file. A custom node is as big as all that is
     * inside it, so packing nodes away never makes a panel hold more.
     */
    public int cost() {
        int n = 0;
        for (Part p : parts) {
            n = Math.min(Customs.HUGE, n + p.type().cost());
        }
        return n;
    }

    /** What an output hole carries. Parts that pass a signal on (Switch, Splitter, Memory) carry what they are given. */
    public Signal kindOut(int from, int out) {
        return kindOut(from, out, new HashSet<>()).orElse(Signal.NUMBER);
    }

    private Optional<Signal> kindOut(int from, int out, Set<Integer> seen) {
        if (from < 0) {
            int i = -1 - from;
            return i < inputs.size() && out == 0 ? Optional.of(inputs.get(i).kind) : Optional.empty();
        }
        Part p = part(from).orElse(null);
        if (p == null || out >= p.outs().size()) {
            return Optional.empty();
        }
        Signal k = p.outs().get(out).kind();
        if (k != Signal.ANY) {
            return Optional.of(k);
        }
        if (!seen.add(from)) {
            return Optional.empty(); // round a loop: whatever else feeds it decides
        }
        for (int i = 0; i < p.type().settings().size(); i++) {
            if (p.type().settings().get(i).style() == PartType.Style.MEMORY) {
                return kindOut((int) p.settings[i], 0, seen);
            }
        }
        Optional<Signal> all = Optional.empty();
        List<PartType.Socket> in = p.ins();
        for (int i = 0; i < in.size(); i++) {
            Wire w = in.get(i).kind() == Signal.ANY ? into(from, i).orElse(null) : null;
            Optional<Signal> one = w == null ? Optional.empty() : kindOut(w.from, w.out, seen);
            if (one.isPresent()) {
                if (all.isPresent() && all.get() != one.get()) {
                    seen.remove(from);
                    return Optional.of(Signal.NUMBER);
                }
                all = one;
            }
        }
        seen.remove(from);
        return all;
    }

    /** What an input hole takes, or null if there is no such hole. */
    public Signal kindIn(int to, int in) {
        if (to < 0) {
            int i = -1 - to;
            return i < outputs.size() && in == 0 ? outputs.get(i).kind : null;
        }
        Part p = part(to).orElse(null);
        return p == null || in >= p.ins().size() ? null : p.ins().get(in).kind();
    }

    private boolean hasOut(int from, int out) {
        return from < 0 ? -1 - from < inputs.size() && out == 0
                : part(from).filter(p -> out < p.outs().size()).isPresent();
    }

    /** Whether a wire may join these holes: both exist, the strand fits, and nothing downstream stops fitting. */
    public boolean canJoin(int from, int out, int to, int in) {
        Signal want = kindIn(to, in);
        if (want == null || !hasOut(from, out) || !want.takes(kindOut(from, out))) {
            return false;
        }
        Circuit c = joined(from, out, to, in, 0);
        return c.fits().wires.size() == c.wires.size();
    }

    // ------------------------------------------------------------------ editing

    public Circuit with(Part p) {
        List<Part> l = new ArrayList<>(parts);
        l.removeIf(q -> q.id == p.id);
        l.add(p.tidy());
        return built(l, wires).fits();
    }

    public Circuit change(int id, UnaryOperator<Part> f) {
        return part(id).map(p -> {
            List<Part> l = new ArrayList<>(parts);
            l.replaceAll(q -> q.id == id ? f.apply(q) : q);
            return built(l, wires).fits();
        }).orElse(this);
    }

    public Circuit without(Set<Integer> ids) {
        return built(parts.stream().filter(p -> !ids.contains(p.id)).toList(),
                wires.stream().filter(w -> !ids.contains(w.from) && !ids.contains(w.to)).toList()).fits();
    }

    /** Joins two holes; a wire already on the input is taken out first. */
    public Circuit joined(int from, int out, int to, int in, int color) {
        List<Wire> l = new ArrayList<>(wires);
        l.removeIf(w -> w.to == to && w.in == in);
        l.add(new Wire(from, out, to, in, color));
        return built(parts, l);
    }

    public Circuit cut(Wire wire) {
        return built(parts, wires.stream().filter(w -> !w.equals(wire)).toList()).fits();
    }

    public Circuit repaint(Wire wire, int color) {
        return built(parts, wires.stream().map(w -> w.equals(wire) ? w.painted(color) : w).toList());
    }

    public Circuit terminal(boolean output, int i, Terminal t) {
        List<Terminal> l = new ArrayList<>(output ? outputs : inputs);
        l.set(i, t);
        return new Circuit(parts, wires, output ? inputs : l, output ? l : outputs, frames, customs)
                .fits();
    }

    /** Copies another circuit's parts in beside this one's, with new ids; only wires between them come along. */
    public Circuit pasted(List<Part> add, List<Wire> between, int dx, int dy, List<Integer> newIds) {
        return put(add, between, dx, dy, false, newIds).fits();
    }

    /**
     * The same, but wires that don't fit yet stay: more may be coming that makes them. With {@code same}, parts keep their
     * ids where those are free.
     */
    private Circuit put(List<Part> add, List<Wire> between, int dx, int dy, boolean same, List<Integer> newIds) {
        java.util.Map<Integer, Integer> ids = new java.util.HashMap<>();
        int id = nextId();
        List<Part> l = new ArrayList<>(parts);
        for (Part p : add) {
            id = same ? Math.max(id, p.id + 1) : id;
        }
        for (Part p : add) {
            ids.put(p.id, same && part(p.id).isEmpty() ? p.id : id++);
        }
        for (Part p : add) {
            Part q = p.withId(ids.get(p.id)).at(p.x + dx, p.y + dy);
            for (int i = 0; i < p.type().settings().size(); i++) {
                if (p.type().settings().get(i).style() == PartType.Style.MEMORY && ids.containsKey((int) p.settings[i])) {
                    q = q.set(i, ids.get((int) p.settings[i]));
                }
            }
            l.add(q);
            newIds.add(q.id);
        }
        List<Wire> w = new ArrayList<>(wires);
        for (Wire x : between) {
            if (ids.containsKey(x.from) && ids.containsKey(x.to)) {
                w.add(new Wire(ids.get(x.from), x.out, ids.get(x.to), x.in, x.color));
            }
        }
        return built(l, w);
    }

    /** The parts in one of the frames and the wires between them, on their own: to be saved and put down elsewhere. */
    public Circuit group(int frame) {
        Frame f = frames.get(frame);
        List<Part> in = parts.stream().filter(f::holds).toList();
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        in.forEach(p -> ids.add(p.id));
        return new Circuit(in.stream().map(p -> {
            Part q = p.at(p.x - f.x, p.y - f.y);
            for (int i = 0; i < p.type().settings().size(); i++) {
                if (p.type().settings().get(i).style() == PartType.Style.MEMORY && !ids.contains((int) p.settings[i])) {
                    q = q.set(i, 0); // on another board that number would be some other memory
                }
            }
            return q;
        }).toList(), wires.stream()
                .filter(w -> ids.contains(w.from) && ids.contains(w.to)).toList(), List.of(), List.of(),
                List.of(f.at(0, 0)), customs.only(in));
    }

    public Circuit framed(List<Frame> f) {
        return new Circuit(parts, wires, inputs, outputs, f, customs);
    }

    /** The first empty input (or output) of a part that would take a wire from this hole, or -1. */
    public int free(int id, int node, int index, boolean fromOutput) {
        Part p = part(id).orElse(null);
        if (p == null || node == id) {
            return -1;
        }
        int n = fromOutput ? p.ins().size() : p.outs().size();
        for (int i = 0; i < n; i++) {
            if (fromOutput ? into(id, i).isEmpty() && canJoin(node, index, id, i) : canJoin(id, i, node, index)) {
                return i;
            }
        }
        return -1;
    }

    /** Puts a part into the middle of a wire: what the wire carried goes through it. Empty if it doesn't fit there. */
    public Optional<Circuit> inserted(int id, Wire wire) {
        Circuit c = cut(wire);
        int in = wire.from == id || wire.to == id ? -1 : c.free(id, wire.from, wire.out, true);
        if (in < 0) {
            return Optional.empty();
        }
        c = c.joined(wire.from, wire.out, id, in, wire.color);
        int out = c.free(id, wire.to, wire.in, false);
        return out < 0 ? Optional.empty() : Optional.of(c.joined(id, out, wire.to, wire.in, wire.color));
    }

    /** Takes parts out, and joins what came into each straight to where it went, as far as it fits. */
    public Circuit bypassed(Set<Integer> ids) {
        Circuit c = this;
        for (int id : ids) {
            Circuit had = c;
            c = c.without(Set.of(id));
            for (Wire out : had.wires) {
                if (out.from != id || out.to == id) {
                    continue;
                }
                for (Wire in : had.wires) {
                    if (in.to == id && in.from != id && c.canJoin(in.from, in.out, out.to, out.in)) {
                        c = c.joined(in.from, in.out, out.to, out.in, out.color);
                        break;
                    }
                }
            }
        }
        return c;
    }

    /** Makes a part another kind in the same place, with its name and every wire that still fits. */
    public Circuit swapped(int id, PartType type) {
        return part(id).map(p -> {
            double[] s = type.freshSettings();
            int now = p.type().grows();
            int then = type.grows();
            if (then >= 0) {
                s[then] = now >= 0 ? p.settings[now] : Math.max(p.ins().size(), p.outs().size());
            }
            return change(id, q -> new Part(id, type.id(), p.x, p.y, s, new double[0], p.label,
                    Customs.custom(type.id()) ? type : null).tidy());
        }).orElse(this);
    }

    // ------------------------------------------------------------------ custom nodes

    /** The same circuit with these definitions of custom nodes; parts whose node is not among them have no type. */
    public Circuit carrying(Customs c) {
        return new Circuit(parts, wires, inputs, outputs, frames, c);
    }

    /** With another set of custom nodes brought in beside its own ({@link Customs#and}). */
    public Circuit knowing(Customs more) {
        Customs c = customs.and(more).customs();
        return c == customs ? this : carrying(c).fits();
    }

    /** Without the definitions that nothing on it uses any more. */
    public Circuit pruned() {
        Customs c = customs.only(parts);
        return c == customs ? this : carrying(c);
    }

    /** Whether two are the same but for what they carry along. */
    boolean alike(Circuit o) {
        return parts.equals(o.parts) && wires.equals(o.wires) && inputs.equals(o.inputs) && outputs.equals(o.outputs)
                && frames.equals(o.frames);
    }

    /** A number that is the same for alike circuits in every run of the game. */
    int shape() {
        int n = java.util.Objects.hash(wires, parts.size(), inputs.size(), outputs.size(), frames.size());
        for (Part p : parts) {
            n = n * 31 + p.hashCode() * 17 + p.x * 7 + p.y + Arrays.hashCode(p.settings) + Arrays.hashCode(p.rests)
                    + p.label.hashCode();
        }
        return n;
    }

    Circuit rekinded(java.util.Map<ResourceLocation, ResourceLocation> names) {
        return new Circuit(parts.stream().map(p -> names.containsKey(p.kind) ? p.of(names.get(p.kind), null) : p).toList(),
                wires, inputs, outputs, frames, Customs.NONE);
    }

    /** Ready for a part of this type to be put on it: a custom node's definition is brought in, any other needs nothing. */
    public Circuit knowing(PartType type) {
        return type.custom() == null ? this : knowing(holding(Customs.of(List.of(type.custom())).and(type.custom().inside()
                .customs).customs(), type.id()).customs);
    }

    /**
     * This circuit, an older one, put back in place of {@code now}. Definitions that differ count as changed once more, so
     * that they are the newer ones wherever the two meet.
     */
    public Circuit over(Circuit now) {
        return carrying(customs.map(c -> {
            Customs.Custom n = now.customs.get(c.kind());
            return n == null ? c : n.same(c) ? n : new Customs.Custom(c.kind(), c.name(), c.color(), Math.max(n.rev(),
                    c.rev()) + 1, c.inside());
        }));
    }

    /** Moves custom nodes that grew over another part to the nearest place that is free, as far as there is one. */
    public Circuit settled(int width, int height) {
        Circuit c = this;
        for (Part p : parts) {
            Circuit now = c;
            if (Customs.custom(p.kind) && parts.stream().anyMatch(q -> q.id != p.id && now.part(q.id).orElseThrow()
                    .overlaps(p))) {
                Circuit rest = now.built(now.parts.stream().filter(q -> q.id != p.id).toList(), List.of());
                Part to = rest.nearest(p, width, height).orElse(p);
                c = now.change(p.id, q -> q.at(to.x, to.y));
            }
        }
        return c;
    }

    /** Copies another circuit in beside this one, its custom nodes included. */
    public Circuit pasted(Circuit add, int dx, int dy, List<Integer> newIds) {
        Customs.Merged m = customs.and(add.customs);
        List<Part> l = add.parts.stream().map(p -> Customs.custom(p.kind) ? p.of(m.kind(p.kind), m.customs().type(m.kind(
                p.kind))) : p).toList();
        return carrying(m.customs()).pasted(l, add.wires, dx, dy, newIds);
    }

    /** Takes a terminal away; those after it move up, with their wires. */
    public Circuit withoutTerminal(boolean output, int i) {
        List<Terminal> l = new ArrayList<>(output ? outputs : inputs);
        l.remove(i);
        List<Wire> w = new ArrayList<>();
        for (Wire x : wires) {
            int t = -1 - (output ? x.to : x.from);
            if (t < i) {
                w.add(x);
            } else if (t > i) {
                w.add(output ? new Wire(x.from, x.out, x.to + 1, x.in, x.color)
                        : new Wire(x.from + 1, x.out, x.to, x.in, x.color));
            }
        }
        return new Circuit(parts, w, output ? inputs : l, output ? l : outputs, frames, customs).fits();
    }

    public Circuit withTerminal(boolean output, Terminal t) {
        List<Terminal> l = new ArrayList<>(output ? outputs : inputs);
        l.add(t);
        return new Circuit(parts, wires, output ? inputs : l, output ? l : outputs, frames, customs);
    }

    /** The wires on every copy of a node that lost a socket (-1: none of that side), moved up to where theirs went. */
    private Circuit shifted(ResourceLocation kind, int in, int out) {
        if (in < 0 && out < 0) {
            return this;
        }
        Set<Integer> ids = new HashSet<>();
        parts.stream().filter(p -> p.kind.equals(kind)).forEach(p -> ids.add(p.id));
        List<Wire> l = new ArrayList<>();
        for (Wire w : wires) {
            boolean a = in >= 0 && ids.contains(w.to);
            boolean b = out >= 0 && ids.contains(w.from);
            if (!(a && w.in == in || b && w.out == out)) {
                l.add(new Wire(w.from, b && w.out > out ? w.out - 1 : w.out, w.to, a && w.in > in ? w.in - 1 : w.in,
                        w.color));
            }
        }
        return new Circuit(parts.stream().map(p -> in >= 0 && ids.contains(p.id) ? p.lessRest(in) : p).toList(), l, inputs,
                outputs, frames, Customs.NONE);
    }

    /**
     * Puts a changed custom node in the place of the old one, for every copy on this circuit and in the other custom nodes
     * here. {@code in} and {@code out} are the socket it lost, or -1. What its inside newly uses comes along.
     */
    public Circuit redefined(Customs.Custom next, int in, int out) {
        Customs.Merged m = customs.and(next.inside().customs);
        if (!m.renamed().isEmpty()) {
            return redefined(new Customs.Custom(next.kind(), next.name(), next.color(), next.rev(), next.inside().rekinded(
                    m.renamed()).carrying(m.customs())), in, out);
        }
        Customs all = m.customs().map(c -> c.kind().equals(next.kind()) ? next
                : new Customs.Custom(c.kind(), c.name(), c.color(), c.rev(), c.inside().shifted(next.kind(), in, out)))
                .with(next);
        return shifted(next.kind(), in, out).carrying(all).sound().pruned();
    }

    /** What came of packing nodes into one: the circuit, and the new node's id on it. */
    public record Packed(Circuit circuit, int id) {}

    /**
     * Packs these parts into one custom node in their place. Wires that crossed over become its sockets, one for each
     * signal that comes in and one for each output that is used outside. With none coming in (or going out), every loose
     * socket becomes one, so that a set of nodes built on its own can still be wired. Empty if custom nodes would lie too
     * deep in each other, or it would need more than {@link #SOCKETS_MOST} sockets on a side.
     */
    public Optional<Packed> packed(Set<Integer> ids, ResourceLocation kind, String name, int color) {
        List<Part> in = parts.stream().filter(p -> ids.contains(p.id)).toList();
        int x0 = in.stream().mapToInt(Part::x).min().orElse(0);
        int y0 = in.stream().mapToInt(Part::y).min().orElse(0);
        int x1 = in.stream().mapToInt(Part::x).max().orElse(0) + BoardRoutes.PART_WIDTH;
        List<Terminal> ins = new ArrayList<>();
        List<Terminal> outs = new ArrayList<>();
        List<Wire> inner = new ArrayList<>();
        List<Wire> outer = new ArrayList<>();
        int me = nextId();
        // from top to bottom, as the sockets lie on the board
        List<Wire> order = new ArrayList<>(wires);
        order.sort(java.util.Comparator.comparingInt((Wire w) -> part(w.to).map(p -> p.y + w.in).orElse(-1 - w.to)));
        List<List<Integer>> sources = new ArrayList<>();
        List<List<Integer>> uses = new ArrayList<>();
        for (Wire w : order) {
            boolean a = ids.contains(w.from);
            boolean b = ids.contains(w.to);
            if (a && b) {
                inner.add(w);
            } else if (b) {
                int i = sources.indexOf(List.of(w.from, w.out));
                if (i < 0) {
                    i = sources.size();
                    sources.add(List.of(w.from, w.out));
                    ins.add(new Terminal(w.from < 0 ? inputs.get(-1 - w.from).name : part(w.from).orElseThrow().label,
                            kindOut(w.from, w.out), w.color));
                    outer.add(new Wire(w.from, w.out, me, i, w.color));
                }
                inner.add(new Wire(-1 - i, 0, w.to, w.in, w.color));
            } else if (a) {
                int i = uses.indexOf(List.of(w.from, w.out));
                if (i < 0) {
                    i = uses.size();
                    uses.add(List.of(w.from, w.out));
                    outs.add(new Terminal(part(w.from).orElseThrow().label, kindOut(w.from, w.out), w.color));
                    inner.add(new Wire(w.from, w.out, -1 - i, 0, w.color));
                }
                outer.add(new Wire(me, i, w.to, w.in, w.color));
            } else {
                outer.add(w);
            }
        }
        if (ins.isEmpty()) {
            for (Part p : in) {
                List<PartType.Socket> s = p.ins();
                int spare = p.type().grows() >= 0 && !p.type().settings().get(p.type().grows()).ofOutputs() ? s.size() - 1 : -1;
                for (int i = 0; i < s.size() && ins.size() < SOCKETS; i++) {
                    if (into(p.id, i).isEmpty() && (i != spare || i < p.type().inputs(p.type().freshSettings()).size())
                            && Signal.same(p.rests[i], s.get(i).kind().clean(s.get(i).rest()))) {
                        Signal k = s.get(i).kind();
                        inner.add(new Wire(-1 - ins.size(), 0, p.id, i, 0));
                        ins.add(new Terminal("", k == Signal.ANY ? Signal.NUMBER : k, ins.size() % 16));
                    }
                }
            }
        }
        if (outs.isEmpty()) {
            for (Part p : in) {
                for (int i = 0; i < p.outs().size() && outs.size() < SOCKETS; i++) {
                    int o = i;
                    if (inner.stream().noneMatch(w -> w.from == p.id && w.out == o)) {
                        inner.add(new Wire(p.id, i, -1 - outs.size(), 0, 1));
                        outs.add(new Terminal(p.label, kindOut(p.id, i), 1));
                    }
                }
            }
        }
        // memories outside are out of reach in there
        List<Part> put = new ArrayList<>();
        for (Part p : in) {
            Part q = p.at(p.x - x0 + 3, p.y - y0 + 2);
            for (int i = 0; i < p.type().settings().size(); i++) {
                if (p.type().settings().get(i).style() == PartType.Style.MEMORY && !ids.contains((int) p.settings[i])) {
                    q = q.set(i, 0);
                }
            }
            put.add(q);
        }
        List<Frame> frames = this.frames.stream().filter(f -> in.stream().anyMatch(f::holds)
                && parts.stream().noneMatch(p -> f.holds(p) && !ids.contains(p.id))).toList();
        Circuit inside = new Circuit(put, inner, ins, outs, frames.stream().filter(f -> !in.stream().allMatch(f::holds))
                .map(f -> f.at(f.x - x0 + 3, f.y - y0 + 2)).toList(), customs);
        Customs all = customs.with(new Customs.Custom(kind, name, color, 1, inside));
        List<Part> left = new ArrayList<>(parts.stream().filter(p -> !ids.contains(p.id)).toList());
        left.add(new Part(me, kind, Math.max(x0, (x0 + x1 - BoardRoutes.PART_WIDTH) / 2), y0, new double[0],
                new double[0], ""));
        if (all.get(kind) == null || ins.size() > SOCKETS_MOST || outs.size() > SOCKETS_MOST) {
            return Optional.empty();
        }
        return Optional.of(new Packed(new Circuit(left, outer, inputs, outputs, this.frames.stream()
                .filter(f -> !frames.contains(f)).toList(), all).fits().pruned(), me));
    }

    /** Sockets a custom node is given by itself on one side; a player may add more, up to the {@link LogicTuning}. */
    private static final int SOCKETS = 16;
    /** The most sockets a custom node can have on one side. */
    public static final int SOCKETS_MOST = 32;

    /** One copy of a custom node on its own, with all it needs: how one is kept in a file or handed on as text. */
    public static Circuit holding(Customs from, ResourceLocation kind) {
        return new Circuit(List.of(new Part(1, kind, 1, 0, new double[0], new double[0], "")), List.of(), List.of(),
                List.of(), List.of(), from).pruned();
    }

    /**
     * Takes a custom node apart: what was inside lies loose where it was, wired as it was. Empty if there is nowhere on a
     * board this size to put it all.
     */
    public Optional<Circuit> unpacked(int id, int width, int height, List<Integer> newIds) {
        Part me = part(id).orElseThrow();
        Circuit in = customs.get(me.kind).inside();
        Circuit rest = built(parts.stream().filter(p -> p.id != id).toList(), wires.stream().filter(w -> w.from != id
                && w.to != id).toList());
        int x0 = in.parts.stream().mapToInt(Part::x).min().orElse(0);
        int y0 = in.parts.stream().mapToInt(Part::y).min().orElse(0);
        int near = Integer.MAX_VALUE;
        int[] at = null;
        for (int y = 0; y < height; y++) {
            for (int x = 1; x < width - 1; x++) {
                int d = Math.abs(x - me.x) + Math.abs(y - me.y);
                if (d < near && rest.room(in.parts, x - x0, y - y0, width, height)) {
                    near = d;
                    at = new int[] {x - x0, y - y0};
                }
            }
        }
        if (at == null) {
            return Optional.empty();
        }
        Circuit c = rest.put(in.parts, in.wires, at[0], at[1], true, newIds);
        java.util.Map<Integer, Integer> ids = new java.util.HashMap<>();
        for (int i = 0; i < in.parts.size(); i++) {
            ids.put(in.parts.get(i).id, newIds.get(i));
        }
        List<Wire> l = new ArrayList<>(c.wires);
        for (Wire w : in.wires) {
            if (w.from >= 0 && w.to >= 0) {
                continue;
            }
            Wire from = w.from >= 0 ? new Wire(ids.get(w.from), w.out, 0, 0, w.color) : into(id, -1 - w.from).orElse(null);
            if (from == null || w.from < 0 && from.from == id) {
                continue;
            }
            if (w.to >= 0) {
                l.add(new Wire(from.from, from.out, ids.get(w.to), w.in, from.color));
            } else {
                for (Wire o : wires) {
                    if (o.from == id && o.out == -1 - w.to && o.to != id) {
                        l.add(new Wire(from.from, from.out, o.to, o.in, o.color));
                    }
                }
            }
        }
        // its outputs straight back into itself
        for (Wire o : wires) {
            if (o.from == id && o.to == id) {
                Wire a = in.into(-1 - o.out, 0).filter(w -> w.from >= 0).orElse(null);
                for (Wire b : in.wires) {
                    if (a != null && b.from == -1 - o.in && b.to >= 0) {
                        l.add(new Wire(ids.get(a.from), a.out, ids.get(b.to), b.in, o.color));
                    }
                }
            }
        }
        // what a player set on its sockets goes to the sockets inside that read it
        Circuit done = c.built(c.parts, l);
        for (Wire w : in.wires) {
            if (w.from < 0 && w.to >= 0 && into(id, -1 - w.from).isEmpty() && !Signal.none(me.rests[-1 - w.from])) {
                done = done.change(ids.get(w.to), p -> p.rest(w.in, me.rests[-1 - w.from]));
            }
        }
        return Optional.of(done.fits().pruned());
    }

    private boolean room(List<Part> add, int dx, int dy, int width, int height) {
        for (Part p : add) {
            Part q = p.at(p.x + dx, p.y + dy);
            if (q.x < 1 || q.y < 0 || q.x + BoardRoutes.PART_WIDTH > width - 1 || q.y + q.height() > height
                    || parts.stream().anyMatch(q::overlaps)) {
                return false;
            }
        }
        return true;
    }

    /** What a part does in a few words or signs, as on its face: "A - B", with its own settings and memory filled in. */
    public Component does(Part p) {
        return p.type().does(p.settings, id -> part(id).map(q -> q.label.isEmpty() ? q.type().title()
                : Component.literal(q.label)).orElse(Component.literal("?")));
    }

    // ------------------------------------------------------------------ growing

    /**
     * Gives every growing part one empty socket after the last one in use, and takes spare ones away again. A socket is
     * in use when it is wired or the player gave it a value of its own; gaps stay, so nothing ever changes sockets. A
     * part that needs the room pushes what is under it down; with no room on a board this size it stays as it was.
     */
    public Circuit grown(int width, int height) {
        Circuit c = this;
        for (Part old : parts) {
            Part p = c.part(old.id).orElseThrow();
            int s = p.type().grows();
            if (s < 0) {
                continue;
            }
            int want = c.wanted(p, s);
            if (want == (int) p.settings[s]) {
                continue;
            }
            Part q = p.set(s, want);
            List<Part> l = new ArrayList<>(c.parts);
            l.replaceAll(x -> x.id == q.id ? q : x);
            if (q.height() <= p.height() || pushed(l, q, height)) {
                c = c.built(l, c.wires);
            }
        }
        return c;
    }

    /** Whether a part has every socket in use and found no room for another. */
    public boolean cramped() {
        return parts.stream().anyMatch(p -> p.type().grows() >= 0
                && wanted(p, p.type().grows()) > p.settings[p.type().grows()]);
    }

    private int wanted(Part p, int setting) {
        PartType.Setting s = p.type().settings().get(setting);
        List<PartType.Socket> all = s.ofOutputs() ? p.outs() : p.ins();
        int first = all.size() - (int) p.settings[setting];
        List<PartType.Socket> fresh = s.ofOutputs() ? List.of() : p.ins();
        int last = -1;
        for (int i = first; i < all.size(); i++) {
            int socket = i;
            boolean used = s.ofOutputs() ? wires.stream().anyMatch(w -> w.from == p.id && w.out == socket)
                    : into(p.id, i).isPresent()
                    || !Signal.same(p.rests[i], fresh.get(i).kind().clean(fresh.get(i).rest()));
            if (used) {
                last = i - first;
            }
        }
        // a part that is already past the limit (the tuning changed) keeps the sockets it uses
        return (int) s.clean(Math.max(last + 1, Math.min(last + 2, LogicTuning.get().sockets())));
    }

    /** Moves whatever {@code top} now covers down, and what that covers in turn. False if the board ends first. */
    private static boolean pushed(List<Part> l, Part top, int height) {
        if (top.y + top.height() > height) {
            return false;
        }
        java.util.ArrayDeque<Part> todo = new java.util.ArrayDeque<>(List.of(top));
        while (!todo.isEmpty()) {
            Part a = todo.poll();
            for (int i = 0; i < l.size(); i++) {
                Part b = l.get(i);
                if (b.id != a.id && b.id != top.id && a.overlaps(b)) {
                    Part moved = b.at(b.x, a.y + a.height());
                    if (moved.y + moved.height() > height) {
                        return false;
                    }
                    l.set(i, moved);
                    todo.add(moved);
                }
            }
        }
        return true;
    }

    /** The nearest place to its own where a part is clear of the others and inside the board, if there is any. */
    public Optional<Part> nearest(Part p, int width, int height) {
        Part best = null;
        int near = Integer.MAX_VALUE;
        for (int y = 0; y + p.height() <= height; y++) {
            for (int x = 1; x + BoardRoutes.PART_WIDTH <= width - 1; x++) {
                int d = Math.abs(x - p.x) + Math.abs(y - p.y);
                if (d < near) {
                    Part q = p.at(x, y);
                    if (parts.stream().noneMatch(o -> o.id != p.id && o.overlaps(q))) {
                        near = d;
                        best = q;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    // ------------------------------------------------------------------ keeping it sound

    /**
     * The same circuit made safe to run, whatever a file or a player's client sent: unknown parts, repeated ids, wires
     * to nowhere, second wires on an input and strands that don't fit are dropped, and settings are kept in bounds.
     */
    public Circuit sound() {
        List<Part> l = new ArrayList<>();
        Set<Integer> ids = new HashSet<>();
        for (Part p : parts) {
            if (p.type() != null && ids.add(p.id)) {
                l.add(p.tidy());
            }
        }
        return built(l, wires).fits();
    }

    /** Terminals added or taken away so there are exactly this many. */
    public Circuit fit(int ins, int outs) {
        return new Circuit(parts, wires, fit(inputs, ins, false), fit(outputs, outs, true), frames, customs).fits();
    }

    private static List<Terminal> fit(List<Terminal> have, int n, boolean output) {
        List<Terminal> l = new ArrayList<>(have.subList(0, Math.min(n, have.size())));
        while (l.size() < n) {
            l.add(new Terminal("", Signal.LEVEL, (l.size() * 2 + (output ? 1 : 0)) % 16));
        }
        return l;
    }

    /** Drops wires that no longer fit, until every one left does. */
    private Circuit fits() {
        Circuit c = this;
        while (true) {
            List<Wire> good = new ArrayList<>();
            Set<Long> taken = new HashSet<>();
            for (Wire w : c.wires) {
                Signal want = c.kindIn(w.to, w.in);
                if (want != null && c.hasOut(w.from, w.out) && want.takes(c.kindOut(w.from, w.out))
                        && taken.add((long) w.to << 8 | w.in)) {
                    good.add(w);
                }
            }
            if (good.size() == c.wires.size()) {
                return c;
            }
            c = c.built(c.parts, good);
        }
    }
}
