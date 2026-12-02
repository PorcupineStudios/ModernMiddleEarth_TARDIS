package com.porcupinestudios.ringbearer.api;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server settings of the shared API. Shown in the mods list config screen and applied live. */
public final class ApiConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue RECORD_BLOCK_CHANGES = BUILDER
            .comment("Record blocks placed and broken by entities in the world history log.",
                    "Time travel rebuilds the past from this log, so turning it off leaves gaps in the past.")
            .define("history.recordBlockChanges", true);

    public static final ModConfigSpec.IntValue HISTORY_SEGMENT_ENTRIES = BUILDER
            .comment("How many of the newest history entries stay in memory before they are sealed into a",
                    "compressed segment file on disk (data/ringbearer_history/). Lower saves memory, higher saves files.")
            .defineInRange("history.segmentEntries", 4096, 64, 1_000_000);

    public static final ModConfigSpec.IntValue HISTORY_CACHED_SEGMENTS = BUILDER
            .comment("How many sealed history segments stay in memory after being read (time travel reads the",
                    "ones round the moment visited).")
            .defineInRange("history.cachedSegments", 4, 1, 256);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ApiConfig() {}
}
