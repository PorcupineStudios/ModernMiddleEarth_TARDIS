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
import net.minecraft.resources.ResourceLocation;

/**
 * What is built on a breadboard: parts, the wires between them, and the panel's own sockets (terminals) on its left
 * (inputs) and right (outputs). It never changes; every edit gives a new circuit, so undo is only keeping the old one.
 * Values are not here: they belong to the {@link Board} that runs the circuit.
 *
 * <p>Wire ends name a part by its id (from 1) or a terminal as {@code -1 - index}.
 */
public record Circuit(List<Part> parts, List<Wire> wires, List<Terminal> inputs, List<Terminal> outputs) {
    public static final int VERSION = 1;
    public static final int LABEL = 32;
    /** How far from the middle a part may be put; a panel's own size is smaller. */
    private static final int FAR = 512;

    public static final Codec<Circuit> CODEC = RecordCodecBuilder.<Circuit>create(i -> i.group(
            Codec.INT.optionalFieldOf("dataVersion", VERSION).forGetter(c -> VERSION),
            Part.CODEC.listOf(0, 1024).optionalFieldOf("parts", List.of()).forGetter(Circuit::parts),
            Wire.CODEC.listOf(0, 8192).optionalFieldOf("wires", List.of()).forGetter(Circuit::wires),
            Terminal.CODEC.listOf(0, 64).optionalFieldOf("inputs", List.of()).forGetter(Circuit::inputs),
            Terminal.CODEC.listOf(0, 64).optionalFieldOf("outputs", List.of()).forGetter(Circuit::outputs))
            .apply(i, (v, p, w, in, out) -> new Circuit(p, w, in, out)));

    /**
     * A part on the board: where it sits (in holes), its settings, what its unwired sockets read, and the name the
     * player gave it (a memory's name is its variable name).
     */
    public record Part(int id, ResourceLocation kind, int x, int y, double[] settings, double[] rests, String label) {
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

        public static Part fresh(int id, PartType type, int x, int y) {
            return new Part(id, type.id(), x, y, type.freshSettings(), new double[0], "").tidy();
        }

        public PartType type() {
            return PartTypes.get(kind);
        }

        public List<PartType.Socket> ins() {
            return type().inputs(settings);
        }

        public List<PartType.Socket> outs() {
            return type().outputs(settings);
        }

        /** Holes the part covers: a title row, then a row per socket. */
        public int height() {
            return 1 + Math.max(1, Math.max(ins().size(), outs().size()));
        }

        public Part at(int nx, int ny) {
            return new Part(id, kind, nx, ny, settings, rests, label);
        }

        public Part named(String name) {
            return new Part(id, kind, x, y, settings, rests, name);
        }

        public Part withId(int n) {
            return new Part(n, kind, x, y, settings, rests, label);
        }

        public Part set(int setting, double v) {
            double[] s = settings.clone();
            s[setting] = v;
            return new Part(id, kind, x, y, s, rests, label).tidy();
        }

        /** Changes what a socket reads while nothing is wired to it. */
        public Part rest(int socket, double v) {
            double[] r = rests.clone();
            r[socket] = v;
            return new Part(id, kind, x, y, settings, r, label).tidy();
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
            return new Part(id, kind, x, y, s, r, label);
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

    public Circuit {
        parts = List.copyOf(parts);
        wires = List.copyOf(wires);
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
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

    /** What the panel has to hold: the sum of its parts' sizes in the tuning file. */
    public int cost() {
        int n = 0;
        for (Part p : parts) {
            n += LogicTuning.get().cost(p.kind);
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
        return new Circuit(l, wires, inputs, outputs).fits();
    }

    public Circuit change(int id, UnaryOperator<Part> f) {
        return part(id).map(p -> {
            List<Part> l = new ArrayList<>(parts);
            l.replaceAll(q -> q.id == id ? f.apply(q) : q);
            return new Circuit(l, wires, inputs, outputs).fits();
        }).orElse(this);
    }

    public Circuit without(Set<Integer> ids) {
        return new Circuit(parts.stream().filter(p -> !ids.contains(p.id)).toList(),
                wires.stream().filter(w -> !ids.contains(w.from) && !ids.contains(w.to)).toList(), inputs, outputs)
                .fits();
    }

    /** Joins two holes; a wire already on the input is taken out first. */
    public Circuit joined(int from, int out, int to, int in, int color) {
        List<Wire> l = new ArrayList<>(wires);
        l.removeIf(w -> w.to == to && w.in == in);
        l.add(new Wire(from, out, to, in, color));
        return new Circuit(parts, l, inputs, outputs);
    }

    public Circuit cut(Wire wire) {
        return new Circuit(parts, wires.stream().filter(w -> !w.equals(wire)).toList(), inputs, outputs).fits();
    }

    public Circuit repaint(Wire wire, int color) {
        return new Circuit(parts, wires.stream().map(w -> w.equals(wire) ? w.painted(color) : w).toList(), inputs,
                outputs);
    }

    public Circuit terminal(boolean output, int i, Terminal t) {
        List<Terminal> l = new ArrayList<>(output ? outputs : inputs);
        l.set(i, t);
        return new Circuit(parts, wires, output ? inputs : l, output ? l : outputs).fits();
    }

    /** Copies another circuit's parts in beside this one's, with new ids; only wires between them come along. */
    public Circuit pasted(List<Part> add, List<Wire> between, int dx, int dy, List<Integer> newIds) {
        java.util.Map<Integer, Integer> ids = new java.util.HashMap<>();
        int id = nextId();
        List<Part> l = new ArrayList<>(parts);
        for (Part p : add) {
            ids.put(p.id, id++);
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
        return new Circuit(l, w, inputs, outputs).fits();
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
        return new Circuit(l, wires, inputs, outputs).fits();
    }

    /** Terminals added or taken away so there are exactly this many. */
    public Circuit fit(int ins, int outs) {
        return new Circuit(parts, wires, fit(inputs, ins, false), fit(outputs, outs, true)).fits();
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
            c = new Circuit(c.parts, good, c.inputs, c.outputs);
        }
    }
}
