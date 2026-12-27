package com.porcupinestudios.ringbearer.api.logic;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;

/**
 * Runs a {@link Circuit}. Each {@link #tick} every part reads what its wires carried at the end of the last tick, so a
 * signal takes one game tick per part and a loop can't freeze anything. When a tick changes nothing the board sleeps
 * until an input changes, so an idle board costs one comparison per input.
 *
 * <p>Custom nodes are run as what is inside them: each copy's nodes are cells of the board like any other, so packing nodes
 * into one changes neither what they do nor when.
 */
public final class Board {
    private Circuit circuit;
    private Cell[] cells = {};
    private final Map<String, Cell> byPath = new HashMap<>();
    private Scope top;
    private int scopes;
    /** For each cell's inputs, then for the output terminals: where the value comes from (see {@link Source}). */
    private Source[][] sources = {};
    private Source[] results = {};
    private double[] inputs = {};
    private double[] outputs = {};
    private boolean awake = true;
    private RandomSource random = RandomSource.create();

    /**
     * One wire as the board reads it: from a cell's output, an input terminal ({@code cell} null) or, through a custom
     * node's socket, from another source; and the change of kind along the way. {@code rest} is what it gives instead of no
     * signal.
     */
    private record Source(Cell cell, int index, Source through, Signal from, Signal to, double rest) {}

    /** The nodes of one circuit: the board's own, or those in one copy of a custom node. */
    private final class Scope {
        final Circuit circuit;
        final String path;
        /** The custom node this is, and the scope that is in; null for the board itself. */
        final Scope outside;
        final Circuit.Part self;
        final Map<Integer, Scope> insides = new HashMap<>();
        final Map<Long, Source> known = new HashMap<>();

        Scope(Circuit circuit, String path, Scope outside, Circuit.Part self, java.util.List<Cell> cells) {
            this.circuit = circuit;
            this.path = path;
            this.outside = outside;
            this.self = self;
            for (Circuit.Part p : circuit.parts()) {
                if (p.type().custom() != null) {
                    if (++scopes > CELLS) {
                        continue;
                    }
                    insides.put(p.id(), new Scope(p.type().custom().inside(), path + p.id() + "/", this, p, cells));
                } else if (cells.size() < CELLS) {
                    Signal[] kinds = new Signal[p.outs().size()];
                    for (int o = 0; o < kinds.length; o++) {
                        kinds[o] = circuit.kindOut(p.id(), o);
                    }
                    Cell c = new Cell(Board.this, p, path + p.id(), cells.size(), p.ins().size(), kinds);
                    cells.add(c);
                    byPath.put(c.path, c);
                }
            }
        }

        /** What a wire on this input brings, or null when there is none. */
        Source into(int to, int in) {
            Circuit.Wire w = circuit.into(to, in).orElse(null);
            return w == null ? null : step(out(w.from(), w.out()), circuit.kindOut(w.from(), w.out()), circuit.kindIn(to, in),
                    Signal.NONE);
        }

        private Source step(Source s, Signal from, Signal to, double rest) {
            return s == null ? null : new Source(null, 0, s, from, to, rest);
        }

        /** What an output of a node, or an input of this circuit, gives. Null where wires only run in a circle. */
        Source out(int from, int out) {
            long key = (long) from << 8 | out;
            if (known.containsKey(key)) {
                return known.get(key);
            }
            known.put(key, null);
            Source s;
            if (from < 0 && outside == null) {
                s = new Source(null, -1 - from, null, Signal.ANY, Signal.ANY, Signal.NONE);
            } else if (from < 0) {
                int i = -1 - from;
                Signal kind = circuit.inputs().get(i).kind();
                double rest = i < self.rests().length ? self.rests()[i] : Signal.NONE;
                Source w = outside.into(self.id(), i);
                s = w != null ? new Source(null, 0, w, kind, kind, rest) : Signal.none(rest) ? null
                        : new Source(null, -1, null, kind, kind, rest);
            } else if (insides.containsKey(from)) {
                s = insides.get(from).into(-1 - out, 0);
            } else {
                Cell c = byPath.get(path + from);
                s = c == null || out >= c.out.length ? null : new Source(c, out, null, Signal.ANY, Signal.ANY, Signal.NONE);
            }
            known.put(key, s);
            return s;
        }

        void wire() {
            for (Circuit.Part p : circuit.parts()) {
                Scope in = insides.get(p.id());
                Cell c = byPath.get(path + p.id());
                if (in != null) {
                    in.wire();
                } else if (c != null) {
                    sources[c.index] = new Source[c.in.length];
                    for (int i = 0; i < c.in.length; i++) {
                        sources[c.index][i] = into(p.id(), i);
                    }
                }
            }
        }
    }

