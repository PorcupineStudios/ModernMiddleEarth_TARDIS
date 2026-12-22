package com.porcupinestudios.ringbearer.api.scry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * How one art of scrying sees, tuned by the mod whose art it is (read with {@link #MAP_CODEC} among that mod's own
 * settings; LOTR: {@code palantir/settings.json}). Every field is optional.
 *
 * @param vagueClarity how clearly a place, or a player who isn't linked, is shown (0 to 1; 0.75 or more is clear)
 * @param vague how far and how finely a vague vision is drawn
 * @param full how far and how finely a clear vision is drawn
 * @param vagueOffset a vaguely seen player's vision is centred up to this many blocks away from them
 * @param refreshTicks how often an open vision is redrawn
 * @param exhaustionPerSecond food exhaustion while gazing
 * @param senseChance chance that a player who isn't linked feels watched when they are looked upon
 * @param winViewTicks the winner of a battle sees the loser clearly for this long
 * @param loseCooldownTicks the loser of a battle can't gaze for this long
 * @param loserEffects effects on whoever loses a battle of wills
 * @param battle the rhythm and strength of a battle of wills
 */
public record ScrySettings(double vagueClarity, Reach vague, Reach full, int vagueOffset, int refreshTicks,
        float exhaustionPerSecond, double senseChance, int winViewTicks, int loseCooldownTicks,
        List<MobEffectInstance> loserEffects, Battle battle) {

    /**
     * @param radius blocks from the centre
     * @param step blocks between two drawn columns
     * @param maxFigures most creatures and people shown
     */
    public record Reach(int radius, int step, int maxFigures) {
        public static final Codec<Reach> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 64).fieldOf("radius").forGetter(Reach::radius),
                Codec.intRange(1, 16).fieldOf("step").forGetter(Reach::step),
                Codec.intRange(0, 256).optionalFieldOf("max_figures", 48).forGetter(Reach::maxFigures))
                .apply(i, Reach::new));
    }

    /**
     * {@link WillBattle.Rules}, plus how much a player's experience adds to their will.
     *
     * @param levelBonus will added per experience level
     * @param levelCap levels past this add nothing
     */
    public record Battle(int pulsePeriod, double beatWindow, double strongPush, double weakPush, int pushCooldown,
            int maxTicks, double defenderDrift, double levelBonus, int levelCap) {
        public static final Battle DEFAULT = new Battle(20, 0.25, 0.07, -0.02, 3, 1200, 0.0004, 0.01, 30);
        public static final Codec<Battle> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(4, 200).optionalFieldOf("pulse_period", 20).forGetter(Battle::pulsePeriod),
                Codec.doubleRange(0.05, 1).optionalFieldOf("beat_window", 0.25).forGetter(Battle::beatWindow),
                Codec.DOUBLE.optionalFieldOf("strong_push", 0.07).forGetter(Battle::strongPush),
                Codec.DOUBLE.optionalFieldOf("weak_push", -0.02).forGetter(Battle::weakPush),
                Codec.intRange(0, 200).optionalFieldOf("push_cooldown", 3).forGetter(Battle::pushCooldown),
                Codec.intRange(20, 72000).optionalFieldOf("max_ticks", 1200).forGetter(Battle::maxTicks),
                Codec.DOUBLE.optionalFieldOf("defender_drift", 0.0004).forGetter(Battle::defenderDrift),
                Codec.DOUBLE.optionalFieldOf("level_bonus", 0.01).forGetter(Battle::levelBonus),
                Codec.intRange(0, 1000).optionalFieldOf("level_cap", 30).forGetter(Battle::levelCap))
                .apply(i, Battle::new));

        public WillBattle.Rules rules() {
            return new WillBattle.Rules(pulsePeriod, beatWindow, strongPush, weakPush, pushCooldown, maxTicks,
                    defenderDrift);
        }
    }

    public static final ScrySettings DEFAULT = new ScrySettings(0.35, new Reach(32, 4, 24), new Reach(24, 1, 48), 24,
            20, 0.05f, 0.25, 1200, 1200, List.of(), Battle.DEFAULT);

    public static final MapCodec<ScrySettings> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.doubleRange(0, 1).optionalFieldOf("vague_clarity", 0.35).forGetter(ScrySettings::vagueClarity),
            Reach.CODEC.optionalFieldOf("vague", DEFAULT.vague()).forGetter(ScrySettings::vague),
            Reach.CODEC.optionalFieldOf("full", DEFAULT.full()).forGetter(ScrySettings::full),
            Codec.intRange(0, 512).optionalFieldOf("vague_offset", 24).forGetter(ScrySettings::vagueOffset),
            Codec.intRange(1, 1200).optionalFieldOf("refresh_ticks", 20).forGetter(ScrySettings::refreshTicks),
            Codec.FLOAT.optionalFieldOf("exhaustion_per_second", 0.05f).forGetter(ScrySettings::exhaustionPerSecond),
            Codec.doubleRange(0, 1).optionalFieldOf("sense_chance", 0.25).forGetter(ScrySettings::senseChance),
            Codec.intRange(0, 1_000_000).optionalFieldOf("win_view_ticks", 1200).forGetter(ScrySettings::winViewTicks),
            Codec.intRange(0, 1_000_000).optionalFieldOf("lose_cooldown_ticks", 1200)
                    .forGetter(ScrySettings::loseCooldownTicks),
            MobEffectInstance.CODEC.listOf().optionalFieldOf("loser_effects", List.of())
                    .forGetter(ScrySettings::loserEffects),
            Battle.CODEC.optionalFieldOf("battle", Battle.DEFAULT).forGetter(ScrySettings::battle))
            .apply(i, ScrySettings::new));
}
