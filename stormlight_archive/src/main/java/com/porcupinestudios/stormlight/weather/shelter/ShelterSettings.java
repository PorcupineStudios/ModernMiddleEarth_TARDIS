package com.porcupinestudios.stormlight.weather.shelter;

import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;

/**
 * Tuning for the storm shadow map ({@code data/stormlight_archive/stormlight/shelter.json}, a reload listener in
 * {@link StormShelter}). Every number is a placeholder to tune against the world (Aaron 2026-12-16).
 *
 * @param k            how far the lee line drops a block west (0.25: four blocks of lee per block of height)
 * @param wrap         how far the carried lee may stand above its sideways neighbours (the wind wraps round pillars)
 * @param skimRatio    how deep a hollow must be for its width before the wind skims over it (0.1: rims 10 high for a
 *                     100-wide crater); the rims' reach fades {@code 2 * skimRatio} a block
 * @param fullDepth    how far under the lee line a body's middle must be to be fully sheltered (blocks)
 * @param doorwayBlocks how far a covered entity looks east for an opening (an east doorway lets the storm in)
 * @param heightBlocks above the lee line, the wind grows by 1 for each this many blocks...
 * @param heightMax    ...up to this many times
 * @param scanLimit    how far down a column is searched for its top below the motion-blocking heightmap
 * @param chunksPerTick dirty chunks recomputed each tick per world at most
 * @param auditPerSecond columns per held chunk re-read each second (catches edits that skip setBlockState)
 */
public record ShelterSettings(double k, double wrap, double skimRatio, double fullDepth, int doorwayBlocks,
        double heightBlocks, double heightMax, int scanLimit, int chunksPerTick, int auditPerSecond) {
    public static ShelterSettings of(JsonObject o) {
        return new ShelterSettings(
                Math.max(0.01, GsonHelper.getAsDouble(o, "k", 0.25)),
                Math.max(0, GsonHelper.getAsDouble(o, "wrap", 1)),
                Math.max(0.001, GsonHelper.getAsDouble(o, "skim_ratio", 0.1)),
                Math.max(0.1, GsonHelper.getAsDouble(o, "full_depth", 1.0)),
                Math.max(1, GsonHelper.getAsInt(o, "doorway_blocks", 6)),
                Math.max(1, GsonHelper.getAsDouble(o, "height_blocks", 32)),
                Math.max(1, GsonHelper.getAsDouble(o, "height_max", 1.5)),
                Math.max(8, GsonHelper.getAsInt(o, "scan_limit", 96)),
                Math.max(1, GsonHelper.getAsInt(o, "chunks_per_tick", 64)),
                Math.max(0, GsonHelper.getAsInt(o, "audit_columns_per_second", 1)));
    }

    public LeeField.Params params() {
        return new LeeField.Params(k, wrap, 2 * skimRatio);
    }
}
