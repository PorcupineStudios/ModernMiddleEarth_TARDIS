package com.porcupinestudios.stormlight.weather.crem;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.stormlight.weather.shelter.LeeField;
import java.util.Random;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** Crem's arithmetic (docs/plans/crem.md) on made-up land. */
class CremRulesTest {
    private static final CremSettings S = CremSettings.of(new JsonObject());
    private static final int SIZE = 96;

    /** Rough land with a cliff, a ridge, boulders and pillars; flat outside the square. */
    private static int[] land(long seed) {
        Random rnd = new Random(seed);
        int[] top = new int[SIZE * SIZE];
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                top[z * SIZE + x] = 64 + (int) (2 * Math.sin(x * 0.2) + 2 * Math.cos(z * 0.15)) + (x > 70 ? 30 : 0);
            }
        }
        for (int n = 0; n < 60; n++) {
            int x0 = rnd.nextInt(SIZE - 8);
            int z0 = rnd.nextInt(SIZE - 8);
            int w = 1 + rnd.nextInt(8);
            int l = 1 + rnd.nextInt(8);
            int h = 1 + rnd.nextInt(9);
            for (int z = z0; z < z0 + l; z++) {
                for (int x = x0; x < x0 + w; x++) {
                    top[z * SIZE + x] += h;
                }
            }
        }
        return top;
    }

    private static CremRules.Ground ground(int[] top) {
        return (x, z) -> top[Math.clamp(z, 0, SIZE - 1) * SIZE + Math.clamp(x, 0, SIZE - 1)];
    }

    @Test
    void aBankIsACragsTail() {
        CremRules.Ground wall = (x, z) -> x == 20 ? 70 : 64;
        int last = 99;
        for (int x = 19; x >= 0; x--) {
            int end = CremRules.bankEnd(S, wall, x, 0);
            assertTrue(end <= last, "the bank rises away from the wall at " + x);
            last = end;
        }
        assertEquals(S.bankMax(), CremRules.bankEnd(S, wall, 19, 0));
        assertEquals(0, CremRules.bankEnd(S, wall, 4, 0), "the tail never ends");
        assertEquals(0, CremRules.bankEnd(S, wall, 21, 0), "a bank on the windward side");
        CremRules.Ground pillar = (x, z) -> x == 20 && z == 0 ? 80 : 64;
        assertEquals(0, CremRules.bankEnd(S, pillar, 19, 0), "a pillar holds a bank");
        CremRules.Ground step = (x, z) -> x >= 20 ? 65 : 64;
        assertEquals(0, CremRules.bankEnd(S, step, 19, 0), "every one-block step fills");
    }

    /** A bank stays under the storm shadow's edge as the map itself works it out, and leaves the land's shape. */
    @Test
    void banksStayInTheShadowAndDontFlatten() {
        for (int seed = 0; seed < 20; seed++) {
            int[] top = land(seed);
            LeeField f = new LeeField(new LeeField.Params(0.25, 1, 0.2), (x, z) -> ground(top).at(x, z));
            for (int cx = 0; cx < SIZE / 16; cx++) {
                for (int cz = 0; cz < SIZE / 16; cz++) {
                    short[] c = new short[256];
                    for (int i = 0; i < 256; i++) {
                        c[i] = (short) top[(cz * 16 + (i >> 4)) * SIZE + cx * 16 + (i & 15)];
                    }
                    f.build(cx, cz, c);
                }
            }
            f.process(Integer.MAX_VALUE);
            int raised = 0;
            for (int z = 0; z < SIZE; z++) {
                for (int x = 0; x < SIZE; x++) {
                    int end = CremRules.bankEnd(S, ground(top), x, z);
                    int h = top[z * SIZE + x] + end;
                    assertTrue(end <= S.bankMax());
                    if (end > 0) {
                        raised++;
                        assertTrue(h <= f.lee(x, z) + 1e-3, "seed " + seed + " " + x + "," + z + ": bank to " + h
                                + " over the lee line " + f.lee(x, z));
                    }
                }
            }
            assertTrue(raised > 0 && raised < SIZE * SIZE / 2, raised + " columns raised");
        }
    }

    /** Every column's bank takes its turn once in {@code bank_storms}, whatever numbers the storms carry. */
    @Test
    void banksGrowAtTheirRate() {
        for (long from : new long[] {-50, 0, 12345, Long.MIN_VALUE / 2}) {
            for (int d = 1; d <= CremRules.REACH; d++) {
                int n = 0;
                for (long k = from; k < from + 3L * S.bankStorms(); k++) {
                    n += CremRules.bankGrows(S, k, d) ? 1 : 0;
                }
                assertEquals(3, n, "distance " + d + " from storm " + from);
            }
        }
    }

    /** Soft crem breathes: it settles instead of piling up, bare at the shadow's edge and thick deep in it. */
    @Test
    void softCremSettles() {
        assertEquals(0, CremRules.hold(S, 0));
        int[] settled = new int[7];
        for (int depth = 0; depth < 7; depth++) {
            int hold = CremRules.hold(S, depth);
            int level = 0;
            for (int storm = 0; storm < S.settleStorms(); storm++) {
                level = Math.max(0, CremRules.storm(S, level, hold) - S.thin());
            }
            settled[depth] = level;
            assertEquals(level, Math.max(0, CremRules.storm(S, level, hold) - S.thin()), "still changing");
            assertTrue(depth == 0 || level >= settled[depth - 1]);
        }
        assertArrayEquals(new int[] {0, settled[1], settled[2]}, new int[] {settled[0], settled[1], settled[2]});
        assertTrue(settled[1] < S.lockLevel() && settled[6] >= S.lockLevel());
    }

    @Test
    void aCoatSurvivesSavingAndSending() {
        CremCoat c = new CremCoat();
        c.time = 1234567890123L;
        c.banked = 77;
        c.lastStorm = -42;
        c.thinned = 2;
        Random rnd = new Random(5);
        for (int i = 0; i < 500; i++) {
            c.blocks.put(CremCoat.key(rnd.nextInt(16), rnd.nextInt(512) - 64, rnd.nextInt(16)),
                    CremCoat.value(1 + rnd.nextInt(15), 1 + rnd.nextInt(63)));
        }
        var json = CremCoat.CODEC.encodeStart(JsonOps.INSTANCE, c).getOrThrow();
        CremCoat back = CremCoat.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(c.blocks, back.blocks);
        assertEquals(c.time, back.time);
        assertEquals(c.banked, back.banked);
        assertEquals(c.lastStorm, back.lastStorm);
        assertEquals(c.thinned, back.thinned);
        assertEquals(-64, CremCoat.keyY(CremCoat.key(3, -64, 9)));
        short v = CremCoat.value(15, 1 << Direction.EAST.get3DDataValue());
        assertTrue(CremCoat.coats(v, Direction.EAST) && !CremCoat.coats(v, Direction.UP));
    }
}
