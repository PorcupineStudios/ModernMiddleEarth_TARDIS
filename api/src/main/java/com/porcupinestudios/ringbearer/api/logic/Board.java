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
 */
public final class Board {
    private Circuit circuit;
    private Cell[] cells = {};
    private final Map<Integer, Cell> byId = new HashMap<>();
    /** For each cell's inputs, then for the output terminals: where the value comes from (see {@link Source}). */
    private Source[][] sources = {};
    private Source[] results = {};
    private double[] inputs = {};
    private double[] outputs = {};
    private boolean awake = true;
    private RandomSource random = RandomSource.create();

    /** One wire as the board reads it: a cell's output or a terminal, and the change of kind along the way. */
    private record Source(Cell cell, int index, Signal from, Signal to) {}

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
        Map<Integer, Cell> old = new HashMap<>(byId);
        circuit = next;
        byId.clear();
        int n = next.parts().size();
        cells = new Cell[n];
        for (int i = 0; i < n; i++) {
            Circuit.Part p = next.parts().get(i);
            Signal[] kinds = new Signal[p.outs().size()];
            for (int o = 0; o < kinds.length; o++) {
                kinds[o] = next.kindOut(p.id(), o);
            }
            Cell c = new Cell(this, p, i, p.ins().size(), kinds);
            Cell was = old.get(p.id());
            if (was != null && was.part.kind().equals(p.kind())) {
                c.before = was.before;
                System.arraycopy(was.mem, 0, c.mem, 0, Math.min(was.mem.length, c.mem.length));
                for (int o = 0; o < Math.min(was.out.length, c.out.length); o++) {
                    c.out[o] = kinds[o].clean(was.out[o]);
                }
            }
            cells[i] = c;
            byId.put(p.id(), c);
        }
        sources = new Source[n][];
        for (int i = 0; i < n; i++) {
            sources[i] = new Source[cells[i].in.length];
        }
        results = new Source[next.outputs().size()];
        for (Circuit.Wire w : next.wires()) {
            Source s = new Source(w.from() < 0 ? null : byId.get(w.from()), w.from() < 0 ? -1 - w.from() : w.out(),
                    next.kindOut(w.from(), w.out()), next.kindIn(w.to(), w.in()));
            if (w.to() < 0) {
                results[-1 - w.to()] = s;
            } else {
                sources[byId.get(w.to()).index][w.in()] = s;
            }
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
        return s == null ? Signal.NONE : s.from.convert(s.cell == null ? inputs[s.index] : s.cell.out[s.index], s.to);
    }

    private void show() {
        for (int i = 0; i < results.length; i++) {
            outputs[i] = circuit.outputs().get(i).kind().clean(read(results[i]));
        }
    }

    double recall(int part, double slot) {
        Cell c = byId.get(part);
        int i = c == null || c.mem.length == 1 ? 0 : (int) Math.rint(slot) - 1;
        return c == null || !c.type.remembers() || i < 0 || i >= c.mem.length ? Signal.NONE : c.mem[i];
    }

    /** What a part's output hole shows now, or a terminal's ({@code -1 - i}). */
    public double value(int from, int out) {
        if (from < 0) {
            return -1 - from < inputs.length ? inputs[-1 - from] : Signal.NONE;
        }
        Cell c = byId.get(from);
        return c == null || out >= c.out.length ? Signal.NONE : c.out[out];
    }

    /** The values a memory part holds. */
    public double[] remembered(int part) {
        Cell c = byId.get(part);
        return c == null || !c.type.remembers() ? new double[0] : c.mem.clone();
    }

    // ------------------------------------------------------------------ for screens

    /** Everything a screen needs to light the board up: the input terminals, then every part's outputs in order. */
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
            t.putInt("id", c.part.id());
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
            Cell c = byId.get(p.getInt("id"));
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
