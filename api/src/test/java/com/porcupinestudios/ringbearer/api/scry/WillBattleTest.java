package com.porcupinestudios.ringbearer.api.scry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WillBattleTest {
    private static final WillBattle.Rules RULES = WillBattle.Rules.DEFAULT;

    /** Pushes once on every pulse for {@code side} until the battle ends; returns the tick it ended. */
    private static long keepTime(WillBattle b, WillBattle.Side side) {
        long t = b.start();
        while (!b.over() && t < b.start() + 10_000) {
            if ((t - b.start()) % RULES.pulsePeriod() == 0) {
                b.push(side, t);
            }
            b.tick(t);
            t++;
        }
        return t;
    }

    @Test
    void keepingTimeBeatsDoingNothing() {
        WillBattle b = new WillBattle(RULES, 100, 1, 1);
        keepTime(b, WillBattle.Side.ATTACKER);
        assertEquals(WillBattle.Outcome.ATTACKER, b.outcome());
    }

    @Test
    void mashingLosesToKeepingTime() {
        WillBattle b = new WillBattle(RULES, 0, 1, 1);
        long t = 0;
        while (!b.over() && t < 5000) {
            if (t % RULES.pulsePeriod() == 0) {
                b.push(WillBattle.Side.DEFENDER, t); // keeps time
            }
            b.push(WillBattle.Side.ATTACKER, t); // pushes every tick it may
            b.tick(t);
            t++;
        }
        assertEquals(WillBattle.Outcome.DEFENDER, b.outcome());
    }

    @Test
    void oneStrongPushPerPulse() {
        WillBattle b = new WillBattle(new WillBattle.Rules(20, 0.5, 0.1, 0, 0, 1000, 0), 0, 1, 1);
        assertTrue(b.push(WillBattle.Side.ATTACKER, 0));
        assertFalse(b.push(WillBattle.Side.ATTACKER, 1), "a second push on the same pulse counted");
        assertTrue(b.push(WillBattle.Side.ATTACKER, 20));
        assertEquals(0.2, b.balance(), 1e-9);
    }

    @Test
    void strongerWillWinsEvenPlay() {
        WillBattle b = new WillBattle(RULES, 0, 1.5, 1.0);
        long t = 0;
        while (!b.over() && t < 5000) {
            if (t % RULES.pulsePeriod() == 0) {
                b.push(WillBattle.Side.ATTACKER, t);
                b.push(WillBattle.Side.DEFENDER, t);
            }
            b.tick(t);
            t++;
        }
        assertEquals(WillBattle.Outcome.ATTACKER, b.outcome());
    }

    @Test
    void timeRunsOutForTheDefender() {
        WillBattle b = new WillBattle(new WillBattle.Rules(20, 0.25, 0.07, -0.02, 3, 100, 0), 0, 1, 1);
        for (long t = 0; t <= 100; t++) {
            b.tick(t);
        }
        assertEquals(WillBattle.Outcome.DEFENDER, b.outcome());
        assertFalse(b.push(WillBattle.Side.ATTACKER, 120), "a push after the end counted");
    }

    @Test
    void fleeingLoses() {
        WillBattle b = new WillBattle(RULES, 0, 1, 1);
        b.forfeit(WillBattle.Side.DEFENDER);
        assertEquals(WillBattle.Outcome.ATTACKER, b.outcome());
        assertEquals(0.5, b.clarity(WillBattle.Side.ATTACKER), 1e-9);
    }
}
