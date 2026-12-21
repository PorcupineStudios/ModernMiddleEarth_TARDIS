package com.porcupinestudios.lotrport.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/**
 * A player's progress in the Grey Wanderer's welcome quest (LOTRMiniQuestWelcome), stored on the player and kept on
 * death. Immutable.
 *
 * @param dataVersion saved layout version; bump it and migrate in {@link #CODEC} when the layout changes
 * @param stage how far the player has got: one of {@link GreyWanderer}'s stages, {@link GreyWanderer#DONE} at the end
 * @param nextVisit game time (overworld clock) the wanderer may next come to the player; -1 before their first spawn
 * @param wanderer the wanderer that came to them, while he's still around
 */
public record WelcomeQuest(int dataVersion, int stage, long nextVisit, Optional<UUID> wanderer) {
    public static final int DATA_VERSION = 1;
    public static final WelcomeQuest EMPTY = new WelcomeQuest(DATA_VERSION, 0, -1, Optional.empty());

    public static final Codec<WelcomeQuest> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("dataVersion", DATA_VERSION).forGetter(WelcomeQuest::dataVersion),
            Codec.INT.optionalFieldOf("stage", 0).forGetter(WelcomeQuest::stage),
            Codec.LONG.optionalFieldOf("next_visit", -1L).forGetter(WelcomeQuest::nextVisit),
            UUIDUtil.CODEC.optionalFieldOf("wanderer").forGetter(WelcomeQuest::wanderer))
            .apply(i, (version, stage, next, wanderer) -> new WelcomeQuest(DATA_VERSION, stage, next, wanderer)));

    public boolean done() {
        return stage >= GreyWanderer.DONE;
    }

    public WelcomeQuest withStage(int value) {
        return new WelcomeQuest(DATA_VERSION, value, nextVisit, wanderer);
    }

    public WelcomeQuest withVisit(long next, Optional<UUID> who) {
        return new WelcomeQuest(DATA_VERSION, stage, next, who);
    }
}
