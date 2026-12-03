package com.porcupinestudios.ringrealms.rules;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mood from thoughts, RimWorld style: the base plus every thought, copies of one thought counting less each. */
public final class Mood {
    private Mood() {}

    /** One held thought: its id, mood value, stack limit and stack factor. */
    public record Held(String id, double mood, int stack, double stackFactor) {}

    public static double of(double base, List<Held> thoughts) {
        Map<String, Integer> seen = new HashMap<>();
        double mood = base;
        for (Held t : thoughts) {
            int n = seen.merge(t.id(), 1, Integer::sum);
            if (n > Math.max(1, t.stack())) {
                continue;
            }
            mood += t.mood() * Math.pow(t.stackFactor(), n - 1);
        }
        return Math.max(0, Math.min(100, mood));
    }

    /** What mood allows: a minor or major break, an inspiration, or nothing. */
    public enum Band {
        MAJOR_BREAK, MINOR_BREAK, CONTENT, INSPIRED
    }

    public static Band band(double mood, double minor, double major, double inspire) {
        if (mood < major) {
            return Band.MAJOR_BREAK;
        }
        if (mood < minor) {
            return Band.MINOR_BREAK;
        }
        return mood >= inspire ? Band.INSPIRED : Band.CONTENT;
    }

    /** Chance something with a chance per day happens within {@code days}. */
    public static double chanceWithin(double perDay, double days) {
        if (perDay <= 0 || days <= 0) {
            return 0;
        }
        if (perDay >= 1) {
            return Math.min(1, days);
        }
        return 1 - Math.pow(1 - perDay, days);
    }
}
