package com.porcupinestudios.stormlight;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common settings (Mods > Config). Map numbers (scale, heights, hills, Shadesmar's compression) are data:
 * {@code data/stormlight_archive/map/roshar_map.json}, written by {@code stormlight_archive/tools/}.
 */
public final class SAConfig {
    public static final ModConfigSpec SPEC;
    /** Players crossing Roshar's seam are moved round, so Roshar loops east to west (Shadesmar never loops). */
    public static final ModConfigSpec.BooleanValue WRAP_WORLD;
    /** Permission level for /stormlight realm (crossing between Roshar and Shadesmar before perpendicularities). */
    public static final ModConfigSpec.IntValue REALM_COMMAND_LEVEL;
    /** Permission level for the map's teleport key (creative players may always use it). */
    public static final ModConfigSpec.IntValue MAP_TELEPORT_LEVEL;
    /** Roshar's weather is the shared simulated model's, with its highstorms (weather/RosharWeather). */
    public static final ModConfigSpec.BooleanValue WEATHER_SIMULATED;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("World").push("world");
        WRAP_WORLD = b.comment("Roshar loops east to west: walking or sailing past the far side's seam brings you round.",
                        "Shadesmar is flat and never loops; Roshar's poles can't be crossed either way.")
                .translation("stormlight_archive.configuration.wrap_world")
                .define("wrap_world", true);
        REALM_COMMAND_LEVEL = b.comment("Permission level needed for /stormlight realm (0 lets every player cross).")
                .translation("stormlight_archive.configuration.realm_command_level")
                .defineInRange("realm_command_level", 2, 0, 4);
        MAP_TELEPORT_LEVEL = b.comment("Permission level needed to teleport from the map (creative players always may).")
                .translation("stormlight_archive.configuration.map_teleport_level")
                .defineInRange("map_teleport_level", 2, 0, 4);
        b.pop();
        b.comment("Weather").push("weather");
        WEATHER_SIMULATED = b.comment("Roshar's weather comes from the shared simulated atmosphere, local to where each player",
                        "stands, with highstorms crossing from the east on a schedule. Tuning: data/stormlight_archive/weather.")
                .translation("stormlight_archive.configuration.weather_simulated")
                .define("weather_simulated", true);
        b.pop();
        SPEC = b.build();
    }

    private SAConfig() {
    }
}
