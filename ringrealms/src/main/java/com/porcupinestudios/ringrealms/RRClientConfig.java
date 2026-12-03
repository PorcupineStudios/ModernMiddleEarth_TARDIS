package com.porcupinestudios.ringrealms;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client settings (Mods > Config). */
public final class RRClientConfig {
    public static final ModConfigSpec SPEC;
    /** Show colonists' names over their heads. */
    public static final ModConfigSpec.BooleanValue NAMES;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        NAMES = b.comment("Show colonists' names over their heads.")
                .translation("ringrealms.configuration.names")
                .define("names", true);
        SPEC = b.build();
    }

    private RRClientConfig() {}
}
