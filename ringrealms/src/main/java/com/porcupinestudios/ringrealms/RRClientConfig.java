package com.porcupinestudios.ringrealms;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client settings (Mods > Config). */
public final class RRClientConfig {
    public static final ModConfigSpec SPEC;
    /** Show colonists' names over their heads. */
    public static final ModConfigSpec.BooleanValue NAMES;
    /** Show a label over the plaque you look at. */
    public static final ModConfigSpec.BooleanValue PLAQUE_LABELS;
    /** How far away a red mark shows over a building with a problem (0: never). */
    public static final ModConfigSpec.IntValue PROBLEM_MARKS;
    /** Show what colonists say over their heads. */
    public static final ModConfigSpec.BooleanValue BARKS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        NAMES = b.comment("Show colonists' names over their heads.")
                .translation("ringrealms.configuration.names")
                .define("names", true);
        PLAQUE_LABELS = b.comment("Show a building's name, who is there and any problem over the plaque you look at.")
                .translation("ringrealms.configuration.plaque_labels")
                .define("plaque_labels", true);
        PROBLEM_MARKS = b.comment("How far away (blocks) a red mark shows over a building with a problem; 0 hides them.")
                .translation("ringrealms.configuration.problem_marks")
                .defineInRange("problem_marks", 48, 0, 256);
        BARKS = b.comment("Show what colonists say over their heads.")
                .translation("ringrealms.configuration.barks")
                .define("barks", true);
        SPEC = b.build();
    }

    private RRClientConfig() {}
}
