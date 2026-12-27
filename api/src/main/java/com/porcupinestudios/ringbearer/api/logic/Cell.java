package com.porcupinestudios.ringbearer.api.logic;

/**
 * A part while it runs: its inputs as they were at the end of the last tick, its settings, its memory, and its outputs
 * for the next. Because every part reads last tick's values, the order they run in never matters and a loop of wires is
 * simply a circuit that takes a few ticks to go round.
 */
public final class Cell {
    final Board board;
    final Circuit.Part part;
    final PartType type;
    final int index;
    /** Where it is: its id, after those of the custom nodes it is in ("4/2"). */
    final String path;
    final Signal[] outKinds;
    final double[] in;
    final double[] out;
    final double[] next;
    double[] mem;
    /** Which on/off inputs were on last tick, so {@link #rises} sees a press once. */
    long before;
    private long now;

    Cell(Board board, Circuit.Part part, String path, int index, int ins, Signal[] outKinds) {
        this.board = board;
        this.part = part;
        this.type = part.type();
        this.path = path;
        this.index = index;
        this.outKinds = outKinds;
        in = new double[ins];
        out = new double[outKinds.length];
        next = new double[outKinds.length];
        java.util.Arrays.fill(out, Signal.NONE);
        mem = new double[type.memory()];
        if (type.remembers()) {
            java.util.Arrays.fill(mem, Signal.NONE);
        }
    }

    public int inputs() {
        return in.length;
    }

    public int outputs() {
        return next.length;
    }

    /** An input's value: the wire's, or the socket's own when nothing is wired or the wire has no signal. */
    public double in(int i) {
        return in[i];
    }

    public boolean on(int i) {
        return Signal.on(in[i]);
    }

    /** True in the one tick an on/off input goes from off to on. */
    public boolean rises(int i) {
        return on(i) && (before & 1L << i) == 0;
    }

    /** True in the one tick an on/off input goes from on to off. */
    public boolean falls(int i) {
        return !on(i) && (before & 1L << i) != 0;
    }

    public void out(int i, double v) {
        next[i] = outKinds[i].clean(v);
    }

    public void out(int i, boolean on) {
        next[i] = on ? 1 : 0;
    }

    /** What an output shows now (last tick's result). */
    public double shown(int i) {
        return out[i];
    }

    public double setting(int i) {
        return part.settings()[i];
    }

    public int choice(int i) {
        return (int) part.settings()[i];
    }

    public double mem(int i) {
        return mem[i];
    }

    public void mem(int i, double v) {
        mem[i] = v;
    }

    public int slots() {
        return mem.length;
    }

    /** A slot of another memory on this board, or in this custom node (slots count from 1), or no signal. */
    public double recall(int partId, double slot) {
        return board.recall(path, partId, slot);
    }

    public double random() {
        return board.random();
    }

    /** Runs the part; true if anything about it changed or it asked to go on. */
    boolean run() {
        now = 0;
        for (int i = 0; i < in.length && i < 64; i++) {
            if (on(i)) {
                now |= 1L << i;
            }
        }
        java.util.Arrays.fill(next, Signal.NONE);
        boolean more = type.step().run(this);
        more |= now != before;
        before = now;
        for (int i = 0; i < next.length; i++) {
            more |= !Signal.same(next[i], out[i]);
        }
        return more;
    }
}
