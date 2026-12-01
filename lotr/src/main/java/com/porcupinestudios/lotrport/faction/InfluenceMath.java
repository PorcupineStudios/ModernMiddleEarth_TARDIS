package com.porcupinestudios.lotrport.faction;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * The arithmetic of factions' reach past their land, without the game: how far each holder's nearest land is from a
 * map pixel, and how much of a kill's worth reaches a faction at that distance. Pure Java (JUnit
 * {@code InfluenceMathTest}); {@link FactionInfluence} runs it on the border map.
 */
public final class InfluenceMath {
    private InfluenceMath() {}

    /**
     * Every holder with land within {@code range} map pixels of pixel ({@code px}, {@code pz}), and the distance in
     * pixels to its nearest pixel (0 on its own land). Pixels are indexed {@code z * width + x}; {@code holderOf}
     * gives a pixel's holder, or null for nobody's land.
     */
    public static <T> Map<T, Float> nearest(int width, int height, int px, int pz, int range,
            IntFunction<T> holderOf) {
        Map<T, Float> out = new HashMap<>();
        if (px < 0 || pz < 0 || px >= width || pz >= height || range < 0) {
            return out;
        }
        long r2 = (long) range * range;
        for (int z = Math.max(0, pz - range); z <= Math.min(height - 1, pz + range); z++) {
            int dz = z - pz;
            for (int x = Math.max(0, px - range); x <= Math.min(width - 1, px + range); x++) {
                int dx = x - px;
                long d2 = (long) dx * dx + (long) dz * dz;
                if (d2 > r2) {
                    continue;
                }
                T holder = holderOf.apply(z * width + x);
                if (holder == null) {
                    continue;
                }
                float d = (float) Math.sqrt(d2);
                out.merge(holder, d, Math::min);
            }
        }
        return out;
    }

    /**
     * How much of a kill's worth reaches a faction whose nearest land is {@code distance} pixels away: all of it on
     * its land, and out to {@code range} either all ({@code fade} false) or fading from all at the edge to none at the
     * range (LOTR's control-zone fade). Nothing past the range, or with no land in reach ({@code distance} < 0).
     */
    public static float strength(float distance, int range, boolean fade) {
        if (distance < 0) {
            return 0f;
        }
        if (distance == 0) {
            return 1f;
        }
        if (distance > range || range <= 0) {
            return 0f;
        }
        return fade ? Math.max(0f, 1f - distance / range) : 1f;
    }
}
