package com.porcupinestudios.tardisrb.creature.sontaran;

/** Which order fits what a squad sees. A pure function, so it can be tested without a world. */
public final class Tactics {
    private Tactics() {}

    /**
     * @param alive soldiers still standing
     * @param strength the most the squad ever had
     * @param hasFoe whether it has an enemy at all
     * @param foeDistance blocks from the leader to the enemy
     * @param hiddenTicks how long nobody has seen the enemy
     * @param disarray ticks left of confusion after a leader's death
     */
    public record Situation(int alive, int strength, boolean hasFoe, double foeDistance, int hiddenTicks, int disarray) {}

    public static Order choose(Situation s, SontaranSettings.Squad rules) {
        if (!s.hasFoe()) {
            return Order.PATROL;
        }
        if (s.disarray() > 0) {
            return Order.DISARRAY;
        }
        if (s.strength() > 2 && s.alive() <= s.strength() * rules.lastStand()) {
            return Order.LAST_STAND;
        }
        if (s.hiddenTicks() >= rules.coverTicks()) {
            return Order.FLUSH;
        }
        if (s.alive() >= 3 && s.foeDistance() <= rules.encircle()) {
            return Order.ENCIRCLE;
        }
        return Order.ADVANCE;
    }
}
