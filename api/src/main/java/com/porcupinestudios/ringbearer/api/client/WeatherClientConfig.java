package com.porcupinestudios.ringbearer.api.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** CLIENT config for the shared weather's effects on the player ({@code ringbearer_api-weather-client.toml}). */
public final class WeatherClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue WIND_PUSH = BUILDER
            .comment("Strong wind pushes you where you stand exposed to it (a gale on a pass, a blizzard), in every",
                    "world on the simulated weather. Was the LOTR port's survival.windPush.")
            .define("weather.windPush", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private WeatherClientConfig() {}
}
