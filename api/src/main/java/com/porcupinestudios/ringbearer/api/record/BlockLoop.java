package com.porcupinestudios.ringbearer.api.record;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * One block that keeps changing in a cycle (a redstone clock's lamp, a piston a Create machine pushes, a block a
 * deployer places and a drill breaks): the recorder keeps the cycle once instead of every change ({@link LoopFinder}
 * finds them). Beat {@code n} (counted from the loop's start) happens at {@link #beatTick} and leaves the block in
 * {@code states[n % steps]}; the beats really seen are {@code first} to {@code last}. Block states and the actor are
 * ids into a palette: the recorder's while in memory, a segment's own once sealed.
 *
 * <p>Timing: a cycle lasts {@code period} ticks (a fraction, for machines whose speed doesn't divide a tick), and step
 * {@code k} happens {@code offsets[k]} ticks into its cycle. Beats were matched within the finder's tolerance, so a
 * replayed beat may be a tick or two off the real one; the states and their order are exact.
 */
final class BlockLoop {
    final int pos;
    final long start;
    double period;
    final int[] offsets;
    final int[] states;
    final int actor;
    /** Each step's block entity data before it (null where it had none), and its hash for matching. */
    final CompoundTag[] data;
    final int[] hashes;
    long first;
    long last;

    BlockLoop(int pos, long start, double period, int[] offsets, int[] states, int actor, CompoundTag[] data,
            long first, long last) {
        this.pos = pos;
        this.start = start;
        this.period = period;
        this.offsets = offsets;
        this.states = states;
        this.actor = actor;
        this.data = data;
        this.hashes = new int[data.length];
        for (int i = 0; i < data.length; i++) {
            hashes[i] = hash(data[i]);
        }
        this.first = first;
        this.last = last;
    }

    static int hash(@Nullable CompoundTag data) {
        return data == null ? 0 : data.hashCode();
    }

    int steps() {
        return states.length;
    }

    long beatTick(long n) {
        int l = states.length;
        return start + Math.round((n / l) * period) + offsets[(int) (n % l)];
    }

    /** The block after beat {@code n}. */
    int after(long n) {
        return states[(int) (n % states.length)];
    }

    /** The block before beat {@code n}. */
    int before(long n) {
        int l = states.length;
        return states[(int) ((n % l + l - 1) % l)];
    }

    @Nullable
    CompoundTag dataBefore(long n) {
        return data[(int) (n % data.length)];
    }

    /** The first seen beat at or after {@code tick}, or {@code last + 1} if none. */
    long firstAtOrAfter(long tick) {
        long lo = first;
        long hi = last + 1;
        while (lo < hi) {
            long mid = lo + (hi - lo) / 2;
            if (beatTick(mid) >= tick) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        return lo;
    }

    /** The last seen beat at or before {@code tick}, or {@code first - 1} if none. */
    long lastAtOrBefore(long tick) {
        return firstAtOrAfter(tick == Long.MAX_VALUE ? tick : tick + 1) - 1;
    }

    long firstTick() {
        return beatTick(first);
    }

    long lastTick() {
        return beatTick(last);
    }

    boolean seen() {
        return last >= first;
    }

    /** Ticks a beat may be off its prediction. */
    int tolerance(LoopFinder.Settings s) {
        return s.tolerance(period);
    }

    /** Whether a settled change at this block is beat {@code n}. */
    boolean matches(long n, long tick, int before, int after, int actor, int hash, LoopFinder.Settings s) {
        return before == before(n) && after == after(n) && actor == this.actor && hash == hashes[(int) (n % hashes.length)]
                && Math.abs(tick - beatTick(n)) <= tolerance(s);
    }

    /**
     * Beat {@code n} happened at {@code tick}. At the start of each cycle the period is measured again from the loop's
     * start, so a machine whose speed isn't a whole number of ticks stays in step.
     */
    void absorb(long n, long tick) {
        last = n;
        long cycles = n / states.length;
        if (n % states.length == 0 && cycles > 0) {
            double p = (tick - start) / (double) cycles;
            if (p > offsets[offsets.length - 1]) {
                period = p;
            }
        }
    }

    /** The part from {@code first} to {@code last}, alone (what a seal writes while the loop goes on in memory). */
    BlockLoop piece() {
        return new BlockLoop(pos, start, period, offsets, states, actor, data, first, last);
    }

    /** Written with palette indices made by {@code state} and {@code actor}. */
    CompoundTag save(java.util.function.IntUnaryOperator state, java.util.function.IntUnaryOperator actorIndex) {
        CompoundTag t = new CompoundTag();
        t.putInt("pos", pos);
        t.putLong("start", start);
        t.putDouble("period", period);
        t.putIntArray("offsets", offsets);
        int[] s = new int[states.length];
        for (int i = 0; i < s.length; i++) {
            s[i] = state.applyAsInt(states[i]);
        }
        t.putIntArray("states", s);
        t.putInt("actor", actorIndex.applyAsInt(actor));
        ListTag d = new ListTag();
        for (int i = 0; i < data.length; i++) {
            if (data[i] != null) {
                CompoundTag e = new CompoundTag();
                e.putInt("step", i);
                e.put("data", data[i]);
                d.add(e);
            }
        }
        t.put("data", d);
        t.putLong("first", first);
        t.putLong("last", last);
        return t;
    }

    /** Read back; states and actor stay the segment's palette indices. */
    static BlockLoop load(CompoundTag t) {
        int[] states = t.getIntArray("states");
        CompoundTag[] data = new CompoundTag[states.length];
        for (Tag e : t.getList("data", Tag.TAG_COMPOUND)) {
            int step = ((CompoundTag) e).getInt("step");
            if (step >= 0 && step < data.length) {
                data[step] = ((CompoundTag) e).getCompound("data");
            }
        }
        return new BlockLoop(t.getInt("pos"), t.getLong("start"), t.getDouble("period"), t.getIntArray("offsets"),
                states, t.getInt("actor"), data, t.getLong("first"), t.getLong("last"));
    }

    /** The same loop with its states and actor mapped to another palette. */
    BlockLoop remap(java.util.function.IntUnaryOperator state, java.util.function.IntUnaryOperator actorId) {
        int[] s = new int[states.length];
        for (int i = 0; i < s.length; i++) {
            s[i] = state.applyAsInt(states[i]);
        }
        return new BlockLoop(pos, start, period, offsets, s, actorId.applyAsInt(actor), data, first, last);
    }
}
