package com.porcupinestudios.ringrealms.rules;

/** Work speed from skill and stat (both feed it, Aaron 2026-12-02). */
public final class WorkMath {
    private WorkMath() {}

    /** 0.4 at skill 0 to 1.6 at the top skill, times 0.8 to 1.2 from the stat. */
    public static double speed(double skill, int skillMax, int stat, int statMax) {
        double s = 0.4 + 1.2 * clamp(skill / Math.max(1, skillMax));
        double t = 0.8 + 0.4 * clamp(stat / (double) Math.max(1, statMax));
        return s * t;
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
