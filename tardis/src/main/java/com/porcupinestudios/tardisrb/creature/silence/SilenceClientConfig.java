package com.porcupinestudios.tardisrb.creature.silence;

import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/** What the Silence may do to a player's own screen (client config, in Mods > Config like the rest). */
public final class SilenceClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue FORGET_WOUNDS = BUILDER
            .comment("After you forget a Silent, the health bar shows the health you remember having for a while,"
                    + " not the wounds it left. The true bar comes back when anything else hurts you, when you are"
                    + " badly hurt, or in time.")
            .define("forgetWounds", true);
    public static final ModConfigSpec.BooleanValue BLINK = BUILDER
            .comment("A moment of black when a memory is lost. Turn it off if flashes trouble you.")
            .define("blink", true);

    private static final ModConfigSpec SPEC = BUILDER.build();

    private SilenceClientConfig() {}

    static void register() {
        ModLoadingContext.get().getActiveContainer().registerConfig(ModConfig.Type.CLIENT, SPEC,
                "tardis_rb-silence-client.toml");
    }
}
