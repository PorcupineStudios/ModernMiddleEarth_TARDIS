package com.porcupinestudios.ringrealms;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common settings (Mods > Config). Server-wide switches and difficulty live here; tuning numbers are data
 * ({@code ringrealms/settings/colony.json}) so packs and KubeJS can change them with {@code /reload}.
 */
public final class RRConfig {
    public static final ModConfigSpec SPEC;
    /** Prestige a player needs to found a colony. */
    public static final ModConfigSpec.IntValue FOUNDING_PRESTIGE;
    /** Colonies one player may own. */
    public static final ModConfigSpec.IntValue MAX_COLONIES;
    /** Difficulty: how fast needs fall. */
    public static final ModConfigSpec.DoubleValue NEED_DECAY;
    /** Difficulty: how much work colonists get done. */
    public static final ModConfigSpec.DoubleValue WORK_SPEED;
    /** Difficulty: whether colonists can starve to death (off: they stop at sick in bed). */
    public static final ModConfigSpec.BooleanValue STARVATION_KILLS;
    /** Difficulty: whether mental breaks happen. */
    public static final ModConfigSpec.BooleanValue BREAKS;
    /** Newcomers arrive on their own. */
    public static final ModConfigSpec.BooleanValue IMMIGRATION;
    /** Colonist bodies walk near players (off: colonies are only simulated, for very busy servers). */
    public static final ModConfigSpec.BooleanValue BODIES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.comment("Founding").push("founding");
        FOUNDING_PRESTIGE = b.comment("Prestige a player needs to found a colony (Ring Realms' prestige comes later; "
                        + "until then every player has 0, so leave this at 0).")
                .translation("ringrealms.configuration.founding_prestige")
                .defineInRange("founding_prestige", 0, 0, 1_000_000);
        MAX_COLONIES = b.comment("How many colonies one player may own.")
                .translation("ringrealms.configuration.max_colonies")
                .defineInRange("max_colonies", 5, 1, 100);
        b.pop();
        b.comment("Difficulty").push("difficulty");
        NEED_DECAY = b.comment("How fast colonists' needs fall (1 = as the data says, 0.5 = half as fast).")
                .translation("ringrealms.configuration.need_decay")
                .defineInRange("need_decay", 1.0, 0.1, 5.0);
        WORK_SPEED = b.comment("How much work colonists get done (1 = as the data says).")
                .translation("ringrealms.configuration.work_speed")
                .defineInRange("work_speed", 1.0, 0.1, 10.0);
        STARVATION_KILLS = b.comment("Starving colonists die in the end. Off: they stay sick in bed until fed.")
                .translation("ringrealms.configuration.starvation_kills")
                .define("starvation_kills", true);
        BREAKS = b.comment("Unhappy colonists have mental breaks (sulking, binges, wandering off).")
                .translation("ringrealms.configuration.breaks")
                .define("breaks", true);
        b.pop();
        b.comment("Colonies").push("colonies");
        IMMIGRATION = b.comment("Newcomers arrive on their own when a colony has beds, food and a good mood.")
                .translation("ringrealms.configuration.immigration")
                .define("immigration", true);
        BODIES = b.comment("Colonists walk about as bodies near players. Off: colonies are only simulated.")
                .translation("ringrealms.configuration.bodies")
                .define("bodies", true);
        b.pop();
        SPEC = b.build();
    }


    private RRConfig() {}
}
