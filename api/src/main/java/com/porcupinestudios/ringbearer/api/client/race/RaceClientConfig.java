package com.porcupinestudios.ringbearer.api.client.race;

import net.neoforged.neoforge.common.ModConfigSpec;

/** CLIENT config for how races are drawn ({@code ringbearer_api-race-client.toml}). */
public final class RaceClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue RACE_SKINS = BUILDER
            .comment("Draw players as their race (body and skin) instead of as vanilla players. Was the LOTR port's",
                    "race.skins.")
            .define("race.skins", true);

    public static final ModConfigSpec.BooleanValue OWN_SKINS = BUILDER
            .comment("Races with own_skin draw each player's own skin, converted to the race body (hair, hobbit feet,",
                    "elf ears), instead of the race's skin. Was the LOTR port's race.ownSkins.")
            .define("race.ownSkins", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private RaceClientConfig() {}
}
