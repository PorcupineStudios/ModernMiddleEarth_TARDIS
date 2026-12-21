package com.porcupinestudios.stormlight.weather.crem;

import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;

/**
 * Tuning for crem ({@code data/stormlight_archive/stormlight/crem.json}, a reload listener in {@link Crem}). Every
 * number is a placeholder until Aaron has seen it in play (docs/plans/crem.md, open questions).
 *
 * @param minStrength  storms weaker than this at a place (the land's shelter counted) lay no crem
 * @param depthBase    the most soft crem a face can hold at the very edge of the storm shadow (levels, 0-15)...
 * @param depthLevels  ...and how much more for each block deeper in it
 * @param gain         levels a storm lays on a face, up to what it can hold
 * @param thin         levels that wear away before the next storm, one every {@code thinHours} game hours
 * @param lockLevel    from this level a block with a menu can't be opened until it is scraped
 * @param scrape       levels one scrape takes off
 * @param bankMax      how high a bank of crem-stone can get (blocks; 0: no banks)
 * @param bankFall     how far a bank drops for each block west (over the shadow's own {@code k}, so it stays inside)
 * @param bankStorms   storms for a bank to grow one block
 * @param chunksPerTick chunks brought up to date each tick per world at most
 * @param checkTicks   how often a loaded chunk is looked at
 */
public record CremSettings(double minStrength, double depthBase, double depthLevels, int gain, int thin,
        double thinHours, int lockLevel, int scrape, int bankMax, double bankFall, int bankStorms, int chunksPerTick,
        int checkTicks) {
    public static CremSettings of(JsonObject o) {
        return new CremSettings(
                GsonHelper.getAsDouble(o, "min_strength", 0.2),
                Math.max(0, GsonHelper.getAsDouble(o, "depth_base", 3)),
                Math.max(0, GsonHelper.getAsDouble(o, "depth_levels", 2.5)),
                Math.clamp(GsonHelper.getAsInt(o, "gain", 5), 0, 15),
                Math.clamp(GsonHelper.getAsInt(o, "thin", 3), 0, 15),
                Math.max(0.1, GsonHelper.getAsDouble(o, "thin_hours", 20)),
                Math.max(1, GsonHelper.getAsInt(o, "lock_level", 10)),
                Math.max(1, GsonHelper.getAsInt(o, "scrape", 5)),
                Math.clamp(GsonHelper.getAsInt(o, "bank_max", 4), 0, CremRules.REACH),
                Math.max(0.05, GsonHelper.getAsDouble(o, "bank_fall", 0.3)),
                Math.max(1, GsonHelper.getAsInt(o, "bank_storms", 8)),
                Math.max(1, GsonHelper.getAsInt(o, "chunks_per_tick", 4)),
                Math.max(1, GsonHelper.getAsInt(o, "check_ticks", 200)));
    }

    /** Storms after which nothing more changes: every bank is full grown and soft crem has settled. */
    public int settleStorms() {
        return Math.max(16, bankStorms * (bankMax + 1));
    }

    public long thinTicks() {
        return Math.max(1, Math.round(thinHours * 1000));
    }
}
