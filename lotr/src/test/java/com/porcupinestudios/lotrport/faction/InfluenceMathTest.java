package com.porcupinestudios.lotrport.faction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class InfluenceMathTest {
    private static final int W = 40;
    private static final int H = 20;

    /** "shire" holds columns 0-4, "angle" holds columns 30-39; the rest is nobody's. */
    private static String holder(int i) {
        int x = i % W;
        return x < 5 ? "shire" : x >= 30 ? "angle" : null;
    }

    @Test
    void distancesToEachHoldersNearestLand() {
        Map<String, Float> m = InfluenceMath.nearest(W, H, 10, 10, 30, InfluenceMathTest::holder);
        assertEquals(6f, m.get("shire"), 1e-4, "column 10 is 6 from column 4");
        assertEquals(20f, m.get("angle"), 1e-4, "column 10 is 20 from column 30");
        Map<String, Float> near = InfluenceMath.nearest(W, H, 10, 10, 10, InfluenceMathTest::holder);
        assertTrue(near.containsKey("shire"));
        assertFalse(near.containsKey("angle"), "beyond the scan's range");
        assertEquals(0f, InfluenceMath.nearest(W, H, 2, 3, 5, InfluenceMathTest::holder).get("shire"), "on its land");
        assertTrue(InfluenceMath.nearest(W, H, -1, 3, 5, InfluenceMathTest::holder).isEmpty(), "off the map");
    }

    @Test
    void strengthFadesToTheEdgeOfTheRange() {
        assertEquals(1f, InfluenceMath.strength(0f, 8, true), "on its land");
        assertEquals(0.5f, InfluenceMath.strength(4f, 8, true), 1e-6);
        assertEquals(0f, InfluenceMath.strength(9f, 8, true), "past a hobbit's range");
        assertEquals(1f - 40f / 150f, InfluenceMath.strength(40f, 150, true), 1e-6, "a Ranger's word carries");
        assertEquals(1f, InfluenceMath.strength(40f, 150, false), "no fade: all of it out to the range");
        assertEquals(0f, InfluenceMath.strength(-1f, 150, true), "no land in reach");
        assertEquals(0f, InfluenceMath.strength(1f, 0, true), "no range: only its own land");
    }
}