    /** The most nodes that run on one board, however deep they lie in each other. */
    private static final int CELLS = 4096;

    public Board(Circuit circuit) {
        set(circuit);
    }

    public Circuit circuit() {
        return circuit;
    }

    public void random(RandomSource r) {
        random = r;
    }

    double random() {
        return random.nextDouble();
    }

    /** Puts another circuit on the board. Parts that are still there keep their memory, timers and outputs. */
    public void set(Circuit next) {
        Map<String, Cell> old = new HashMap<>(byPath);
        circuit = next;
        byPath.clear();
        java.util.List<Cell> all = new java.util.ArrayList<>();
        scopes = 0;
        top = new Scope(next, "", null, null, all);
        cells = all.toArray(Cell[]::new);
        Map<String, Cell> left = new HashMap<>(old);
        byPath.keySet().forEach(left::remove);
        for (Cell c : cells) {
            Cell was = old.containsKey(c.path) ? old.get(c.path) : left.isEmpty() ? null : repacked(c.path, left);
            if (was != null && was.part.kind().equals(c.part.kind())) {
                c.before = was.before;
                System.arraycopy(was.mem, 0, c.mem, 0, Math.min(was.mem.length, c.mem.length));
                for (int o = 0; o < Math.min(was.out.length, c.out.length); o++) {
                    c.out[o] = c.outKinds[o].clean(was.out[o]);
                }
            }
        }
        sources = new Source[cells.length][];
        top.wire();
        results = new Source[next.outputs().size()];
        for (int i = 0; i < results.length; i++) {
            results[i] = top.into(-1 - i, 0);
        }
        double[] in = new double[next.inputs().size()];
        Arrays.fill(in, Signal.NONE);
        System.arraycopy(inputs, 0, in, 0, Math.min(in.length, inputs.length));
        inputs = in;
        outputs = new double[results.length];
        Arrays.fill(outputs, Signal.NONE);
        show();
        awake = true;
    }

    /** A node that went into a custom node, or came out of one, since: its path has one id more or less than it had. */
    private static Cell repacked(String path, Map<String, Cell> left) {
        for (int i = path.indexOf('/'), start = 0; i >= 0; start = i + 1, i = path.indexOf('/', start)) {
            Cell c = left.get(path.substring(0, start) + path.substring(i + 1));
            if (c != null) {
                return c;
            }
        }
        for (String was : left.keySet()) {
            for (int i = was.indexOf('/'), start = 0; i >= 0; start = i + 1, i = was.indexOf('/', start)) {
                if (path.equals(was.substring(0, start) + was.substring(i + 1))) {
                    return left.get(was);
                }
            }
        }
        return null;
    }

    /** Gives an input terminal its value; the board wakes if it is a new one. */
    public void input(int i, double v) {
        double clean = circuit.inputs().get(i).kind().clean(v);
        if (!Signal.same(clean, inputs[i])) {
            inputs[i] = clean;
            awake = true;
        }
    }

    public double input(int i) {
        return inputs[i];
    }

    /** What an output terminal gives the world; no signal when nothing is wired to it. */
    public double output(int i) {
        return outputs[i];
    }

    public boolean awake() {
        return awake;
    }

    /** One game tick. Returns whether anything on the board changed. */
    public boolean tick() {
        if (!awake) {
            return false;
        }
        for (int i = 0; i < cells.length; i++) {
            Cell c = cells[i];
            for (int k = 0; k < c.in.length; k++) {
                double v = read(sources[i][k]);
                c.in[k] = Signal.none(v) ? c.part.rests()[k] : v;
            }
        }
        boolean more = false;
        // recalls first, so they always see memories as they were at the end of the last tick
        for (int pass = 0; pass < 2; pass++) {
            for (Cell c : cells) {
                if (c.type.remembers() == (pass == 1)) {
                    more |= c.run();
                }
            }
        }
        boolean changed = more;
        for (Cell c : cells) {
            System.arraycopy(c.next, 0, c.out, 0, c.out.length);
        }
        show();
        awake = more;
        return changed;
    }

    private double read(Source s) {
        if (s == null) {
            return Signal.NONE;
        }
        double v = s.through != null ? s.to.clean(s.from.convert(read(s.through), s.to)) : s.cell != null
                ? s.cell.out[s.index] : s.index >= 0 ? inputs[s.index] : Signal.NONE;
        return Signal.none(v) ? s.rest : v;
    }

