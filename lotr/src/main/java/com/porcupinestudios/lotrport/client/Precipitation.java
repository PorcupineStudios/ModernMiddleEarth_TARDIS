package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.ringbearer.api.client.ClientWeather;

import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.season.Seasons;
import net.minecraft.core.BlockPos;
import net.minecraft.util.GsonHelper;

/**
 * How much rain or snow is drawn (mixin/LevelRendererPrecipitationMixin): vanilla draws every column round the
 * camera whatever the rain's strength, so drizzle looked like a downpour. Here a share of the columns, picked by a
 * hash of each column so they don't flicker, falls with the local intensity from the weather model, from
 * {@code min_density} in a drizzle to every column at {@code full_at} (0-1, the rain level); snow falling in the warm
 * band above freezing (light snow, season/Seasons.snows) is kept sparse ({@code light_snow_density}). Shader packs
 * draw the same columns, so it holds under them. Data: {@code storm_style.json} {@code precipitation}.
 */
public final class Precipitation {
    private Precipitation() {}

    /** Whether a column at {@code pos} draws its rain or snow now ({@code snow}: it is snow). */
    /** Whether the last column asked about was snow (the rain mixin's vertices follow it). */
    public static boolean lastSnow;

    public static boolean draws(BlockPos pos, boolean snow) {
        lastSnow = snow;
        if (!ClientWeather.active() || snow && ClientWeather.blizzard() > 0.3f) {
            return true; // not the model's weather (vanilla's), or a blizzard: every column
        }
        JsonObject d = GsonHelper.getAsJsonObject(com.porcupinestudios.lotrport.client.vfx.StormStyle.data(),
                "precipitation", new JsonObject());
        float min = GsonHelper.getAsFloat(d, "min_density", 0.15f);
        float full = Math.max(0.05f, GsonHelper.getAsFloat(d, "full_at", 0.7f));
        float k = Math.clamp(ClientWeather.rain() / full, 0, 1);
        float density = min + (1 - min) * k * k * (3 - 2 * k);
        if (snow) {
            double t = ClientWeather.temperature();
            if (!Double.isNaN(t) && t >= Seasons.num("snow_below", 0.5)) {
                density = Math.min(density, GsonHelper.getAsFloat(d, "light_snow_density", 0.3f));
            }
        }
        int h = pos.getX() * 73856093 ^ pos.getZ() * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65536f < density;
    }
}
