package com.porcupinestudios.ringbearer.api.record;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.nbt.CompoundTag;

/**
 * The newest changes of one region (32 x 32 chunks) of one dimension, in memory as plain arrays (about 20 bytes a
 * change, no objects per change) until they are sealed into a segment file. Position inside the region is packed
 * into an int ({@link #pack}); block states and actors are ids into {@link BlockLog}'s shared palettes.
 *
 * <p>Changes to the same block in the same tick are merged into one (first before, last after); so are changes by
 * nothing in particular (water spreading, crops growing, leaves decaying) within {@code mergeTicks}, the record taking
 * the later tick. A merged change that ends where it began is dropped.
 *
 * <p>Loops ({@link BlockLoop}): blocks found changing in a cycle. {@code open} ones are still running (their changes
 * are taken by the loop, not recorded); {@code closed} ones wait to be sealed. {@code tracks} are the blocks watched
 * for a cycle. Sealing clears the records and the closed loops; open loops and tracks stay.
 */
final class RegionLog {
    final LongArrayList ticks = new LongArrayList();
    final IntArrayList positions = new IntArrayList();
    final IntArrayList befores = new IntArrayList();
    final IntArrayList afters = new IntArrayList();
    final IntArrayList actors = new IntArrayList();
    /** Block entity data before a change, by record index (only changes that had one). */
    final Int2ObjectOpenHashMap<CompoundTag> data = new Int2ObjectOpenHashMap<>();
    /** The newest record at each position, for merging. */
    private final Long2IntOpenHashMap newest = new Long2IntOpenHashMap();
    int live;
    final Int2ObjectOpenHashMap<BlockLoop> open = new Int2ObjectOpenHashMap<>();
    final java.util.List<BlockLoop> closed = new java.util.ArrayList<>();
    final Int2ObjectOpenHashMap<LoopFinder.Seq> tracks = new Int2ObjectOpenHashMap<>();
    /** Records there were when the sweep last looked for loops among them. */
    int sweptAt;

    RegionLog() {
        newest.defaultReturnValue(-1);
    }

    /** x, z inside the region (0-511) and y (-2048 to 2047) in one int. */
    static int pack(int x, int y, int z) {
        return ((x & 511) << 21) | ((z & 511) << 12) | ((y + 2048) & 4095);
    }

    static int x(int packed) {
        return packed >>> 21 & 511;
    }

    static int z(int packed) {
        return packed >>> 12 & 511;
    }

    static int y(int packed) {
        return (packed & 4095) - 2048;
    }

    int size() {
        return ticks.size();
    }

    /** Adds a change, merging it with the last one at that position when the rules allow. */
    void add(long tick, int pos, int before, int after, int actor, CompoundTag beforeData, long mergeTicks) {
        int i = newest.get(pos);
        if (i >= 0 && actors.getInt(i) >= 0) {
            long t = ticks.getLong(i);
            boolean sameTick = t == tick;
            boolean natural = actors.getInt(i) == BlockLog.NATURAL_ID && actor == BlockLog.NATURAL_ID
                    && tick - t <= mergeTicks;
            if (sameTick || natural) {
                afters.set(i, after);
                ticks.set(i, tick);
                if (actor != BlockLog.NATURAL_ID) {
                    actors.set(i, actor);
                }
                if (befores.getInt(i) == after && !data.containsKey(i)) {
                    actors.set(i, -1); // back where it began: nothing happened
                    newest.remove(pos);
                    live--;
                }
                return;
            }
        }
        int n = ticks.size();
        ticks.add(tick);
        positions.add(pos);
        befores.add(before);
        afters.add(after);
        actors.add(actor);
        if (beforeData != null) {
            data.put(n, beforeData);
        }
        newest.put(pos, n);
        live++;
    }

    /** The tick of the newest change kept at a position, or {@link Long#MIN_VALUE}. */
    long lastTick(int pos) {
        int i = newest.get(pos);
        return i >= 0 && actors.getInt(i) >= 0 ? ticks.getLong(i) : Long.MIN_VALUE;
    }

    /** Names who made the newest change at a position this tick (events learn the actor after the change). */
    boolean claim(long tick, int pos, int actor) {
        int i = newest.get(pos);
        if (i >= 0 && ticks.getLong(i) == tick && actors.getInt(i) >= 0) {
            actors.set(i, actor);
            return true;
        }
        return false;
    }

    /**
     * A loop was found at {@code pos} starting at {@code start}: its own changes are dropped from the records. One
     * merged natural change that began before the loop (water, then a clock) is kept instead, ending in the loop's
     * first state just before the loop starts.
     */
    void dropFrom(int pos, long start, int loopBefore) {
        it.unimi.dsi.fastutil.ints.IntArrayList found = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (int i = 0; i < size(); i++) {
            if (positions.getInt(i) == pos && actors.getInt(i) >= 0 && ticks.getLong(i) >= start) {
                found.add(i);
            }
        }
        if (found.size() == 1 && actors.getInt(found.getInt(0)) == BlockLog.NATURAL_ID
                && befores.getInt(found.getInt(0)) != loopBefore) {
            int i = found.getInt(0);
            ticks.set(i, start - 1);
            afters.set(i, loopBefore);
        } else {
            for (int i : found) {
                kill(i);
            }
        }
        newest.remove(pos);
    }

    /** Forgets record {@code i} (the sweep folded it into a loop). */
    void kill(int i) {
        if (actors.getInt(i) >= 0) {
            actors.set(i, -1);
            live--;
            if (newest.get(positions.getInt(i)) == i) {
                newest.remove(positions.getInt(i));
            }
        }
    }

    /** Whether there is anything to seal. */
    boolean hasWork() {
        if (live > 0 || !closed.isEmpty()) {
            return true;
        }
        for (BlockLoop l : open.values()) {
            if (l.seen()) {
                return true;
            }
        }
        return false;
    }

    /** Nothing left to keep in memory (the region may be dropped). */
    boolean idle() {
        return live == 0 && closed.isEmpty() && open.isEmpty() && tracks.isEmpty();
    }

    void clear() {
        ticks.clear();
        positions.clear();
        befores.clear();
        afters.clear();
        actors.clear();
        data.clear();
        newest.clear();
        live = 0;
        closed.clear();
        sweptAt = 0;
    }
}
