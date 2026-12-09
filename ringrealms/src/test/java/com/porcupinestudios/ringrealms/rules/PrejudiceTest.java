package com.porcupinestudios.ringrealms.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Phase 3's pure maths: opinions that fade to a lasting core, morality's drift, any-of-n chances. */
class PrejudiceTest {
    @Test
    void acclimationFadesToTheLastingPart() {
        assertEquals(-90, Prejudice.opinion(-90, -70, 0, 1), 1e-9);
        assertEquals(-80, Prejudice.opinion(-90, -70, 0.5, 1), 1e-9);
        assertEquals(-70, Prejudice.opinion(-90, -70, 1, 1), 1e-9);
        assertEquals(-70, Prejudice.opinion(-90, -70, 7, 1), 1e-9); // clamped
    }

    @Test
    void bigotryScalesOnlyDislike() {
        assertEquals(-100, Prejudice.opinion(-90, -70, 0, 2), 1e-9); // clamped
        assertEquals(-14, Prejudice.opinion(-35, -5, 0, 0.4), 1e-9);
        assertEquals(20, Prejudice.opinion(20, 0, 0, 2), 1e-9);
    }

    @Test
    void moralityDriftsHomeAndIsPushed() {
        double m = 1;
        for (int d = 0; d < 200; d++) {
            m = Prejudice.morality(m, 0.2, 0.05, 0, 0, 1);
        }
        assertEquals(0.2, m, 1e-3);
        // one step of 10 days equals ten of one day without a push
        double ten = Prejudice.morality(1, 0.2, 0.05, 0, 0, 10);
        double ones = 1;
        for (int d = 0; d < 10; d++) {
            ones = Prejudice.morality(ones, 0.2, 0.05, 0, 0, 1);
        }
        assertEquals(ones, ten, 1e-9);
        assertTrue(Prejudice.morality(0.2, 0.2, 0.05, -0.01, 0, 1) < 0.2);
        assertEquals(0.2, Prejudice.morality(0.2, 0.2, 0.05, -0.01, 1, 1), 1e-9); // fully resistant
        assertEquals(-1, Prejudice.morality(-1, -1, 0.05, -1, 0, 5), 1e-9);
    }

    @Test
    void anyOfN() {
        assertEquals(0, Prejudice.any(0.5, 0), 1e-9);
        assertEquals(0.75, Prejudice.any(0.5, 2), 1e-9);
        assertEquals(1, Prejudice.any(3, 1), 1e-9);
    }
}
