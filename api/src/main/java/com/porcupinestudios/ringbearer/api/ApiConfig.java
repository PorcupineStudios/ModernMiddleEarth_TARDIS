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

    public static final ModConfigSpec.IntValue RECORDER_SEAL_RECORDS = BUILDER
            .comment("Block recorder: changes one region (32 x 32 chunks) keeps in memory before they are sealed",
                    "into a compressed file (data/ringbearer_blocks/). Every world save seals them too.")
            .defineInRange("recorder.sealRecords", 4096, 64, 1_000_000);

    public static final ModConfigSpec.IntValue RECORDER_MERGE_TICKS = BUILDER
            .comment("Block recorder: natural changes to one block (water spreading, crops, leaves) within this many",
                    "ticks of each other are kept as one change. 0 keeps every one.")
            .defineInRange("recorder.mergeTicks", 1200, 0, 72_000);

    public static final ModConfigSpec.IntValue RECORDER_CACHED_SEGMENTS = BUILDER
            .comment("Block recorder: sealed segments kept in memory after being read (past worlds read them).")
            .defineInRange("recorder.cachedSegments", 16, 1, 1024);

    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> RECORDER_SKIP_DIMENSIONS = BUILDER
            .comment("Block recorder: dimensions never recorded (ids). Mods exclude their own too (TARDIS interiors,",
                    "past worlds).")
            .defineListAllowEmpty("recorder.skipDimensions", java.util.List.of(), () -> "", o -> o instanceof String);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ApiConfig() {}
}
