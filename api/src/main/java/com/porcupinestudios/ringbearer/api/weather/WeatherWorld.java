package com.porcupinestudios.ringbearer.api.weather;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/**
 * A world whose weather is the simulated model's ({@code api/docs/weather.md}): registered by its mod with
 * {@link Weathers#register(WeatherWorld)} at construction. The API builds the model when the level loads, steps it,
 * saves it, keeps its runs for time travel, sends players their weather and replaces vanilla's world-wide weather
 * there.
 *
 * @param dimension the level
 * @param settings the settings file, {@code data/<ns>/weather/<path>.json} (e.g. {@code lotr_port:settings})
 * @param file the saved data's name in the level's data folder ({@code <file>} and {@code <file>_runs})
 * @param name the world's name in the log
 * @param map the ground the model sees (null while the map isn't loaded)
 * @param enabled whether the model runs (the mod's config), checked when the level loads and each tick
 */
public record WeatherWorld(ResourceKey<Level> dimension, ResourceLocation settings, String file, String name,
        Supplier<WeatherMap> map, BooleanSupplier enabled) {
    public WeatherSettings settingsNow() {
        return WeatherSettings.get(settings);
    }
}
