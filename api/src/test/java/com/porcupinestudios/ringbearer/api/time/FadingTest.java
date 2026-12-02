package com.porcupinestudios.ringbearer.api.time;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Half-life values (docs/plans/half-life-ores.md) and the played-time clock they age on. */
class FadingTest {
    private static final long HOUR = 72_000;

    @Test
    void theProposedTiersMatchThePlan() {
        Fading t1 = new Fading(12, 120, 10 * HOUR, 0, 1);
        Fading t2 = new Fading(4, 400, 4 * HOUR, 0, 1);
        Fading t3 = new Fading(0, 1500, 3 * HOUR / 2, 0, 1);
        long[][] table = {{0, 120, 400, 1500}, {10, 66, 74, 14}, {20, 39, 16, 0}, {100, 12, 4, 0}};
        for (long[] row : table) {
            long age = row[0] * HOUR;
            assertEquals(row[1], t1.units(age), "tier 1 at " + row[0] + " h");
            assertEquals(row[2], t2.units(age), "tier 2 at " + row[0] + " h");
            assertEquals(row[3], t3.units(age), "tier 3 at " + row[0] + " h");
        }
        // an older Age's ore is worth more until it is nearly spent: tier 3 over tier 2 for 4 hours, 2 over 1 for 10
        for (long h = 0; h <= 4; h++) {
            assertTrue(t3.value(h * HOUR) >= t2.value(h * HOUR), "tier 3 under tier 2 at " + h + " h");
        }
        for (long h = 0; h <= 10; h++) {
            assertTrue(t2.value(h * HOUR) >= t1.value(h * HOUR), "tier 2 under tier 1 at " + h + " h");
        }
    }

    @Test
    void deepTimeGrowsTowardsItsCap() {
        Fading song = new Fading(0, 0, 1, 5000, 348_000);
        assertEquals(0, song.units(0));
        assertEquals(235, song.units(-24_000), 5);
        assertEquals(1_900, song.units(-240_000), 30);
        assertTrue(song.units(-2_400_000) >= 4_950);
    }

    @Test
    void playedTimeStandsStillWhileNobodyIsOnline() {
        PlayedTime p = PlayedTime.of(List.of(new PlayedTime.Anchor(0, 0, true), new PlayedTime.Anchor(1000, 1000, false),
                new PlayedTime.Anchor(5000, 1000, true)));
        assertEquals(500, p.playedAt(500));
        assertEquals(1000, p.playedAt(3000));
        assertEquals(1500, p.playedAt(5500));
        assertEquals(-200, p.playedAt(-200));
        assertEquals(1000, p.upTo(4000).playedAt(6000));
    }
}
