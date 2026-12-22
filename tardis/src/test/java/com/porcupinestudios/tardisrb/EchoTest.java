package com.porcupinestudios.tardisrb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.porcupinestudios.tardisrb.creature.vashta.Echo;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** Last words wear away: whole at first, then fewer and fewer of the last ones, over and over. */
class EchoTest {
    private static final String LINE = "I think there is something in the dark with us";

    @Test
    void wholeAtFirst() {
        assertEquals(LINE, Echo.fade(LINE, 0.1, RandomSource.create(1)));
    }

    @Test
    void endsOnTheLastWord() {
        String left = Echo.fade(LINE, 0.95, RandomSource.create(1));
        assertTrue(left.startsWith("us... us"), left);
        assertTrue(!left.contains("dark"), left);
    }

    @Test
    void neverEmpty() {
        for (double f = 0; f <= 1; f += 0.05) {
            assertTrue(!Echo.fade("ice cream", f, RandomSource.create(3)).isBlank());
        }
    }
}
