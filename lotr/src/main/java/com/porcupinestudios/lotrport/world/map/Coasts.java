package com.porcupinestudios.lotrport.world.map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.BitSet;
import java.util.List;
import java.util.Map;

/**
 * Biomes LOTR put along the edges of its map's biomes by its own layers rather than painting them on the map
 * (LOTRGenLayerBeach, LOTRGenLayerNearHaradRiverbanks): beaches and rocky coasts where land meets the sea, and the
 * green banks of rivers through the Near Harad deserts. Without this the port had no beach anywhere (2026-11-30:
 * grass ran into the sea on every coast; nine of LOTR's biomes were never placed).
 *
 * <p>Beaches: a column whose map pixel is within {@code reach} pixels of the sea, whose land has a beach
 * ({@code biomes}, else {@code default}; none for those in {@code none}) and whose smoothed ground (the map's height,
 * before hills) lies between {@code below} under and {@code above} over sea level is that land's beach, so it runs
 * along the shore and into the shallows. The hills' noise there is cut by {@code flatten} (fading back over
 * {@code fade} blocks of height), so the shore is a gentle beach where the band says, not a hill or a cliff.
 *
 * <p>Riverbanks: in the lands listed in {@code riverbanks.biomes} (deserts, whose rivers keep their own sandy
 * ground) a column within {@code riverbanks.width} river widths of a small river, or within {@code riverbanks.reach}
 * blocks of a river painted on the map, is that land's riverbank (green, with reeds and palms).
 *
 * <p>Sea cliffs (Nora 2026-11-30: "cliff-side coasts as a special generation, just occasionally and intentionally
 * done well"): along stretches of coast picked by a slow seeded noise ({@code cliffs.scale}, past
 * {@code cliffs.threshold}, eased over {@code cliffs.blend}: about one stretch of coast in six) the land keeps its
 * height to the shore and drops as a near-vertical face into the sea instead of sloping to a beach. Where the shore
 * line lies is the smoothed ground at sea level + {@code cut}, wandering by {@code wiggle} blocks of height at
 * {@code wiggle_scale} (coves and headlands); the top stands {@code min_height} to {@code min_height + extra} over the
 * sea (varying along the coast at {@code height_scale}, and broken by {@code rough} blocks at {@code rough_scale}) and eases back to the land inland; the face is
 * {@code face} blocks wide, and the top eases back to the land over {@code inland} blocks (distances in blocks from
 * the shore line, by the smoothed height's slope); the hills' noise is calmed by {@code calm} at the top. Under a dry foot lies a strip of {@code foot}; offshore stand sea stacks ({@code stacks}: one in
 * {@code cell}-block cells with {@code chance}, {@code radius} blocks, {@code offshore} blocks out from the shore line). Rivers break through: a cliff fades where one cuts.
 *
 * <p>map.json: {@code "coasts": {"reach": 2, "above": 4, "below": 8, "flatten": 0.75, "fade": 8,
 * "default": "lotr_port:beach", "biomes": {"lotr_port:lindon": "lotr_port:lindon_coast", ...}, "none": [...],
 * "riverbanks": {"width": 3.0, "reach": 40, "biomes": {"lotr_port:near_harad": "lotr_port:near_harad_riverbank"}}}}.
 */
public final class Coasts {
    private final int[] beachOf = new int[256];
    private final int[] bankOf = new int[256];
    private final BitSet coastal;
    private final int width;
    private final int height;
    final double above;
    final double below;
    final double flatten;
    final double fade;
    final double bankWidth;
    final double bankReach;
    private final boolean any;
    private final Cliffs cliffs;

    /** Sea cliffs' settings (see the class comment); heights in blocks, scales in blocks. */
    record Cliffs(double scale, double threshold, double blend, double cut, double wiggle, double wiggleScale,
            double minHeight, double extra, double heightScale, double rough, double roughScale, double face,
            double inland, double calm, int foot,
            int stackCell,
            double stackChance, double stackMin, double stackMax, double offshoreMin, double offshoreMax) {}

