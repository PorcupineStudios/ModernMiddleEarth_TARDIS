package com.porcupinestudios.stormlight.weather.shelter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.IntBinaryOperator;
import org.junit.jupiter.api.Test;

/**
 * The storm shadow map's sweep on made-up ground (docs/plans/highstorm-shelter.md), with the default tuning: k 0.25,
 * wrap 1, skim 0.2 (skim_ratio 0.1). Ground is at 0 (top 0); "full shelter" for a standing body means the lee line
 * at least 1.9 (its middle 0.9 plus full_depth 1).
 */
final class LeeFieldTest {
    private static final LeeField.Params P = new LeeField.Params(0.25, 1, 0.2);
    private static final double FULL = 1.9;

    /** A field over chunks cx0..cx1, cz0..cz1 of the given tops, built in a shuffled order and settled. */
    private static LeeField field(IntBinaryOperator top, int cx0, int cx1, int cz0, int cz1, long seed) {
        LeeField f = new LeeField(P, (x, z) -> top.applyAsInt(x, z));
        List<int[]> order = new ArrayList<>();
        for (int cx = cx0; cx <= cx1; cx++) {
            for (int cz = cz0; cz <= cz1; cz++) {
                order.add(new int[] {cx, cz});
            }
        }
        Collections.shuffle(order, new Random(seed));
        for (int[] c : order) {
            f.build(c[0], c[1], tops(top, c[0], c[1]));
        }
        f.process(Integer.MAX_VALUE);
        assertEquals(0, f.pending());
        return f;
    }

    private static short[] tops(IntBinaryOperator top, int cx, int cz) {
        short[] t = new short[256];
        for (int lz = 0; lz < 16; lz++) {
            for (int lx = 0; lx < 16; lx++) {
                t[lz << 4 | lx] = (short) top.applyAsInt(cx * 16 + lx, cz * 16 + lz);
            }
        }
        return t;
    }

    @Test
    void flatGroundHasNoLee() {
        LeeField f = field((x, z) -> 0, -2, 2, -2, 2, 1);
        for (int x = -32; x < 32; x += 3) {
            assertEquals(0, f.lee(x, 5), 1e-6);
        }
    }

    @Test
    void aWideWallShelters() {
        // 4 high, 40 wide, one block thick at x = 40.
        LeeField f = field((x, z) -> x == 40 && z >= 0 && z < 40 ? 4 : 0, -2, 4, -1, 3, 2);
        assertEquals(4, f.lee(39, 20), 1e-6);
        int full = 0;
        int some = 0;
        for (int n = 1; n < 40; n++) {
            double lee = f.lee(40 - n, 20);
            if (lee >= FULL) {
                full = n;
            }
            if (lee > 0.9) {
                some = n;
            }
        }
        System.out.printf("4-high wide wall: full shelter %d blocks behind, some to %d%n", full, some);
        assertTrue(full >= 8 && full <= 10, "full shelter " + full);
        assertTrue(some >= 12 && some <= 14, "some shelter " + some);
        assertEquals(0, f.lee(41, 20), 1e-6, "the windward side");
    }

    @Test
    void aLonePillarShieldsLittle() {
        LeeField f = field((x, z) -> x == 40 && z == 20 ? 8 : 0, -1, 4, -1, 3, 3);
        assertEquals(8, f.lee(39, 20), 1e-6, "right behind it");
        assertTrue(f.lee(37, 20) <= 1.0, "three blocks behind: " + f.lee(37, 20));
    }

    @Test
    void aCraterIsShelteredWhenDeepEnoughForItsWidth() {
        // A ring of rim 3 blocks thick round a floor 100 across.
        for (int h : new int[] {8, 13}) {
            int rim = h;
            LeeField f = field((x, z) -> {
                double d = Math.hypot(x - 100, z - 100);
                return d >= 50 && d < 53 ? rim : 0;
            }, 0, 13, 0, 13, 4);
            double centre = f.lee(100, 100);
            System.out.printf("100-wide crater, rims %d: lee line at its middle %.2f%n", rim, centre);
            if (h == 13) {
                assertTrue(centre >= FULL, "a deep crater shelters its middle: " + centre);
                assertTrue(centre > f.lee(100, 160), "a crater beats the open plain outside it");
            } else {
                assertTrue(centre < FULL, "a shallow crater doesn't: " + centre);
            }
        }
    }

    @Test
    void changesSpreadAcrossChunksAndUndo() {
        int[] wall = {12};
        IntBinaryOperator top = (x, z) -> x == 15 && z >= 0 && z < 32 ? wall[0] : 0; // on a chunk's east edge
        LeeField f = field(top, -6, 1, -1, 2, 5);
        assertTrue(f.lee(-20, 10) > 2, "a 12-high wall shelters 35 blocks west, across chunks: " + f.lee(-20, 10));
        for (int z = 0; z < 32; z++) {
            f.topChanged(15, z, 0); // broken down
        }
        f.process(Integer.MAX_VALUE);
        for (int x = -90; x < 15; x += 7) {
            assertEquals(0, f.lee(x, 10), 1e-6, "lee left after the wall went, at x " + x);
        }
        for (int z = 0; z < 32; z++) {
            f.topChanged(15, z, 12);
        }
        f.process(Integer.MAX_VALUE);
        LeeField fresh = field(top, -6, 1, -1, 2, 6);
        for (int x = -90; x < 30; x += 5) {
            for (int z = -10; z < 40; z += 5) {
                assertEquals(fresh.lee(x, z), f.lee(x, z), 1e-5, "rebuilt by updates differs at " + x + ", " + z);
            }
        }
    }

    @Test
    void theOrderChunksLoadInDoesNotMatter() {
        Random r = new Random(7);
        int[][] h = new int[160][160];
        for (int i = 0; i < 200; i++) {
            int x0 = r.nextInt(150);
            int z0 = r.nextInt(150);
            int hh = 1 + r.nextInt(12);
            for (int x = x0; x < x0 + 1 + r.nextInt(8) && x < 160; x++) {
                for (int z = z0; z < z0 + 1 + r.nextInt(8) && z < 160; z++) {
                    h[x][z] = hh;
                }
            }
        }
        IntBinaryOperator top = (x, z) -> x >= 0 && x < 160 && z >= 0 && z < 160 ? h[x][z] : 0;
        LeeField a = field(top, -1, 10, -1, 10, 11);
        LeeField b = field(top, -1, 10, -1, 10, 12);
        for (int x = 0; x < 160; x += 3) {
            for (int z = 0; z < 160; z += 3) {
                assertEquals(a.lee(x, z), b.lee(x, z), 1e-5);
            }
        }
    }

    @Test
    void buildingIsCheap() {
        Random r = new Random(9);
        IntBinaryOperator top = (x, z) -> (int) (8 * Math.sin(x * 0.05) * Math.cos(z * 0.07) + ((x * 31 + z * 17) % 5));
        for (int warm = 0; warm < 3; warm++) {
            field(top, 0, 31, 0, 31, r.nextLong());
        }
        long t0 = System.nanoTime();
        LeeField f = field(top, 0, 31, 0, 31, r.nextLong());
        long ns = System.nanoTime() - t0;
        double perChunk = ns / 1e3 / 1024;
        System.out.printf("1024 chunks built and settled in %.1f ms: %.1f us a chunk, %.2f recomputes a chunk%n",
                ns / 1e6, perChunk, f.recomputes() / 1024.0);
        assertTrue(perChunk < 500, "too slow: " + perChunk + " us a chunk");
    }
}
