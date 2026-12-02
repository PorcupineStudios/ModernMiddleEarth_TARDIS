package com.porcupinestudios.ringbearer.api.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How a world's days and years run: a pure function of the day time (vanilla's clock, {@value #CLOCK} a day), so
 * nothing about the sky, the date or the season is ever stored. Asked on both sides (the server sends it to clients).
 *
 * <ul>
 * <li>{@code dayTicks}: game ticks a whole day lasts (vanilla 24000, Middle-earth 48000). The day time still counts
 * {@value #CLOCK} a day, so beds, the moon and every mod reading {@code getDayTime() % 24000} keep working.</li>
 * <li>{@code daySwing}: how much longer a whole day is at midsummer and shorter at midwinter (0.1 = 10%); 0 keeps
 * every day {@code dayTicks} long. Each day's length is fixed for that day ({@link #ticksForDay}).</li>
 * <li>{@code yearDays}, {@code dayOffset}: days in a calendar year (0 = no seasons) and which calendar day day time 0
 * is; the year runs from midwinter ({@link #yearFraction}), as {@code provider.Season} does.</li>
 * <li>{@code latitude}, {@code tilt}: where the sun is seen from, in degrees (NaN = vanilla's even day and night).
 * The share of daylight follows the season as on Earth ({@link #daylight}); the sun is warped so it rises later and
 * sets earlier in winter ({@link #warp}), noon and midnight stay put.</li>
 * <li>{@code minDaylight}, {@code maxDaylight}: bounds on that share (no endless polar day or night).</li>
 * </ul>
 *
 * Every method is deterministic ({@link StrictMath}), so server, client and a replay agree to the tick.
 */
public record DayModel(int dayTicks, double daySwing, int yearDays, long dayOffset, double latitude, double tilt,
        double minDaylight, double maxDaylight) {
    /** Day time units in one day, whatever its length in game ticks. */
    public static final int CLOCK = 24000;
    /** Vanilla: 24000 ticks a day, no year, even day and night. */
    public static final DayModel VANILLA = new DayModel(CLOCK, 0, 0, 0, Double.NaN, 23.44, 0.08, 0.92);

    public static final Codec<DayModel> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("day_ticks", CLOCK).forGetter(DayModel::dayTicks),
            Codec.doubleRange(0, 0.9).optionalFieldOf("day_swing", 0.0).forGetter(DayModel::daySwing),
            Codec.intRange(0, 100_000).optionalFieldOf("year_days", 0).forGetter(DayModel::yearDays),
            Codec.LONG.optionalFieldOf("day_offset", 0L).forGetter(DayModel::dayOffset),
            Codec.DOUBLE.optionalFieldOf("latitude", Double.NaN).forGetter(DayModel::latitude),
            Codec.DOUBLE.optionalFieldOf("tilt", 23.44).forGetter(DayModel::tilt),
            Codec.doubleRange(0.01, 0.5).optionalFieldOf("min_daylight", 0.08).forGetter(DayModel::minDaylight),
            Codec.doubleRange(0.5, 0.99).optionalFieldOf("max_daylight", 0.92).forGetter(DayModel::maxDaylight))
            .apply(i, DayModel::new));

    public DayModel {
        dayTicks = Math.max(1, dayTicks);
        daySwing = Math.max(0, Math.min(0.9, daySwing));
        yearDays = Math.max(0, yearDays);
    }

    /** Whether every day lasts the same number of ticks (then the clock is a straight line). */
    public boolean evenDays() {
        return daySwing == 0 || yearDays == 0;
    }

    /** Whether the sun's day is warped by the season (a latitude is set and there is a year). */
    public boolean warped() {
        return !Double.isNaN(latitude) && yearDays > 0;
    }

    /** The day number of a day time (day time 0 to 23999 is day 0; negative before). */
    public static long day(long dayTime) {
        return Math.floorDiv(dayTime, CLOCK);
    }

    /**
     * How far through the year a day time is, 0-1 from midwinter (0.5 midsummer); 0.5 when there is no year, so a
     * world without seasons sits in an endless midsummer, as {@code Season.NONE} does.
     */
    public double yearFraction(long dayTime) {
        if (yearDays == 0) {
            return 0.5;
        }
        double days = (double) Math.floorMod(dayTime, (long) CLOCK * yearDays) / CLOCK
                + Math.floorMod(dayOffset, yearDays);
        double y = days / yearDays;
        return y - StrictMath.floor(y);
    }

    /** Game ticks the day holding day time {@code day * 24000} lasts. */
    public int ticksForDay(long day) {
        if (evenDays()) {
            return dayTicks;
        }
        double summer = -StrictMath.cos(2 * StrictMath.PI * yearFraction(day * CLOCK + CLOCK / 2));
        return (int) Math.max(1, StrictMath.round(dayTicks * (1 + daySwing * summer)));
    }

    /** The day time units a game tick moves the clock on that day (vanilla 1; Middle-earth 0.5). */
    public double clockPerTick(long day) {
        return (double) CLOCK / ticksForDay(day);
    }

    /** The share of the day the sun is up at that point of the year (0.5 when not warped). */
    public double daylight(double yearFraction) {
        if (!warped()) {
            return 0.5;
        }
        double decl = StrictMath.toRadians(-tilt * StrictMath.cos(2 * StrictMath.PI * yearFraction));
        double c = -StrictMath.tan(StrictMath.toRadians(latitude)) * StrictMath.tan(decl);
        double share = StrictMath.acos(Math.max(-1, Math.min(1, c))) / StrictMath.PI;
        return Math.max(minDaylight, Math.min(maxDaylight, share));
    }

    /**
     * The day time the sun's position follows: vanilla's even day (sunrise at 0, noon 6000, sunset 12000, midnight
     * 18000) warped so the day lasts {@link #daylight} of it; noon and midnight stay where they are. Give it to
     * {@code DimensionType.timeOfDay} for the sky and the light level.
     */
    public double warp(long dayTime) {
        if (!warped()) {
            return dayTime;
        }
        double s = daylight(yearFraction(dayTime));
        long day = day(dayTime);
        double f = (double) Math.floorMod(dayTime, CLOCK) / CLOCK; // 0 sunrise (even), 0.25 noon, 0.75 midnight
        double d = f - 0.25;
        boolean tomorrow = d > 0.5; // late in a summer day: tomorrow's sun is already up
        if (tomorrow) {
            d -= 1;
        }
        double out;
        if (Math.abs(d) <= s / 2) { // the sun is up: its half of the sky is crossed in s of the day
            out = 0.25 + d * (0.5 / s) + (tomorrow ? 1 : 0);
        } else { // night: the other half in 1 - s
            double n = f - 0.75;
            boolean beforeDawn = n < -0.5; // the small hours belong to the night that began yesterday
            if (beforeDawn) {
                n += 1;
            }
            out = 0.75 + n * (0.5 / (1 - s)) - (beforeDawn ? 1 : 0);
        }
        return day * (double) CLOCK + out * CLOCK;
    }

    /**
     * The day time the sun rises on the day holding {@code dayTime}: where vanilla's day starts (day time 0, when
     * sleepers wake), moved by the season.
     */
    public long sunrise(long dayTime) {
        double s = daylight(yearFraction(dayTime));
        return day(dayTime) * CLOCK + StrictMath.round((0.25 - s / 2) * CLOCK);
    }

    /** Vanilla's sun angle (0 noon, 0.25 sunset, 0.5 midnight) for a warped day time, as {@code DimensionType} works it. */
    public static float sunAngle(double warpedDayTime) {
        double d0 = warpedDayTime / CLOCK - 0.25;
        d0 -= StrictMath.floor(d0);
        double d1 = 0.5 - StrictMath.cos(d0 * StrictMath.PI) / 2.0;
        return (float) (d0 * 2.0 + d1) / 3.0F;
    }
}
