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

    public static final ModConfigSpec.BooleanValue RECORDER_LOOPS = BUILDER
            .comment("Block recorder: find blocks that change in a cycle (redstone clocks, Create machines, deployer",
                    "farms) and keep each cycle once instead of every change. Past worlds replay them in step.")
            .define("recorder.loops", true);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_MAX_STEPS = BUILDER
            .comment("Block recorder loops: the most states one cycle may go through.")
            .defineInRange("recorder.loopMaxSteps", 8, 2, 32);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_CONFIRM = BUILDER
            .comment("Block recorder loops: whole cycles seen before a loop is believed. More is safer, fewer saves",
                    "more.")
            .defineInRange("recorder.loopConfirmCycles", 3, 2, 16);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_JITTER = BUILDER
            .comment("Block recorder loops: ticks a change may be off a loop's rhythm (machines whose speed doesn't",
                    "divide a tick). A change further off ends the loop.")
            .defineInRange("recorder.loopJitter", 2, 0, 200);

    public static final ModConfigSpec.DoubleValue RECORDER_LOOP_JITTER_SHARE = BUILDER
            .comment("Block recorder loops: share of a loop's period a change may be off its rhythm, when that is more",
                    "than loopJitter.")
            .defineInRange("recorder.loopJitterShare", 0.05, 0.0, 0.5);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_MAX_PERIOD = BUILDER
            .comment("Block recorder loops: the longest cycle looked for, in ticks.")
            .defineInRange("recorder.loopMaxPeriod", 72_000, 2, 10_000_000);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_TRACKERS = BUILDER
            .comment("Block recorder loops: blocks watched for a cycle at once (each about 1 KB). Blocks beyond it are",
                    "still found later by the quiet-time sweep.")
            .defineInRange("recorder.loopTrackers", 4096, 0, 1_000_000);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_IDLE_TICKS = BUILDER
            .comment("Block recorder loops: a watched block that hasn't changed for this many ticks is no longer watched.")
            .defineInRange("recorder.loopIdleTicks", 2400, 20, 10_000_000);

    public static final ModConfigSpec.DoubleValue RECORDER_LOOP_SWEEP_BUSY_MS = BUILDER
            .comment("Block recorder loops: the quiet-time sweep (closing stopped loops, folding loops out of what is",
                    "kept in memory and in sealed files) runs only while the server's average tick takes less than",
                    "this many milliseconds.")
            .defineInRange("recorder.loopSweepBusyMs", 25.0, 0.0, 1000.0);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_SWEEP_MICROS = BUILDER
            .comment("Block recorder loops: microseconds of each quiet tick the sweep may use.")
            .defineInRange("recorder.loopSweepMicros", 3000, 100, 1_000_000);

    public static final ModConfigSpec.IntValue RECORDER_LOOP_EXPAND = BUILDER
            .comment("Block recorder loops: a question about a stretch of time lists at most this many beats of one",
                    "loop; past that, its first and last beat in the stretch (enough to know the block at any moment).")
            .defineInRange("recorder.loopExpandMax", 256, 2, 1_000_000);

    public static final ModConfigSpec.BooleanValue RECORD_ENTITIES = BUILDER
            .comment("Entity recorder: record where every living entity (players, mobs, animals, NPCs) is, so past worlds",
                    "show them at their moment. Off: past worlds have no creatures.")
            .define("recorder.recordEntities", true);

    public static final ModConfigSpec.IntValue ENTITY_SAMPLE_TICKS = BUILDER
            .comment("Entity recorder: ticks between looks at every loaded entity.")
            .defineInRange("recorder.entitySampleTicks", 20, 1, 1200);

    public static final ModConfigSpec.DoubleValue ENTITY_MIN_MOVE = BUILDER
            .comment("Entity recorder: blocks an entity must move before it is recorded again.")
            .defineInRange("recorder.entityMinMove", 1.0, 0.0, 64.0);

    public static final ModConfigSpec.IntValue ENTITY_KEEP_ALIVE = BUILDER
            .comment("Entity recorder: an entity standing still is recorded again after this many ticks.")
            .defineInRange("recorder.entityKeepAlive", 600, 20, 72_000);

    public static final ModConfigSpec.IntValue ENTITY_SNAPSHOT_TICKS = BUILDER
            .comment("Entity recorder: ticks between full copies of an entity (its gear, name, health); between them only",
                    "its position is kept.")
            .defineInRange("recorder.entitySnapshotTicks", 24_000, 200, 10_000_000);

    public static final ModConfigSpec.IntValue ENTITY_WINDOW = BUILDER
            .comment("Entity recorder: how far back a past world looks for an entity's last record. An entity left",
                    "unloaded for longer is not shown there.")
            .defineInRange("recorder.entityWindow", 24_000, 600, 10_000_000);

    public static final ModConfigSpec.IntValue ENTITY_SEAL_RECORDS = BUILDER
            .comment("Entity recorder: records one region keeps in memory before they are sealed into a compressed file",
                    "(data/ringbearer_entities/). Every world save seals them too.")
            .defineInRange("recorder.entitySealRecords", 8192, 64, 1_000_000);

    public static final ModConfigSpec.ConfigValue<String> START_WORLD = BUILDER
            .comment("The world new players start in and respawn in without a bed: a dimension id such as",
                    "lotr_port:middle_earth, stormlight_archive:roshar or minecraft:overworld. Empty = the world installed",
                    "mods rank first (Middle-earth with the LOTR port, else Roshar), else the Overworld.",
                    "Read once, when a world is created: changing it later never moves an existing world.")
            .define("worlds.startWorld", "");

    public static final ModConfigSpec.EnumValue<com.porcupinestudios.ringbearer.api.map.MapFog> MAP_FOG = BUILDER
            .comment("The ink map's fog of war (api/docs/ink-map.md). FULL: land a player hasn't explored is black.",
                    "SEMI: the painted world map shows everywhere, but the block-by-block view only where the player has been.",
                    "NONE: the block-by-block view of every chunk the player's client has seen, and the painted map everywhere.")
            .defineEnum("map.fog", com.porcupinestudios.ringbearer.api.map.MapFog.SEMI);

    public static final ModConfigSpec.BooleanValue MAP_OP_FULL = BUILDER
            .comment("Operators see the whole map with no fog: the painted map everywhere and every chunk they have",
                    "explored. (Showing chunks the server generated that the operator never visited comes in a later version.)")
            .define("map.operatorsSeeAll", true);

    public static final ModConfigSpec.IntValue MAP_DEATH_POINTS = BUILDER
            .comment("How many of a player's latest deaths the map keeps as death points (0 keeps none).")
            .defineInRange("map.deathPoints", 5, 0, 100);

    public static final ModConfigSpec.DoubleValue RACE_DISCOVER_RANGE = BUILDER
            .comment("How close, in blocks, a player must see someone of a race to have discovered it (illusions may be",
                    "limited to races the player has discovered). 0: races are never discovered by sight.")
            .defineInRange("races.discoverRange", 16.0, 0.0, 64.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private ApiConfig() {}
}
