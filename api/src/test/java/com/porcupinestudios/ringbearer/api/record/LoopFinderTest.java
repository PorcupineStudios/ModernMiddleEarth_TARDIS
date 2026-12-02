package com.porcupinestudios.ringbearer.api.record;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The recorder's loop finder: clocks, machines with uneven timing, and what must not count as a loop. */
class LoopFinderTest {
    private static final LoopFinder.Settings S = new LoopFinder.Settings(8, 3, 2, 0.05, 72_000);

    /** A block cycling through {@code states}, step k at {@code times(c, k)}, for {@code cycles} cycles. */
    private static LoopFinder.Seq cycle(int[] states, int cycles, java.util.function.LongBinaryOperator times,
            int actor, int cap) {
        LoopFinder.Seq q = new LoopFinder.Seq(cap);
        int prev = states[states.length - 1];
        for (int c = 0; c < cycles; c++) {
            for (int k = 0; k < states.length; k++) {
                q.push(times.applyAsLong(c, k), prev, states[k], actor, null, -1);
                prev = states[k];
            }
        }
        return q;
    }

    @Test
    void aRedstoneClockIsFoundAsItRuns() {
        // a lamp on at 0, off at 2, every 4 ticks
        LoopFinder.Seq q = new LoopFinder.Seq(S.window());
        int prev = 2;
        BlockLoop found = null;
        int pushed = 0;
        for (int c = 0; c < 10 && found == null; c++) {
            for (int k = 0; k < 2 && found == null; k++) {
                int now = k == 0 ? 1 : 2;
                q.push(100 + c * 4L + k * 2L, prev, now, 0, null, -1);
                prev = now;
                pushed++;
                found = LoopFinder.tail(q, S, 7);
            }
        }
        assertNotNull(found, "no loop after " + pushed + " changes");
        assertEquals(6, pushed, "found after three whole cycles");
        assertEquals(2, found.steps());
        assertEquals(4.0, found.period, 1e-9);
        assertEquals(100, found.beatTick(0));
        assertEquals(102, found.beatTick(1));
        assertEquals(122, found.beatTick(11));
        assertEquals(1, found.after(0));
        assertEquals(2, found.before(0));
    }

    @Test
    void aMachineWithUnevenTimingStaysInStepForHundredsOfCycles() {
        // a Create machine at a speed that makes a 13 1/3 tick cycle: 3 states, the rhythm rounded to whole ticks
        int[] states = {5, 6, 7};
        LoopFinder.Seq q = cycle(states, 300, (c, k) -> 1000 + Math.round(c * 40 / 3.0) + k * 4L, 3, 0);
        List<LoopFinder.Run> runs = LoopFinder.runs(q, S, 1);
        assertEquals(1, runs.size(), "one loop: " + runs);
        LoopFinder.Run run = runs.get(0);
        assertEquals(0, run.from());
        assertEquals(900, run.count());
        BlockLoop l = run.loop();
        assertEquals(40 / 3.0, l.period, 0.01);
        for (int n = 0; n < 900; n++) {
            assertTrue(Math.abs(l.beatTick(n) - q.t[n]) <= 1, "beat " + n + " at " + l.beatTick(n) + ", was " + q.t[n]);
        }
        // any moment: the last beat before it gives the block
        long moment = q.t[500] + 1;
        long n = l.lastAtOrBefore(moment);
        assertTrue(n >= 499 && n <= 501, "beat " + n);
        assertEquals(l.lastAtOrBefore(Long.MAX_VALUE), 899);
        assertEquals(l.firstAtOrAfter(Long.MIN_VALUE), 0);
    }

