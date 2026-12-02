package com.porcupinestudios.ringbearer.api.time;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The clock and the day model: pure math, so every case is checked here without a game. */
class ChronologyTest {
    private static final DayModel MIDDLE_EARTH = new DayModel(48000, 0, 365, 0, 52, 23.44, 0.08, 0.92);
    private static final DayModel SWINGING = new DayModel(48000, 0.25, 365, 10, 52, 23.44, 0.08, 0.92);

    @Test
    void vanillaClockIsGameTime() {
        Chronology.Anchor a = new Chronology.Anchor(1000, 5000, true, DayModel.VANILLA);
        assertEquals(5000 + 777, Chronology.advance(a, 1777));
        assertEquals(5000 - 300, Chronology.advance(a, 700)); // counted back before the anchor
    }

    @Test
    void middleEarthDayLasts48000Ticks() {
        Chronology.Anchor a = new Chronology.Anchor(0, 0, true, MIDDLE_EARTH);
        assertEquals(0, Chronology.advance(a, 1));
        assertEquals(1, Chronology.advance(a, 2));
        assertEquals(24000, Chronology.advance(a, 48000));
        assertEquals(24000 * 10, Chronology.advance(a, 480000));
    }

    @Test
    void anAnchorReadsItsOwnDayTimeExactly() {
        for (long d : new long[] {0, 1, 7, 12345, 23999, 24000, 1_000_003, -5}) {
            Chronology.Anchor a = new Chronology.Anchor(500, d, true, SWINGING);
            assertEquals(d, Chronology.advance(a, 500), "anchor at " + d);
        }
    }

    @Test
    void swingingDaysAddUpOverAYearAndNeverRunBackwards() {
        long year = 0;
        for (int i = 0; i < 365; i++) {
            year += SWINGING.ticksForDay(i);
        }
        assertEquals(year, Chronology.dayStart(SWINGING, 365), "a year of days");
        assertEquals(year * 3, Chronology.dayStart(SWINGING, 3 * 365));
        assertEquals(-year, Chronology.dayStart(SWINGING, -365));
        int longest = 0;
        int shortest = Integer.MAX_VALUE;
        for (int i = 0; i < 365; i++) {
            longest = Math.max(longest, SWINGING.ticksForDay(i));
            shortest = Math.min(shortest, SWINGING.ticksForDay(i));
        }
        assertTrue(longest >= 59000 && shortest <= 37000, "summer " + longest + ", winter " + shortest);
        Chronology.Anchor a = new Chronology.Anchor(0, 0, true, SWINGING);
        long prev = Long.MIN_VALUE;
        for (long g = -100_000; g < 3 * year; g += 997) {
            long d = Chronology.advance(a, g);
            assertTrue(d >= prev, "ran back at " + g);
            prev = d;
        }
        assertEquals(365L * 24000 * 2, Chronology.advance(a, 2 * year), "two years of game ticks are two years");
    }

    @Test
    void ticksAndClockAreInverse() {
        for (DayModel m : new DayModel[] {DayModel.VANILLA, MIDDLE_EARTH, SWINGING}) {
            for (long c = -50_000; c < 30_000_000; c += 12_347) {
                long t = Chronology.ticksTo(m, c);
                long back = Chronology.clockAt(m, t);
                assertTrue(back <= c && c - back <= 1, m + " at " + c + " gave " + back);
            }
        }
    }

    @Test
    void anchorsStopJumpAndStart() {
        Chronology c = Chronology.of(List.of(
                new Chronology.Anchor(0, 0, true, DayModel.VANILLA),
                new Chronology.Anchor(1000, 1000, false, DayModel.VANILLA), // daylight rule off
                new Chronology.Anchor(2000, 50_000, true, DayModel.VANILLA), // /time set, rule on
                new Chronology.Anchor(3000, 51_000, true, MIDDLE_EARTH))); // day length changed
        assertEquals(500, c.dayTimeAt(500, null));
        assertEquals(1000, c.dayTimeAt(1500, null));
        assertEquals(50_500, c.dayTimeAt(2500, null));
        assertEquals(51_500, c.dayTimeAt(4000, null));
        assertEquals(-10, c.dayTimeAt(-10, null));
        assertTrue(!c.runningAt(1500, true) && c.runningAt(2500, false));
        assertEquals(2, c.upTo(1500).anchors().size());
    }

    @Test
    void daylightFollowsTheSeasonAndTheSunKeepsNoon() {
        double winter = MIDDLE_EARTH.daylight(0);
        double summer = MIDDLE_EARTH.daylight(0.5);
        assertTrue(winter > 0.29 && winter < 0.35, "midwinter daylight " + winter); // Oxford: 7.7 h
        assertTrue(summer > 0.66 && summer < 0.72, "midsummer daylight " + summer); // Oxford: 16.6 h
        assertEquals(0.5, DayModel.VANILLA.daylight(0.3));
        for (long day = 0; day < 365; day += 30) {
            long base = day * 24000;
            assertEquals(base + 6000, MIDDLE_EARTH.warp(base + 6000), 1e-6, "noon moved on day " + day);
            assertEquals(base + 18000, MIDDLE_EARTH.warp(base + 18000), 1e-6, "midnight moved on day " + day);
            double prev = MIDDLE_EARTH.warp(base);
            for (long t = base + 10; t < base + 24000; t += 10) { // continuous: no step over 10 ticks of sky
                double w = MIDDLE_EARTH.warp(t);
                assertTrue(w >= prev - 1e-9 && w - prev < 40, "jump at " + t + ": " + prev + " to " + w);
                prev = w;
            }
            long rise = MIDDLE_EARTH.sunrise(base);
            assertEquals(DayModel.sunAngle(0), DayModel.sunAngle(MIDDLE_EARTH.warp(rise)), 0.002, "sunrise on day " + day);
        }
        assertEquals(DayModel.sunAngle(1234), DayModel.sunAngle(DayModel.VANILLA.warp(1234)));
    }

    @Test
    void aCalendarTimeFindsItsGameTick() {
        Chronology c = Chronology.of(List.of(
                new Chronology.Anchor(0, 0, true, MIDDLE_EARTH),
                new Chronology.Anchor(100_000, 200_000, true, MIDDLE_EARTH))); // a jump forward (slept)
        assertEquals(2000, c.gameTimeAt(1000, 500_000, null)); // half speed: day time 1000 at tick 2000
        assertEquals(100_000 + 2000, c.gameTimeAt(201_000, 500_000, null));
        // a day time skipped by the jump: the last tick the clock read less, just before it
        assertEquals(99_999, c.gameTimeAt(150_000, 500_000, null));
        Chronology.Anchor a = c.anchorAt(400_000);
        for (long g = 100_000; g < 400_000; g += 3331) {
            long d = c.dayTimeAt(g, null);
            long back = c.gameTimeAt(d, 500_000, null);
            assertEquals(d, c.dayTimeAt(back, null), "tick " + g);
        }
        assertTrue(a != null);
    }
}
