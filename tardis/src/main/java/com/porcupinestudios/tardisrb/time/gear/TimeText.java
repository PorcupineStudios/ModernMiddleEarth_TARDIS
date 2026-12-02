package com.porcupinestudios.tardisrb.time.gear;

import com.porcupinestudios.ringbearer.api.time.DayModel;
import net.minecraft.network.chat.Component;

/** Moments and spans of time as players read them (the server's messages and the time screens share these). */
public final class TimeText {
    private TimeText() {}

    /** A clock reading: "Day 12, 14:05" (the clock's day starts at 06:00, as Minecraft's does). */
    public static Component stamp(long dayTime) {
        long day = Math.floorDiv(dayTime, DayModel.CLOCK) + 1;
        long in = Math.floorMod(dayTime, DayModel.CLOCK);
        int hour = (int) ((in / 1000 + 6) % 24);
        int min = (int) (in % 1000 * 60 / 1000);
        return Component.translatableWithFallback("tardis_rb.time.stamp", "Day %s, %s", day,
                String.format("%02d:%02d", hour, min));
    }

    /** The time of day alone: "14:05". */
    public static String clock(long dayTime) {
        long in = Math.floorMod(dayTime, DayModel.CLOCK);
        return String.format("%02d:%02d", (int) ((in / 1000 + 6) % 24), (int) (in % 1000 * 60 / 1000));
    }

    /** The day alone, from 1. */
    public static long day(long dayTime) {
        return Math.floorDiv(dayTime, DayModel.CLOCK) + 1;
    }

    /** A span of game ticks: "45 s", "12 min", "3 h 20 min", "4 d 6 h" (a day is 24000 ticks here). */
    public static Component span(long ticks) {
        long t = Math.abs(ticks);
        long s = t / 20;
        long m = s / 60;
        long h = m / 60;
        long d = t / DayModel.CLOCK;
        if (d > 0) {
            long hd = (t % DayModel.CLOCK) * 24 / DayModel.CLOCK;
            return hd > 0 ? Component.translatableWithFallback("tardis_rb.time.span.dh", "%s d %s h", d, hd)
                    : Component.translatableWithFallback("tardis_rb.time.span.d", "%s d", d);
        }
        if (h > 0) {
            return m % 60 > 0 ? Component.translatableWithFallback("tardis_rb.time.span.hm", "%s h %s min", h, m % 60)
                    : Component.translatableWithFallback("tardis_rb.time.span.h", "%s h", h);
        }
        if (m > 0) {
            return Component.translatableWithFallback("tardis_rb.time.span.m", "%s min", m);
        }
        return Component.translatableWithFallback("tardis_rb.time.span.s", "%s s", s);
    }

    /** How long ago a moment was: "now", "3 h 20 min ago", or "before the world" for deep time. */
    public static Component ago(long moment, long now) {
        if (moment < 0) {
            return Component.translatableWithFallback("tardis_rb.time.deep", "%s before the world began",
                    span(-moment));
        }
        long back = now - moment;
        if (back <= 20) {
            return Component.translatableWithFallback("tardis_rb.time.now", "now");
        }
        return Component.translatableWithFallback("tardis_rb.time.ago", "%s ago", span(back));
    }
}