    @Test
    void someoneSteppingInEndsTheLoopAndANewOneStartsAfter() {
        int[] states = {1, 2};
        LoopFinder.Seq q = cycle(states, 10, (c, k) -> c * 10L + k * 5L, 0, 0);
        // a player sets the block to 9 and back at 103 and 104, then the clock goes on 20 ticks later
        q.push(103, 2, 9, 4, null, -1);
        q.push(104, 9, 2, 4, null, -1);
        LoopFinder.Seq more = cycle(states, 10, (c, k) -> 120 + c * 10L + k * 5L, 0, 0);
        for (int i = 0; i < more.n; i++) {
            q.push(more.t[i], more.before[i], more.after[i], more.actor[i], null, -1);
        }
        List<LoopFinder.Run> runs = LoopFinder.runs(q, S, 0);
        assertEquals(2, runs.size(), "runs: " + runs);
        assertEquals(20, runs.get(0).count());
        assertEquals(22, runs.get(1).from());
        assertEquals(20, runs.get(1).count());
    }

    @Test
    void whatIsNotALoop() {
        Random r = new Random(42);
        // random changes
        LoopFinder.Seq noise = new LoopFinder.Seq(0);
        int prev = 0;
        long t = 0;
        for (int i = 0; i < 400; i++) {
            int now = r.nextInt(5);
            if (now == prev) {
                now = (now + 1) % 5;
            }
            t += 1 + r.nextInt(30);
            noise.push(t, prev, now, 0, null, -1);
            prev = now;
        }
        assertTrue(LoopFinder.runs(noise, S, 0).isEmpty(), "noise made a loop");
        // the right states, but a rhythm that wanders (each cycle up to 8 ticks early or late, at random)
        long[] drift = new long[20];
        for (int c = 0; c < drift.length; c++) {
            drift[c] = r.nextInt(17) - 8;
        }
        LoopFinder.Seq wander = cycle(new int[] {1, 2}, 20, (c, k) -> c * 20L + k * 5L + drift[(int) c], 0, 0);
        // a few cycles may keep time by chance; any loop found keeps every beat it took within the tolerance, and
        // none runs on through the wandering
        for (LoopFinder.Run run : LoopFinder.runs(wander, S, 0)) {
            assertTrue(run.count() < 20, "a wandering rhythm made a long loop: " + run);
            for (int j = 0; j < run.count(); j++) {
                assertTrue(Math.abs(run.loop().beatTick(j) - wander.t[run.from() + j]) <= S.tolerance(
                        run.loop().period), "beat " + j + " off its time");
            }
        }
        // two cycles only: not enough to believe
        assertNull(LoopFinder.tail(cycle(new int[] {1, 2}, 2, (c, k) -> c * 4L + k * 2L, 0, S.window()), S, 0));
        // a change that isn't one (the block left as it was) breaks the chain
        LoopFinder.Seq gap = cycle(new int[] {1, 2}, 6, (c, k) -> c * 4L + k * 2L, 0, 0);
        gap.before[5] = 3; // something unseen happened before this change
        assertTrue(LoopFinder.runs(gap, S, 0).stream().noneMatch(run -> run.from() <= 5 && run.from() + run.count() > 5),
                "a run crossed the unseen change");
        // the same states with different block entity data each time round
        LoopFinder.Seq data = new LoopFinder.Seq(0);
        int p = 2;
        for (int c = 0; c < 6; c++) {
            for (int k = 0; k < 2; k++) {
                net.minecraft.nbt.CompoundTag d = new net.minecraft.nbt.CompoundTag();
                d.putInt("count", c);
                int now = k == 0 ? 1 : 2;
                data.push(c * 4L + k * 2L, p, now, 0, d, -1);
                p = now;
            }
        }
        assertTrue(LoopFinder.runs(data, S, 0).isEmpty(), "changing contents made a loop");
    }

    @Test
    void theShortestCycleWinsAndLongCyclesAreFound() {
        int[] eight = {1, 2, 3, 4, 5, 6, 7, 8};
        LoopFinder.Seq q = cycle(eight, 4, (c, k) -> c * 100L + k * 7L, 0, 0);
        List<LoopFinder.Run> runs = LoopFinder.runs(q, S, 0);
        assertEquals(1, runs.size());
        assertEquals(8, runs.get(0).loop().steps());
        LoopFinder.Seq two = cycle(new int[] {1, 2, 1, 2}, 4, (c, k) -> c * 8L + k * 2L, 0, 0);
        assertEquals(2, LoopFinder.runs(two, S, 0).get(0).loop().steps());
    }
}
