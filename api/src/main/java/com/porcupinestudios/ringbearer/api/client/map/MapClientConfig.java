package com.porcupinestudios.ringbearer.api.client.map;

import net.neoforged.neoforge.common.ModConfigSpec;

/** The ink map's client settings (ringbearer_api-map-client.toml). */
public final class MapClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<String> STYLE = BUILDER
            .comment("The map style to draw every world in (a map_styles id such as ringbearer_api:ink).",
                    "Empty: each world's own style.")
            .define("map.style", "");

    public static final ModConfigSpec.IntValue CHUNKS_PER_TICK = BUILDER
            .comment("How many chunks the map reads each tick at most (more fills the map faster, costs more frame time).")
            .defineInRange("map.chunksPerTick", 4, 1, 64);

    public static final ModConfigSpec.IntValue RESCAN_RADIUS = BUILDER
            .comment("Chunks around the player read again every few seconds, so building shows on the map (0: only on load).")
            .defineInRange("map.rescanRadius", 2, 0, 8);

    public static final ModConfigSpec.IntValue TILE_TEXTURES = BUILDER
            .comment("Full-detail map tiles kept on the graphics card (each 1 MB, 512 x 512 blocks).")
            .defineInRange("map.tileTextures", 48, 8, 256);

    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> LAYERS_OFF = BUILDER
            .comment("Map layers turned off in the map's options (layer ids, such as ringbearer_api:labels).")
            .defineListAllowEmpty("map.layersOff", java.util.List.of(), () -> "", o -> o instanceof String);

    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> LAYERS_ON = BUILDER
            .comment("Map layers turned on in the map's options that are off unless chosen.")
            .defineListAllowEmpty("map.layersOn", java.util.List.of(), () -> "", o -> o instanceof String);

    public static final ModConfigSpec.BooleanValue FULLSCREEN = BUILDER
            .comment("The map opens fullscreen, without its frame.")
            .define("map.fullscreen", false);

    public static final ModConfigSpec.BooleanValue SHOW_CURSOR_INFO = BUILDER
            .comment("Show the biome and coordinates under the mouse.")
            .define("map.cursorInfo", true);

    public static final ModConfigSpec.BooleanValue WAYPOINT_NAMES = BUILDER
            .comment("Write waypoints' names beside them.")
            .define("map.waypointNames", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private MapClientConfig() {}
}
