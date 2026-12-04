package com.porcupinestudios.lotrport.client.vfx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AuroraTest {
    @Test
    void raysChangeSoftlyBetweenNeighbouringColumns() {
        float[] r = Aurora.rayProfile(128, 0x4155524FL);
        for (int x = 0; x < r.length; x++) {
            float d = Math.abs(r[x] - r[(x + 1) % r.length]);
            assertTrue(d < 0.03f, "column " + x + " jumps by " + d);
            assertTrue(r[x] >= 0.55f && r[x] <= 1f);
        }
    }
}
