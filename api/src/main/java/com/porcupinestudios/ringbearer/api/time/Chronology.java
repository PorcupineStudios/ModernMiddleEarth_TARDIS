package com.porcupinestudios.ringbearer.api.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The day time of every game tick, past, present or future, from a handful of anchors: between two anchors the clock
 * runs by its {@link DayModel} (or stands still), so the date and time of day of any tick are worked out, never
 * stored. An anchor is written only where the clock jumps ({@code /time set}, sleeping through the night), stops or
 * starts (the daylight rule), or its model changes (a new day length). Immutable; thread-safe.
 */
public final class Chronology {
    /**
     * The clock from {@code gameTime} on: it reads {@code dayTime} then, and runs by {@code model} while
     * {@code running}.
     */
    public record Anchor(long gameTime, long dayTime, boolean running, DayModel model) {
        public static final Codec<Anchor> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("game_time").forGetter(Anchor::gameTime),
                Codec.LONG.fieldOf("day_time").forGetter(Anchor::dayTime),
                Codec.BOOL.fieldOf("running").forGetter(Anchor::running),
                DayModel.CODEC.fieldOf("model").forGetter(Anchor::model))
                .apply(i, Anchor::new));
    }

    public static final Chronology EMPTY = new Chronology(List.of());

    private final List<Anchor> anchors;

    private Chronology(List<Anchor> sorted) {
        this.anchors = sorted;
    }

    /** A chronology of these anchors (any order; for one game time the last given wins). */
    public static Chronology of(List<Anchor> anchors) {
        List<Anchor> sorted = new ArrayList<>(anchors);
        sorted.sort((a, b) -> Long.compare(a.gameTime(), b.gameTime())); // stable: equal times keep their order
        List<Anchor> out = new ArrayList<>();
        for (Anchor a : sorted) {
            if (!out.isEmpty() && out.get(out.size() - 1).gameTime() == a.gameTime()) {
                out.set(out.size() - 1, a);
            } else {
                out.add(a);
            }
        }
        return new Chronology(Collections.unmodifiableList(out));
    }

    public List<Anchor> anchors() {
        return anchors;
    }

    public boolean isEmpty() {
        return anchors.isEmpty();
    }

    /** This chronology with one more anchor (replacing one at the same game time). */
    public Chronology with(Anchor anchor) {
        List<Anchor> list = new ArrayList<>(anchors);
        list.add(anchor);
        return of(list);
    }

    /** Only the anchors at or before {@code gameTime} (the world was rewound to it). */
    public Chronology upTo(long gameTime) {
        List<Anchor> list = new ArrayList<>();
        for (Anchor a : anchors) {
            if (a.gameTime() <= gameTime) {
                list.add(a);
            }
        }
        return new Chronology(Collections.unmodifiableList(list));
    }

    /**
     * The anchor in force at a game time: the last at or before it; before the first, the first (the clock is
     * counted back as if it had always run); null when there are none.
     */
    public Anchor anchorAt(long gameTime) {
        if (anchors.isEmpty()) {
            return null;
        }
        int lo = 0;
        int hi = anchors.size() - 1;
        int best = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (anchors.get(mid).gameTime() <= gameTime) {
                best = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return anchors.get(Math.max(0, best));
    }

    /** The last anchor, or null. */
    public Anchor last() {
        return anchors.isEmpty() ? null : anchors.get(anchors.size() - 1);
    }

    /** The day time at a game tick; {@code fallback} (and its game time) gives the clock when there are no anchors. */
    public long dayTimeAt(long gameTime, Anchor fallback) {
        Anchor a = anchorAt(gameTime);
        return advance(a == null ? fallback : a, gameTime);
    }

    /** Whether the clock was running at a game tick. */
    public boolean runningAt(long gameTime, boolean fallback) {
        Anchor a = anchorAt(gameTime);
        return a == null ? fallback : a.running() || gameTime < a.gameTime();
    }

    /**
     * The first game tick at or before {@code latest} whose day time is {@code dayTime} or earlier: the moment the
     * clock read that time ("three days ago" on the calendar, whatever the days' lengths). Searches the anchors
     * newest first; before the first anchor the clock is counted back as if it had always run. {@code fallback}
     * stands in when there are no anchors.
     */
    public long gameTimeAt(long dayTime, long latest, Anchor fallback) {
        List<Anchor> list = anchors.isEmpty() ? List.of(fallback) : anchors;
        for (int i = list.size() - 1; i >= 0; i--) {
            Anchor a = list.get(i);
            long end = i + 1 < list.size() ? list.get(i + 1).gameTime() - 1 : latest;
            end = Math.min(end, latest);
            if (end < a.gameTime() && i > 0) {
                continue;
            }
            if (!a.running()) {
                if (a.dayTime() <= dayTime && end >= a.gameTime()) {
                    return end; // the clock stood at or before it all through this stretch
                }
                continue;
            }
            long g = a.gameTime() + ticksTo(a.model(), dayTime) - ticksTo(a.model(), a.dayTime());
            if (g >= a.gameTime() || i == 0) {
                return Math.min(g, end);
            }
        }
        return Long.MIN_VALUE;
    }

    /** The day time an anchor's clock reads at a game time (counted back before the anchor, as if running). */
    public static long advance(Anchor a, long gameTime) {
        long dt = gameTime - a.gameTime();
        if (dt == 0 || (!a.running() && dt > 0)) {
            return a.dayTime();
        }
        DayModel m = a.model();
        if (m.evenDays() && m.dayTicks() == DayModel.CLOCK) { // vanilla: the clock is game time
            return a.dayTime() + dt;
        }
        long t0 = ticksTo(m, a.dayTime());
        return a.dayTime() + clockAt(m, t0 + dt) - clockAt(m, t0);
    }

    // ---------------------------------------------------------------- the clock as game ticks since day time 0

    /** Game ticks from day time 0 to {@code dayTime} under a model (negative before it). */
    public static long ticksTo(DayModel m, long dayTime) {
        long day = DayModel.day(dayTime);
        long in = Math.floorMod(dayTime, DayModel.CLOCK);
        return dayStart(m, day) + Math.floorDiv(in * m.ticksForDay(day), DayModel.CLOCK);
    }

    /** The day time {@code ticks} game ticks after day time 0 (the inverse of {@link #ticksTo}, rounded down). */
    public static long clockAt(DayModel m, long ticks) {
        long day = dayOfTicks(m, ticks);
        long in = ticks - dayStart(m, day);
        return day * DayModel.CLOCK + Math.floorDiv(in * DayModel.CLOCK, m.ticksForDay(day));
    }

    /** Game ticks from day time 0 to the start of day {@code day}. */
    static long dayStart(DayModel m, long day) {
        if (m.evenDays()) {
            return day * m.dayTicks();
        }
        Year y = Year.of(m);
        return y.cumulative(day + y.offset) - y.cumulative(y.offset);
    }

    /** The day that holds game tick {@code ticks} (counted from day time 0). */
    static long dayOfTicks(DayModel m, long ticks) {
        if (m.evenDays()) {
            return Math.floorDiv(ticks, m.dayTicks());
        }
        Year y = Year.of(m);
        return y.dayAt(ticks + y.cumulative(y.offset)) - y.offset;
    }

    /**
     * One year of day lengths as running sums, for a model whose days differ: {@code yearDays + 1} longs, built once
     * per model and shared (a few KB), so any tick's date is a division and a binary search, never a loop over days.
     */
    private record Year(long[] prefix, long total, long offset, int days) {
        private static final Map<DayModel, Year> CACHE = new ConcurrentHashMap<>();

        static Year of(DayModel m) {
            return CACHE.computeIfAbsent(m, Year::build);
        }

        private static Year build(DayModel m) {
            int n = m.yearDays();
            long offset = Math.floorMod(m.dayOffset(), n);
            long[] prefix = new long[n + 1];
            for (int i = 0; i < n; i++) { // calendar day i of the year: day number i - offset
                prefix[i + 1] = prefix[i] + m.ticksForDay(i - offset);
            }
            return new Year(prefix, prefix[n], offset, n);
        }

        /** Ticks from calendar day 0 of year 0 to the start of calendar day {@code c} (any sign). */
        long cumulative(long c) {
            return Math.floorDiv(c, days) * total + prefix[(int) Math.floorMod(c, days)];
        }

        /** The calendar day holding tick {@code t} counted from calendar day 0 of year 0. */
        long dayAt(long t) {
            long year = Math.floorDiv(t, total);
            long rem = t - year * total;
            int lo = 0;
            int hi = days - 1;
            while (lo < hi) { // the last i with prefix[i] <= rem
                int mid = (lo + hi + 1) >>> 1;
                if (prefix[mid] <= rem) {
                    lo = mid;
                } else {
                    hi = mid - 1;
                }
            }
            return year * days + lo;
        }
    }
}