    Coasts(JsonObject json, List<MiddleEarthMap.Entry> biomes, byte[] pixels, int width, int height, int ocean) {
        java.util.Arrays.fill(beachOf, -1);
        java.util.Arrays.fill(bankOf, -1);
        this.width = width;
        this.height = height;
        if (json == null) {
            this.coastal = new BitSet();
            this.above = this.below = this.flatten = this.fade = this.bankWidth = this.bankReach = 0;
            this.any = false;
            this.cliffs = null;
            return;
        }
        this.any = true;
        this.above = json.get("above").getAsDouble();
        this.below = json.get("below").getAsDouble();
        this.flatten = json.has("flatten") ? json.get("flatten").getAsDouble() : 0;
        this.fade = json.has("fade") ? Math.max(1, json.get("fade").getAsDouble()) : 8;
        java.util.Set<Integer> none = new java.util.HashSet<>();
        if (json.has("none")) {
            json.getAsJsonArray("none").forEach(e -> none.add(index(biomes, e.getAsString())));
        }
        int fallback = json.has("default") ? index(biomes, json.get("default").getAsString()) : -1;
        for (int i = 0; i < biomes.size(); i++) {
            if (i != ocean && !none.contains(i)) {
                beachOf[i] = fallback;
            }
        }
        if (json.has("biomes")) {
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject("biomes").entrySet()) {
                beachOf[index(biomes, e.getKey())] = index(biomes, e.getValue().getAsString());
            }
        }
        // a beach biome is its own beach (no beach on a beach), and the sea and the beaches never get one
        for (int i = 0; i < 256; i++) {
            if (beachOf[i] >= 0) {
                beachOf[beachOf[i]] = -1;
            }
        }
        beachOf[ocean] = -1;
        JsonObject banks = json.has("riverbanks") ? json.getAsJsonObject("riverbanks") : null;
        if (banks != null) {
            this.bankWidth = banks.get("width").getAsDouble();
            this.bankReach = banks.get("reach").getAsDouble();
            for (Map.Entry<String, JsonElement> e : banks.getAsJsonObject("biomes").entrySet()) {
                bankOf[index(biomes, e.getKey())] = index(biomes, e.getValue().getAsString());
            }
        } else {
            this.bankWidth = this.bankReach = 0;
        }
        JsonObject c = json.has("cliffs") ? json.getAsJsonObject("cliffs") : null;
        if (c != null) {
            JsonObject st = c.getAsJsonObject("stacks");
            this.cliffs = new Cliffs(c.get("scale").getAsDouble(), c.get("threshold").getAsDouble(),
                    c.get("blend").getAsDouble(), c.get("cut").getAsDouble(), c.get("wiggle").getAsDouble(),
                    c.get("wiggle_scale").getAsDouble(), c.get("min_height").getAsDouble(),
                    c.get("extra").getAsDouble(), c.get("height_scale").getAsDouble(),
                    c.has("rough") ? c.get("rough").getAsDouble() : 0,
                    c.has("rough_scale") ? c.get("rough_scale").getAsDouble() : 40, c.get("face").getAsDouble(),
                    c.get("inland").getAsDouble(), c.get("calm").getAsDouble(), c.has("foot") ? index(biomes, c.get("foot").getAsString()) : -1,
                    st.get("cell").getAsInt(), st.get("chance").getAsDouble(),
                    st.getAsJsonArray("radius").get(0).getAsDouble(), st.getAsJsonArray("radius").get(1).getAsDouble(),
                    st.getAsJsonArray("offshore").get(0).getAsDouble(),
                    st.getAsJsonArray("offshore").get(1).getAsDouble());
        } else {
            this.cliffs = null;
        }
        // pixels within `reach` of the sea (the map's ocean; outside the map is sea too): a square dilation, rows then
        // columns
        int reach = json.get("reach").getAsInt();
        boolean[] rows = new boolean[width * height]; // sea within `reach` pixels along the row
        int[] count = new int[Math.max(width, height) + 1];
        for (int z = 0; z < height; z++) {
            for (int x = 0; x < width; x++) {
                int v = pixels[z * width + x] & 0xFF;
                count[x + 1] = count[x] + (v == 255 || v == ocean ? 1 : 0);
            }
            for (int x = 0; x < width; x++) {
                int lo = x - reach;
                int hi = x + reach;
                rows[z * width + x] = lo < 0 || hi >= width || count[hi + 1] - count[lo] > 0;
            }
        }
        this.coastal = new BitSet(width * height); // ... and then along the column
        for (int x = 0; x < width; x++) {
            for (int z = 0; z < height; z++) {
                count[z + 1] = count[z] + (rows[z * width + x] ? 1 : 0);
            }
            for (int z = 0; z < height; z++) {
                int lo = z - reach;
                int hi = z + reach;
                if (lo < 0 || hi >= height || count[hi + 1] - count[lo] > 0) {
                    coastal.set(z * width + x);
                }
            }
        }
    }

    private static int index(List<MiddleEarthMap.Entry> biomes, String id) {
        for (int i = 0; i < biomes.size(); i++) {
            if (biomes.get(i).id().equals(id)) {
                return i;
            }
        }
        throw new IllegalArgumentException("coasts: " + id + " is not in the biome table");
    }

    boolean any() {
        return any;
    }

    /** The sea cliffs' settings, or null for none. */
    Cliffs cliffs() {
        return cliffs;
    }

    /** The beach of a land biome (by index), or -1. */
    int beachOf(int land) {
        return beachOf[land];
    }

    /** The riverbank of a land biome (by index), or -1. */
    int bankOf(int land) {
        return bankOf[land];
    }

    /** Whether a map pixel lies within the coast's reach of the sea (off the map counts as sea). */
    boolean coastal(int px, int pz) {
        if (px < 0 || pz < 0 || px >= width || pz >= height) {
            return true;
        }
        return coastal.get(pz * width + px);
    }

    /** Whether a smoothed ground height lies in the beach band round sea level. */
    boolean inBand(double ground, double sea) {
        return ground <= sea + above && ground >= sea - below;
    }

    /** 1 in the beach band, falling to 0 over {@link #fade} blocks of height above it (how much hills are cut). */
    double closeness(double ground, double sea) {
        double over = ground - (sea + above);
        return over <= 0 ? 1 : Math.max(0, 1 - over / fade);
    }
}
