package com.porcupinestudios.ringbearer.api.record;

import com.porcupinestudios.ringbearer.api.ApiConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * Finds blocks that change in a cycle (redstone clocks, Create machines, farms run by deployers) so the recorder can
 * keep the cycle once ({@link BlockLoop}) instead of every change. It works on a block's changes as they were at the
 * end of each tick (a wire that flickers through several powers in one tick is one change).
 *
 * <p>A run of changes is a loop when the same {@code steps} states follow each other for at least {@code confirm}
 * whole cycles, every change leaving the block as the one before found it (nothing unseen in between), made by the
 * same actor with the same block entity data each time round, and every change falls within the tolerance of a
 * steady rhythm: a cycle of {@code period} ticks (a fraction is fine) with each step a fixed number of ticks into it.
 * The tolerance is {@code jitter} ticks or {@code jitterShare} of the period, whichever is larger, so a machine whose
 * speed doesn't divide a tick still fits. The shortest cycle that fits wins.
 *
 * <p>Two ways in: {@link #tail} on the last changes of one block (the recorder does this as changes come in), and
 * {@link #runs} over a whole history of one block (the quiet-time sweep over memory and sealed files).
 */
final class LoopFinder {
    /**
     * The finder's numbers (API config {@code recorder.loop*}).
     *
     * @param maxSteps the most states in one cycle
     * @param confirm whole cycles that must be seen before a loop is believed
     * @param jitter ticks a change may be off the rhythm
     * @param jitterShare share of the period a change may be off the rhythm, if more than {@code jitter}
     * @param maxPeriod the longest cycle, in ticks
     */
    record Settings(int maxSteps, int confirm, int jitter, double jitterShare, long maxPeriod) {
        static Settings current() {
            return new Settings(ApiConfig.RECORDER_LOOP_MAX_STEPS.getAsInt(),
                    ApiConfig.RECORDER_LOOP_CONFIRM.getAsInt(), ApiConfig.RECORDER_LOOP_JITTER.getAsInt(),
                    ApiConfig.RECORDER_LOOP_JITTER_SHARE.getAsDouble(), ApiConfig.RECORDER_LOOP_MAX_PERIOD.getAsInt());
        }

        int tolerance(double period) {
            return (int) Math.max(jitter, Math.round(period * jitterShare));
        }

        int window() {
            return maxSteps * confirm + 1;
        }
    }

    /** Settled changes of one block, oldest first: a growable list, or a ring holding the newest {@code cap}. */
    static final class Seq {
        long[] t;
        int[] before;
        int[] after;
        int[] actor;
        int[] hash;
        CompoundTag[] data;
        /** Where each change came from (a record index, for the sweep), or -1. */
        int[] source;
        int n;
        private final int cap;
        long lastTick;

        Seq(int cap) {
            this.cap = cap;
            int c = cap > 0 ? cap : 16;
            t = new long[c];
            before = new int[c];
            after = new int[c];
            actor = new int[c];
            hash = new int[c];
            data = new CompoundTag[c];
            source = new int[c];
        }

        void push(long tick, int b, int a, int who, @Nullable CompoundTag d, int src) {
            if (n == t.length) {
                if (cap > 0) {
                    shift();
                } else {
                    grow();
                }
            }
            t[n] = tick;
            before[n] = b;
            after[n] = a;
            actor[n] = who;
            data[n] = d;
            hash[n] = BlockLoop.hash(d);
            source[n] = src;
            n++;
            lastTick = tick;
        }

        private void shift() {
            System.arraycopy(t, 1, t, 0, n - 1);
            System.arraycopy(before, 1, before, 0, n - 1);
            System.arraycopy(after, 1, after, 0, n - 1);
            System.arraycopy(actor, 1, actor, 0, n - 1);
            System.arraycopy(hash, 1, hash, 0, n - 1);
            System.arraycopy(data, 1, data, 0, n - 1);
            System.arraycopy(source, 1, source, 0, n - 1);
            n--;
        }

        private void grow() {
            int c = t.length * 2;
            t = java.util.Arrays.copyOf(t, c);
            before = java.util.Arrays.copyOf(before, c);
            after = java.util.Arrays.copyOf(after, c);
            actor = java.util.Arrays.copyOf(actor, c);
            hash = java.util.Arrays.copyOf(hash, c);
            data = java.util.Arrays.copyOf(data, c);
            source = java.util.Arrays.copyOf(source, c);
        }

        void clear() {
            n = 0;
        }
    }

    /** A loop that fits changes {@code from} to {@code from + count - 1} of a sequence. */
    record Run(int from, int count, BlockLoop loop) {}

    private LoopFinder() {}

    /** A loop of {@code steps} states that fits {@code cycles} whole cycles from change {@code i}, or null. */
    @Nullable
    static BlockLoop fit(Seq q, int i, int steps, int cycles, Settings s, int pos) {
        int w = steps * cycles;
        if (steps < 2 || cycles < 2 || i < 0 || i + w > q.n) {
            return null;
        }
        for (int j = i; j < i + w; j++) {
            if (q.after[j] == q.before[j] || (j > i && q.before[j] != q.after[j - 1])) {
                return null; // no change, or something unseen happened in between
            }
            if (j >= i + steps && (q.after[j] != q.after[j - steps] || q.actor[j] != q.actor[j - steps]
                    || q.hash[j] != q.hash[j - steps])) {
                return null;
            }
        }
        if (q.before[i] != q.after[i + steps - 1]) {
            return null; // the first change must come out of the cycle's last state
        }
        double period = (q.t[i + (cycles - 1) * steps] - q.t[i]) / (double) (cycles - 1);
        if (period < 1 || period > s.maxPeriod()) {
            return null;
        }
        int[] offsets = new int[steps];
        for (int k = 0; k < steps; k++) {
            long sum = 0;
            for (int c = 0; c < cycles; c++) {
                sum += q.t[i + c * steps + k] - q.t[i + c * steps];
            }
            offsets[k] = (int) Math.round(sum / (double) cycles);
            if (k > 0 && offsets[k] <= offsets[k - 1]) {
                return null;
            }
        }
        if (offsets[steps - 1] >= period) {
            return null;
        }
        CompoundTag[] data = new CompoundTag[steps];
        for (int k = 0; k < steps; k++) {
            data[k] = q.data[i + k];
        }
        BlockLoop loop = new BlockLoop(pos, q.t[i], period, offsets, java.util.Arrays.copyOfRange(q.after, i,
                i + steps), q.actor[i], data, 0, w - 1);
        int tol = s.tolerance(period);
        for (int j = 0; j < w; j++) {
            if (Math.abs(q.t[i + j] - loop.beatTick(j)) > tol) {
                return null;
            }
        }
        return loop;
    }

    /** A loop the newest changes of a block make, the shortest cycle first, or null. */
    @Nullable
    static BlockLoop tail(Seq q, Settings s, int pos) {
        for (int steps = 2; steps <= s.maxSteps(); steps++) {
            BlockLoop l = fit(q, q.n - steps * s.confirm(), steps, s.confirm(), s, pos);
            if (l != null) {
                return l;
            }
        }
        return null;
    }

    /**
     * Every loop in a block's whole history, each run as long as it keeps time: from each change, the shortest cycle
     * that fits {@code confirm} cycles, then on beat by beat until a change doesn't fit.
     */
    static List<Run> runs(Seq q, Settings s, int pos) {
        List<Run> out = new ArrayList<>();
        int i = 0;
        while (i < q.n) {
            BlockLoop found = null;
            for (int steps = 2; steps <= s.maxSteps() && found == null; steps++) {
                found = fit(q, i, steps, s.confirm(), s, pos);
            }
            if (found == null) {
                i++;
                continue;
            }
            int j = i + found.steps() * s.confirm();
            while (j < q.n && q.before[j] == q.after[j - 1] && found.matches(j - i, q.t[j], q.before[j], q.after[j],
                    q.actor[j], q.hash[j], s)) {
                found.absorb(j - i, q.t[j]);
                j++;
            }
            out.add(new Run(i, j - i, found));
            i = j;
        }
        return out;
    }
}