    private void show() {
        for (int i = 0; i < results.length; i++) {
            outputs[i] = circuit.outputs().get(i).kind().clean(read(results[i]));
        }
    }

    double recall(String asker, int part, double slot) {
        Cell c = byPath.get(asker.substring(0, asker.lastIndexOf('/') + 1) + part);
        int i = c == null || c.mem.length == 1 ? 0 : (int) Math.rint(slot) - 1;
        return c == null || !c.type.remembers() || i < 0 || i >= c.mem.length ? Signal.NONE : c.mem[i];
    }

    /** What a part's output hole shows now, or a terminal's ({@code -1 - i}). */
    public double value(int from, int out) {
        return value("", from, out);
    }

    /** The same inside a copy of a custom node: {@code path} is the ids of the nodes on the way in, each with a "/". */
    public double value(String path, int from, int out) {
        Scope s = scope(path);
        return s == null || from < 0 && -1 - from >= s.circuit.inputs().size() ? Signal.NONE : read(s.out(from, out));
    }

    /** What an output terminal of the circuit at {@code path} gives. */
    public double output(String path, int i) {
        Scope s = scope(path);
        return s == null || i >= s.circuit.outputs().size() ? Signal.NONE
                : s.circuit.outputs().get(i).kind().clean(read(s.into(-1 - i, 0)));
    }

    private Scope scope(String path) {
        Scope s = top;
        for (String id : path.isEmpty() ? new String[0] : path.split("/")) {
            s = s == null || !id.matches("[0-9]{1,8}") ? null : s.insides.get(Integer.parseInt(id));
        }
        return s;
    }

    /** The values a memory holds; {@code path} is its id, after those of the custom nodes it is in ("4/2"). */
    public double[] remembered(String path) {
        Cell c = byPath.get(path);
        return c == null || !c.type.remembers() ? new double[0] : c.mem.clone();
    }

    public double[] remembered(int part) {
        return remembered(String.valueOf(part));
    }

    // ------------------------------------------------------------------ for screens

    /** Everything a screen needs to light the board up: the input terminals, then every part's outputs in
     * order, those in custom nodes included. */
    public double[] values() {
        int n = inputs.length;
        for (Cell c : cells) {
            n += c.out.length;
        }
        double[] all = Arrays.copyOf(inputs, n);
        int at = inputs.length;
        for (Cell c : cells) {
            System.arraycopy(c.out, 0, all, at, c.out.length);
            at += c.out.length;
        }
        return all;
    }

    /** Shows the values another copy of this board sent with {@link #values}; does nothing if they don't fit. */
    public void show(double[] all) {
        int n = inputs.length;
        for (Cell c : cells) {
            n += c.out.length;
        }
        if (all.length != n) {
            return;
        }
        System.arraycopy(all, 0, inputs, 0, inputs.length);
        int at = inputs.length;
        for (Cell c : cells) {
            System.arraycopy(all, at, c.out, 0, c.out.length);
            at += c.out.length;
        }
        show();
    }

    // ------------------------------------------------------------------ saving

    /** The board's values: each part's outputs, memory and which inputs were on. The circuit is saved apart. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLongArray("inputs", bits(inputs));
        ListTag list = new ListTag();
        for (Cell c : cells) {
            CompoundTag t = new CompoundTag();
            t.putString("at", c.path);
            t.putLong("on", c.before);
            t.putLongArray("out", bits(c.out));
            if (c.mem.length > 0) {
                t.putLongArray("mem", bits(c.mem));
            }
            list.add(t);
        }
        tag.put("parts", list);
        return tag;
    }

    public void load(CompoundTag tag) {
        copy(tag.getLongArray("inputs"), inputs);
        for (Tag t : tag.getList("parts", Tag.TAG_COMPOUND)) {
            CompoundTag p = (CompoundTag) t;
            Cell c = byPath.get(p.contains("at") ? p.getString("at") : String.valueOf(p.getInt("id")));
            if (c != null) {
                c.before = p.getLong("on");
                copy(p.getLongArray("out"), c.out);
                if (p.get("mem") instanceof LongArrayTag m) {
                    copy(m.getAsLongArray(), c.mem);
                }
            }
        }
        show();
        awake = true;
    }

    private static long[] bits(double[] v) {
        return Arrays.stream(v).mapToLong(Double::doubleToLongBits).toArray();
    }

    private static void copy(long[] from, double[] to) {
        for (int i = 0; i < Math.min(from.length, to.length); i++) {
            to[i] = Double.longBitsToDouble(from[i]);
        }
    }
}
