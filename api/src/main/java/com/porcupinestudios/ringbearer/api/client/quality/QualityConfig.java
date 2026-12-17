package com.porcupinestudios.ringbearer.api.client.quality;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client settings of the quality presets (file ringbearer_api-quality-client.toml). */
public final class QualityConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue ASK_ON_FIRST_LAUNCH = BUILDER
            .comment("Show the quality preset screen the first time the game reaches the title screen (while",
                    "quality.chosenPreset is empty).")
            .define("quality.askOnFirstLaunch", true);

    public static final ModConfigSpec.ConfigValue<String> CHOSEN_PRESET = BUILDER
            .comment("The preset last applied (potato, low, medium, high, ultra, or keep for the player's own settings).",
                    "Empty: not asked yet, so the screen shows at the next launch. Changing it here applies nothing.")
            .define("quality.chosenPreset", "");

    public static final ModConfigSpec.BooleanValue OPTIONS_BUTTON = BUILDER
            .comment("Show a Quality presets button in the Options screen to choose again.")
            .define("quality.optionsButton", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private QualityConfig() {}
}
