package com.porcupinestudios.ringbearer.api.scry;

/**
 * A battle of wills between two who scry (or one and a {@link ScryArt.Rival}): a tug of war on one balance from -1 (the
 * defender wins) to +1 (the attacker wins). It pulses in a shared rhythm; a push on the pulse moves the balance
 * by {@code strongPush} times the pusher's will, a push off it moves it by {@code weakPush} (negative by default, so
 * mashing loses to keeping time). One push per side per pulse counts as strong, and pushes closer together than
 * {@code pushCooldown} ticks are ignored. The balance drifts toward the defender, and when time runs out the side
 * ahead wins (the defender on a tie).
 *
 * <p>Pure logic, no Minecraft classes, so it can be unit tested; the server drives it with game ticks.
 */
public final class WillBattle {
    /**
     * @param pulsePeriod ticks between pulses
     * @param beatWindow fraction of a period, centred on the pulse, that counts as on the pulse
     * @param strongPush balance moved by a push on the pulse, per point of will
     * @param weakPush balance moved by a push off the pulse, per point of will (negative: it costs you)
     * @param pushCooldown fewest ticks between two pushes by one side
     * @param maxTicks the battle ends after this long
     * @param defenderDrift balance moved toward the defender every tick
     */
    public record Rules(int pulsePeriod, double beatWindow, double strongPush, double weakPush, int pushCooldown,
            int maxTicks, double defenderDrift) {
        public static final Rules DEFAULT = new Rules(20, 0.25, 0.07, -0.02, 3, 1200, 0.0004);
    }

    public enum Side { ATTACKER, DEFENDER }

    public enum Outcome { NONE, ATTACKER, DEFENDER }

    private final Rules rules;
    private final long start;
    private final double attackerWill;
    private final double defenderWill;
    private double balance;
    private Outcome outcome = Outcome.NONE;
    private final long[] lastPush = {Long.MIN_VALUE / 2, Long.MIN_VALUE / 2};
    private final long[] lastStrongBeat = {Long.MIN_VALUE, Long.MIN_VALUE};

    public WillBattle(Rules rules, long start, double attackerWill, double defenderWill) {
        this.rules = rules;
        this.start = start;
        this.attackerWill = attackerWill;
        this.defenderWill = defenderWill;
    }

    public Rules rules() {
        return rules;
    }

    public long start() {
        return start;
    }

    public double balance() {
        return balance;
    }

    public Outcome outcome() {
        return outcome;
    }

    public boolean over() {
        return outcome != Outcome.NONE;
    }

    public double will(Side side) {
        return side == Side.ATTACKER ? attackerWill : defenderWill;
    }

    /** Where in the pulse this tick is, 0 (the pulse) to 1 (just before the next). */
    public double phase(long now) {
        int period = Math.max(1, rules.pulsePeriod());
        return Math.floorMod(now - start, period) / (double) period;
    }

    /** Whether a push at this tick is on the pulse. */
    public boolean onBeat(long now) {
        double p = phase(now);
        return Math.min(p, 1 - p) <= rules.beatWindow() / 2;
    }

    /** The pulse a tick belongs to (the nearest one). */
    private long beatIndex(long now) {
        int period = Math.max(1, rules.pulsePeriod());
        return Math.floorDiv(now - start + period / 2, period);
    }

    /**
     * One side pushes. Returns whether it was a strong push (on the pulse, the first this pulse); ignored pushes and
     * off-pulse pushes return false.
     */
    public boolean push(Side side, long now) {
        if (over()) {
            return false;
        }
        int i = side.ordinal();
        if (now - lastPush[i] < rules.pushCooldown()) {
            return false;
        }
        lastPush[i] = now;
        boolean strong = onBeat(now) && beatIndex(now) != lastStrongBeat[i];
        if (strong) {
            lastStrongBeat[i] = beatIndex(now);
        }
        double force = (strong ? rules.strongPush() : rules.weakPush()) * will(side);
        move(side == Side.ATTACKER ? force : -force);
        return strong;
    }

    /** Advances one tick: the drift toward the defender, and the time limit. */
    public void tick(long now) {
        if (over()) {
            return;
        }
        move(-rules.defenderDrift());
        if (!over() && now - start >= rules.maxTicks()) {
            outcome = balance > 0 ? Outcome.ATTACKER : Outcome.DEFENDER;
        }
    }

    /** Ends the battle for one side (it fled, dropped its stone or left). */
    public void forfeit(Side side) {
        if (!over()) {
            outcome = side == Side.ATTACKER ? Outcome.DEFENDER : Outcome.ATTACKER;
        }
    }

    private void move(double by) {
        balance = Math.max(-1, Math.min(1, balance + by));
        if (balance >= 1) {
            outcome = Outcome.ATTACKER;
        } else if (balance <= -1) {
            outcome = Outcome.DEFENDER;
        }
    }

    /** How clearly a side sees the other while battling: 0.5 when even, up to 1 when winning. */
    public double clarity(Side side) {
        double lead = side == Side.ATTACKER ? balance : -balance;
        return Math.max(0.1, Math.min(1, 0.5 + 0.5 * lead));
    }
}
