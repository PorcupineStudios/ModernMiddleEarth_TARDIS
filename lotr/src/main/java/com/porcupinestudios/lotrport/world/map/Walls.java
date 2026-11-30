package com.porcupinestudios.lotrport.world.map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Sheer walls where a low biome meets a high one (Nora 2026-11-30: "cliffs surrounding Rivendell", and rivers between
 * walls of rock "in certain areas", the Argonath for reference). The map's heights are smoothed between pixels, so a
 * valley 65 blocks under its hills was a long slope; here, where the four pixels the smoothing reads hold one of a
 * kind's {@code low} biomes and one of its {@code high} ones, the ground steps at a line {@code cut} of the way up
 * from the low biome's height to the high one's (wandering by {@code wiggle} blocks of height at
 * {@code wiggle_scale} blocks): on the high side it is lifted to the wall's top (the high biome's height plus
 * {@code rise}, at most {@code max_wall} over the floor) and eases back to the land over {@code inland} blocks; on the low side the floor
 * is pulled down to the low biome's height by {@code floor} (0: untouched, as for a river's bed). The face is
 * {@code face} blocks wide (distances in blocks from the line, by the smoothed height's slope), and the hills' noise is
 * calmed by {@code calm} near it. {@link com.porcupinestudios.lotrport.world.feature.CliffFaceFeature} dresses the
 * faces (rock bands, ledges, waterfalls with {@code falls}).
 *
 * <p>map.json: {@code "walls": {"rivendell": {"low": ["lotr_port:rivendell"], "high": ["lotr_port:rivendell_hills"],
 * "cut": 0.3, "min_rise": 20, "max_wall": 50, "wiggle": 4, "wiggle_scale": 70, "face": 1.5, "inland": 40,
 * "floor": 0.8, "calm": 0.8, "falls": 3}}}.
 */
public final class Walls {
    /** One kind of wall. */
    public record Kind(String name, int index, boolean[] low, boolean[] high, double cut, double minRise,
            double maxWall, double rise, double wiggle, double wiggleScale, double face, double inland, double floor,
            double calm, double falls) {}

    /** A column near a wall: its kind, the floor's and the wall top's heights, and the line's height. */
    record At(Kind kind, double floorHeight, double top, double line) {}

    private final List<Kind> kinds = new ArrayList<>();
    private final boolean[] lowAny = new boolean[256];

    Walls(JsonObject json, List<MiddleEarthMap.Entry> biomes) {
        if (json == null) {
            return;
        }
        for (var e : json.entrySet()) {
            JsonObject o = e.getValue().getAsJsonObject();
            boolean[] low = new boolean[256];
            boolean[] high = new boolean[256];
            for (JsonElement b : o.getAsJsonArray("low")) {
                low[index(biomes, b.getAsString())] = true;
            }
            for (JsonElement b : o.getAsJsonArray("high")) {
                high[index(biomes, b.getAsString())] = true;
            }
            Kind k = new Kind(e.getKey(), kinds.size(), low, high, o.get("cut").getAsDouble(),
                    o.get("min_rise").getAsDouble(), o.get("max_wall").getAsDouble(),
                    o.has("rise") ? o.get("rise").getAsDouble() : 0, o.get("wiggle").getAsDouble(),
                    o.get("wiggle_scale").getAsDouble(), o.get("face").getAsDouble(), o.get("inland").getAsDouble(),
                    o.get("floor").getAsDouble(), o.get("calm").getAsDouble(),
                    o.has("falls") ? o.get("falls").getAsDouble() : 0);
            kinds.add(k);
            for (int i = 0; i < 256; i++) {
                lowAny[i] |= low[i];
            }
        }
    }

    private static int index(List<MiddleEarthMap.Entry> biomes, String id) {
        for (int i = 0; i < biomes.size(); i++) {
            if (biomes.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new IllegalArgumentException("walls: " + id + " is not in the biome table");
    }

    boolean any() {
        return !kinds.isEmpty();
    }

    public List<Kind> kinds() {
        return List.copyOf(kinds);
    }

    /**
     * The wall the four smoothed corner pixels make, or null: a low biome among them and a high one rising at least
     * {@code min_rise} over it.
     */
    At at(int[] corners, float[] heights, double wiggleNoise) {
        boolean anyLow = false;
        for (int c : corners) {
            anyLow |= lowAny[c];
        }
        if (!anyLow) {
            return null;
        }
        for (Kind k : kinds) {
            double floor = Double.MAX_VALUE;
            double high = -Double.MAX_VALUE;
            for (int c : corners) {
                if (k.low()[c]) {
                    floor = Math.min(floor, heights[c]);
                }
                if (k.high()[c]) {
                    high = Math.max(high, heights[c]);
                }
            }
            if (floor == Double.MAX_VALUE || high == -Double.MAX_VALUE || high - floor < k.minRise()) {
                continue;
            }
            double line = floor + k.cut() * (high - floor) + k.wiggle() * wiggleNoise;
            return new At(k, floor, Math.min(high + k.rise(), floor + k.maxWall()), line);
        }
        return null;
    }
}
