package com.porcupinestudios.lotrport.palantir;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * Palantír tuning, {@code data/<ns>/palantir/settings.json} (reloaded with /reload). Every field is optional.
 *
 * @param vagueClarity how clearly a stone shows a place, or a player who holds no stone (0 to 1)
 * @param vague how far and how finely a vague vision is drawn
 * @param full how far and how finely a clear vision is drawn
 * @param vagueOffset a vaguely seen player's vision is centred up to this many blocks away from them
 * @param refreshTicks how often an open vision is redrawn
 * @param exhaustionPerSecond food exhaustion while gazing
 * @param senseChance chance that a player without a stone feels watched when a stone is turned on them
 * @param winViewTicks the winner of a battle sees the loser clearly for this long, stone or not
 * @param loseCooldownTicks the loser of a battle can't use a stone for this long
 * @param loserEffects effects on whoever loses a battle of wills
 * @param crafted how a crafted stone (one of a player's own, not one of the seven) serves in battle and draws the Eye
 * @param battle the rhythm and strength of a battle of wills
 * @param eye the Eye, which may seize a gaze (useful and dangerous in singleplayer)
 */
public record PalantirSettings(double vagueClarity, Reach vague, Reach full, int vagueOffset, int refreshTicks,
        float exhaustionPerSecond, double senseChance, int winViewTicks, int loseCooldownTicks,
        List<MobEffectInstance> loserEffects, Crafted crafted, Battle battle, Eye eye) {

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
     * A crafted stone's will, Eye chance and colour (the seven have theirs in {@code palantir_stone/*.json}).
     */
    public record Crafted(double will, double eyeChance, int color) {
        public static final Crafted DEFAULT = new Crafted(0.8, 1.5, 0x5A6478);
        public static final Codec<Crafted> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0.05, 10).optionalFieldOf("will", 0.8).forGetter(Crafted::will),
                Codec.doubleRange(0, 100).optionalFieldOf("eye_chance", 1.5).forGetter(Crafted::eyeChance),
                StoneDef.COLOR.optionalFieldOf("color", 0x5A6478).forGetter(Crafted::color))
                .apply(i, Crafted::new));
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

    /**
     * @param chance chance that the Eye seizes a gaze, times the stone's {@code eye_chance}
     * @param will the Eye's will
     * @param accuracy chance the Eye pushes on each pulse (else it pushes off the pulse)
     * @param spared players pledged to one of these factions are never seized
     * @param clarityTicks after beating the Eye, every vision is clear for this long
     */
    public record Eye(double chance, double will, double accuracy, List<ResourceLocation> spared, int clarityTicks) {
        public static final Eye DEFAULT = new Eye(0.08, 1.0, 0.7, List.of(), 6000);
        public static final Codec<Eye> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).optionalFieldOf("chance", 0.08).forGetter(Eye::chance),
                Codec.DOUBLE.optionalFieldOf("will", 1.0).forGetter(Eye::will),
                Codec.doubleRange(0, 1).optionalFieldOf("accuracy", 0.7).forGetter(Eye::accuracy),
                ResourceLocation.CODEC.listOf().optionalFieldOf("spared_factions", List.of()).forGetter(Eye::spared),
                Codec.intRange(0, 1_000_000).optionalFieldOf("clarity_ticks", 6000).forGetter(Eye::clarityTicks))
                .apply(i, Eye::new));
    }

    public static final PalantirSettings DEFAULT = new PalantirSettings(0.35, new Reach(32, 4, 24),
            new Reach(24, 1, 48), 24, 20, 0.05f, 0.25, 1200, 1200, List.of(), Crafted.DEFAULT, Battle.DEFAULT,
            Eye.DEFAULT);

    public static final Codec<PalantirSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(0, 1).optionalFieldOf("vague_clarity", 0.35).forGetter(PalantirSettings::vagueClarity),
            Reach.CODEC.optionalFieldOf("vague", DEFAULT.vague()).forGetter(PalantirSettings::vague),
            Reach.CODEC.optionalFieldOf("full", DEFAULT.full()).forGetter(PalantirSettings::full),
            Codec.intRange(0, 512).optionalFieldOf("vague_offset", 24).forGetter(PalantirSettings::vagueOffset),
            Codec.intRange(1, 1200).optionalFieldOf("refresh_ticks", 20).forGetter(PalantirSettings::refreshTicks),
            Codec.FLOAT.optionalFieldOf("exhaustion_per_second", 0.05f)
                    .forGetter(PalantirSettings::exhaustionPerSecond),
            Codec.doubleRange(0, 1).optionalFieldOf("sense_chance", 0.25).forGetter(PalantirSettings::senseChance),
            Codec.intRange(0, 1_000_000).optionalFieldOf("win_view_ticks", 1200)
                    .forGetter(PalantirSettings::winViewTicks),
            Codec.intRange(0, 1_000_000).optionalFieldOf("lose_cooldown_ticks", 1200)
                    .forGetter(PalantirSettings::loseCooldownTicks),
            MobEffectInstance.CODEC.listOf().optionalFieldOf("loser_effects", List.of())
                    .forGetter(PalantirSettings::loserEffects),
            Crafted.CODEC.optionalFieldOf("crafted", Crafted.DEFAULT).forGetter(PalantirSettings::crafted),
            Battle.CODEC.optionalFieldOf("battle", Battle.DEFAULT).forGetter(PalantirSettings::battle),
            Eye.CODEC.optionalFieldOf("eye", Eye.DEFAULT).forGetter(PalantirSettings::eye))
            .apply(i, PalantirSettings::new));
}
