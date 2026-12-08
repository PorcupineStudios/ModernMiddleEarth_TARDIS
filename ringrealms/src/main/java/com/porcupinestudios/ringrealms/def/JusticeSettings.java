package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Phase 3's numbers: prejudice and friction, crime and catching it, sentences ({@code colony.json}, "justice"). */
public record JusticeSettings(Friction friction, Crime crime, Sentences sentences) {
    public static final JusticeSettings DEFAULT = new JusticeSettings(Friction.DEFAULT, Crime.DEFAULT,
            Sentences.DEFAULT);
    public static final Codec<JusticeSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Friction.CODEC.optionalFieldOf("friction", Friction.DEFAULT).forGetter(JusticeSettings::friction),
            Crime.CODEC.optionalFieldOf("crime", Crime.DEFAULT).forGetter(JusticeSettings::crime),
            Sentences.CODEC.optionalFieldOf("sentences", Sentences.DEFAULT).forGetter(JusticeSettings::sentences))
            .apply(i, JusticeSettings::new));

    /**
     * @param acclimationPerDay acclimation gained a day (0 a newcomer, 1 fully of the colony's view)
     * @param moralityPullPerDay share of the gap to the race's natural morality closed a day
     * @param hateBelow opinion under which colonists hate living and working together
     * @param quarrelPerDay chance a day that two who hate each other at -100 quarrel (scaled by the opinion)
     * @param assaultShare share of quarrels that come to blows
     * @param murderShare share of assaults by an evil colonist that kill
     * @param assaultDamage health an assault takes
     * @param peacePerGuard each working guard cuts quarrels and crime by this share (multiplied)
     */
    public record Friction(double acclimationPerDay, double moralityPullPerDay, double hateBelow, double quarrelPerDay,
            double assaultShare, double murderShare, double assaultDamage, double peacePerGuard) {
        public static final Friction DEFAULT = new Friction(0.02, 0.05, -25, 0.6, 0.3, 0.05, 30, 0.12);
        public static final Codec<Friction> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("acclimation_per_day", DEFAULT.acclimationPerDay)
                        .forGetter(Friction::acclimationPerDay),
                Codec.DOUBLE.optionalFieldOf("morality_pull_per_day", DEFAULT.moralityPullPerDay)
                        .forGetter(Friction::moralityPullPerDay),
                Codec.DOUBLE.optionalFieldOf("hate_below", DEFAULT.hateBelow).forGetter(Friction::hateBelow),
                Codec.DOUBLE.optionalFieldOf("quarrel_per_day", DEFAULT.quarrelPerDay)
                        .forGetter(Friction::quarrelPerDay),
                Codec.DOUBLE.optionalFieldOf("assault_share", DEFAULT.assaultShare).forGetter(Friction::assaultShare),
                Codec.DOUBLE.optionalFieldOf("murder_share", DEFAULT.murderShare).forGetter(Friction::murderShare),
                Codec.DOUBLE.optionalFieldOf("assault_damage", DEFAULT.assaultDamage)
                        .forGetter(Friction::assaultDamage),
                Codec.DOUBLE.optionalFieldOf("peace_per_guard", DEFAULT.peacePerGuard)
                        .forGetter(Friction::peacePerGuard))
                .apply(i, Friction::new));
    }

    /**
     * @param moodBelow colonists under this mood may steal
     * @param theftPerDay chance a day of a theft at mood 0 by a neutral colonist (evil ones twice as likely)
     * @param stealMax most items one theft takes
     * @param desertMoodBelow colonists under this mood may desert
     * @param desertPerDay chance a day of desertion at mood 0
     * @param escapePerDay chance a day a prisoner or unwatched slave tries to escape
     * @param guardCatch chance each working guard catches a crime
     * @param witnessCatch chance a witness sees a crime (with anyone else in the colony)
     * @param falseWitnessPerDay chance a day an evil colonist accuses someone they hate of a theft never done
     * @param corruption chance an evil official (guard, witness, judge) takes a bribe, before their race's
     *                   corruption resistance and traits
     * @param caseDays open cases nobody judges are dropped after this many days
     * @param judgeBase chance a judge gets a verdict right with no skill; each skill level adds {@code judgePerSkill}
     * @param judgePerSkill see {@code judgeBase}
     */
    public record Crime(double moodBelow, double theftPerDay, int stealMax, double desertMoodBelow,
            double desertPerDay, double escapePerDay, double guardCatch, double witnessCatch,
            double falseWitnessPerDay, double corruption, double caseDays, double judgeBase, double judgePerSkill) {
        public static final Crime DEFAULT = new Crime(35, 0.4, 8, 15, 0.3, 0.3, 0.3, 0.25, 0.02, 0.5, 5, 0.7, 0.015);
        public static final Codec<Crime> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("mood_below", DEFAULT.moodBelow).forGetter(Crime::moodBelow),
                Codec.DOUBLE.optionalFieldOf("theft_per_day", DEFAULT.theftPerDay).forGetter(Crime::theftPerDay),
                Codec.INT.optionalFieldOf("steal_max", DEFAULT.stealMax).forGetter(Crime::stealMax),
                Codec.DOUBLE.optionalFieldOf("desert_mood_below", DEFAULT.desertMoodBelow)
                        .forGetter(Crime::desertMoodBelow),
                Codec.DOUBLE.optionalFieldOf("desert_per_day", DEFAULT.desertPerDay).forGetter(Crime::desertPerDay),
                Codec.DOUBLE.optionalFieldOf("escape_per_day", DEFAULT.escapePerDay).forGetter(Crime::escapePerDay),
                Codec.DOUBLE.optionalFieldOf("guard_catch", DEFAULT.guardCatch).forGetter(Crime::guardCatch),
                Codec.DOUBLE.optionalFieldOf("witness_catch", DEFAULT.witnessCatch).forGetter(Crime::witnessCatch),
                Codec.DOUBLE.optionalFieldOf("false_witness_per_day", DEFAULT.falseWitnessPerDay)
                        .forGetter(Crime::falseWitnessPerDay),
                Codec.DOUBLE.optionalFieldOf("corruption", DEFAULT.corruption).forGetter(Crime::corruption),
                Codec.DOUBLE.optionalFieldOf("case_days", DEFAULT.caseDays).forGetter(Crime::caseDays),
                Codec.DOUBLE.optionalFieldOf("judge_base", DEFAULT.judgeBase).forGetter(Crime::judgeBase),
                Codec.DOUBLE.optionalFieldOf("judge_per_skill", DEFAULT.judgePerSkill).forGetter(Crime::judgePerSkill))
                .apply(i, Crime::new));
    }

    /**
     * @param punishments per crime, the punishment when no policy names one (fine, prison, labour, exile, enslave,
     *                    execute)
     * @param days per crime, the days a prison or labour sentence lasts
     * @param cell the room type prisoners are held in (one prisoner a bed)
     */
    public record Sentences(Map<String, String> punishments, Map<String, Double> days, ResourceLocation cell) {
        public static final Sentences DEFAULT = new Sentences(
                Map.of("theft", "prison", "assault", "prison", "murder", "execute", "desertion", "prison",
                        "escape", "prison", "false_witness", "fine"),
                Map.of("theft", 3.0, "assault", 5.0, "murder", 20.0, "desertion", 5.0, "escape", 5.0,
                        "false_witness", 2.0),
                ResourceLocation.fromNamespaceAndPath("ringrealms", "cell"));
        public static final Codec<Sentences> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("punishments", DEFAULT.punishments)
                        .forGetter(Sentences::punishments),
                Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("days", DEFAULT.days)
                        .forGetter(Sentences::days),
                ResourceLocation.CODEC.optionalFieldOf("cell", DEFAULT.cell).forGetter(Sentences::cell))
                .apply(i, Sentences::new));
    }
}
