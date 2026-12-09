package com.porcupinestudios.ringrealms.rules;

/** Pure prejudice and morality maths (unit-tested). */
public final class Prejudice {
    private Prejudice() {}

    /**
     * One colonist's opinion of another people: the lasting part always, the rest of the home faction's opinion
     * fading as they acclimate; bigotry strengthens hatred (never fondness).
     *
     * @param home the home faction's opinion (-100 to 100)
     * @param lasting the part that never fades
     * @param acclimation 0 a newcomer, 1 fully of the colony's view
     * @param bigotry the colonist's traits' factor (1 normal, 2 a bigot, 0.4 tolerant)
     */
    public static double opinion(double home, double lasting, double acclimation, double bigotry) {
        double a = Math.max(0, Math.min(1, acclimation));
        double v = lasting + (home - lasting) * (1 - a);
        return Math.max(-100, Math.min(100, v < 0 ? v * bigotry : v));
    }

    /**
     * Morality after {@code days}: pulled toward the natural morality (closing {@code pullPerDay} of the gap a day) and
     * pushed by policies and traits, the push weakened by corruption resistance. Stays within -1 and 1.
     */
    public static double morality(double now, double natural, double pullPerDay, double pushPerDay,
            double resistance, double days) {
        double pull = 1 - Math.pow(1 - Math.max(0, Math.min(1, pullPerDay)), days);
        double v = now + (natural - now) * pull + pushPerDay * days * (1 - Math.max(0, Math.min(1, resistance)));
        return Math.max(-1, Math.min(1, v));
    }

    /** Chance at least one of {@code n} tries succeeds, each with chance {@code p}. */
    public static double any(double p, int n) {
        return n <= 0 ? 0 : 1 - Math.pow(1 - Math.max(0, Math.min(1, p)), n);
    }
}
