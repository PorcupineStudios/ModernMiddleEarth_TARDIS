package com.porcupinestudios.tardisrb.creature.ood;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The Ood's numbers ({@code data/<ns>/tardis/ood/tuning/main.json}, merged across packs, live on {@code /reload}). A
 * number a pack leaves out keeps the default written here.
 */
public record OodTuning(Field field, Grief grief, Regard regard, Rage rage, Damper damper, Choir choir, Life life) {

    /**
     * The telepathic field ({@link OodSong#felt}). Levels are the show's "Basic 5" scale.
     *
     * @param resting the level where nothing is wrong
     * @param halfLife ticks for a grief to fade by half
     * @param radius how far a grief is felt; it falls off evenly to nothing there
     * @param merge griefs nearer than this become one
     * @param forget a grief below this is dropped
     * @param max the most one place can hold
     * @param calm red eyes clear below this
     * @param uneasy the Ood start to say so
     * @param redEye captives turn at this
     * @param psychic the field itself hurts people, and free Ood turn too
     * @param psychicDamage damage every two seconds at that level
     */
    public record Field(double resting, int halfLife, double radius, double merge, double forget, double max, double calm,
            double uneasy, double redEye, double psychic, float psychicDamage) {
        static final Codec<Field> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("resting", 5.0).forGetter(Field::resting),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("half_life", 6000).forGetter(Field::halfLife),
                Codec.doubleRange(1, 256).optionalFieldOf("radius", 48.0).forGetter(Field::radius),
                Codec.DOUBLE.optionalFieldOf("merge", 12.0).forGetter(Field::merge),
                Codec.DOUBLE.optionalFieldOf("forget", 0.5).forGetter(Field::forget),
                Codec.DOUBLE.optionalFieldOf("max", 150.0).forGetter(Field::max),
                Codec.DOUBLE.optionalFieldOf("calm", 14.0).forGetter(Field::calm),
                Codec.DOUBLE.optionalFieldOf("uneasy", 18.0).forGetter(Field::uneasy),
                Codec.DOUBLE.optionalFieldOf("red_eye", 30.0).forGetter(Field::redEye),
                Codec.DOUBLE.optionalFieldOf("psychic", 70.0).forGetter(Field::psychic),
                Codec.FLOAT.optionalFieldOf("psychic_damage", 2.0f).forGetter(Field::psychicDamage))
                .apply(i, Field::new));
    }

    /** Grief added by a hurt, a death, an order to a captive, a broken block of the Ood Brain; taken by a communion. */
    public record Grief(double hurt, double death, double order, double brain, double communion) {
        static final Codec<Grief> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("hurt", 4.0).forGetter(Grief::hurt),
                Codec.DOUBLE.optionalFieldOf("death", 25.0).forGetter(Grief::death),
                Codec.DOUBLE.optionalFieldOf("order", 2.0).forGetter(Grief::order),
                Codec.DOUBLE.optionalFieldOf("brain", 40.0).forGetter(Grief::brain),
                Codec.DOUBLE.optionalFieldOf("communion", 60.0).forGetter(Grief::communion))
                .apply(i, Grief::new));
    }

    /**
     * What moves a player's standing, and where it changes name.
     *
     * @param selfDefence the share of hurt and death that counts when the Ood was red-eyed
     */
    public record Regard(int feared, int friend, int kin, int limit, int hurt, int death, int order, int brain, int fed,
            int sphere, int freed, int communion, double selfDefence) {
        static final Codec<Regard> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("feared", -20).forGetter(Regard::feared),
                Codec.INT.optionalFieldOf("friend", 15).forGetter(Regard::friend),
                Codec.INT.optionalFieldOf("kin", 60).forGetter(Regard::kin),
                Codec.INT.optionalFieldOf("limit", 100).forGetter(Regard::limit),
                Codec.INT.optionalFieldOf("hurt", -4).forGetter(Regard::hurt),
                Codec.INT.optionalFieldOf("death", -30).forGetter(Regard::death),
                Codec.INT.optionalFieldOf("order", -1).forGetter(Regard::order),
                Codec.INT.optionalFieldOf("brain", -60).forGetter(Regard::brain),
                Codec.INT.optionalFieldOf("fed", 3).forGetter(Regard::fed),
                Codec.INT.optionalFieldOf("sphere", 5).forGetter(Regard::sphere),
                Codec.INT.optionalFieldOf("freed", 6).forGetter(Regard::freed),
                Codec.INT.optionalFieldOf("communion", 2).forGetter(Regard::communion),
                Codec.DOUBLE.optionalFieldOf("self_defence", 0.2).forGetter(Regard::selfDefence))
                .apply(i, Regard::new));

        public Standing of(int score) {
            return score >= kin ? Standing.KIN : score >= friend ? Standing.FRIEND
                    : score <= feared ? Standing.FEARED : Standing.STRANGER;
        }
    }

    /** A red-eyed Ood: how far it passes, the sphere's shock (damage, reach, ticks of slowness), its pace when hunting. */
    public record Rage(double spread, float shock, double reach, int stun, double pace, float bite) {
        static final Codec<Rage> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("spread", 12.0).forGetter(Rage::spread),
                Codec.FLOAT.optionalFieldOf("shock", 6.0f).forGetter(Rage::shock),
                Codec.DOUBLE.optionalFieldOf("reach", 3.0).forGetter(Rage::reach),
                Codec.INT.optionalFieldOf("stun", 40).forGetter(Rage::stun),
                Codec.DOUBLE.optionalFieldOf("pace", 1.0).forGetter(Rage::pace),
                Codec.FLOAT.optionalFieldOf("bite", 3.0f).forGetter(Rage::bite))
                .apply(i, Rage::new));
    }

    public record Damper(int radius) {
        static final Codec<Damper> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 128).optionalFieldOf("radius", 24).forGetter(Damper::radius))
                .apply(i, Damper::new));
    }

    /**
     * Communion ({@link Communion}).
     *
     * @param singers how many must sing
     * @param most how many are called at most
     * @param gather how far singers are called from
     * @param ring the ring's radius
     * @param duration ticks of song once enough are in place
     * @param patience ticks to wait for them to arrive
     * @param frees how far captives hear it and are freed
     * @param brain how near the Ood Brain must be to stand in for the missing singers
     * @param sight ticks of song sight for the players in the ring
     */
    public record Choir(int singers, int most, double gather, double ring, int duration, int patience, double frees,
            int brain, int sight) {
        static final Codec<Choir> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("singers", 3).forGetter(Choir::singers),
                Codec.INT.optionalFieldOf("most", 12).forGetter(Choir::most),
                Codec.DOUBLE.optionalFieldOf("gather", 20.0).forGetter(Choir::gather),
                Codec.DOUBLE.optionalFieldOf("ring", 3.0).forGetter(Choir::ring),
                Codec.INT.optionalFieldOf("duration", 200).forGetter(Choir::duration),
                Codec.INT.optionalFieldOf("patience", 400).forGetter(Choir::patience),
                Codec.DOUBLE.optionalFieldOf("frees", 24.0).forGetter(Choir::frees),
                Codec.INT.optionalFieldOf("brain", 16).forGetter(Choir::brain),
                Codec.INT.optionalFieldOf("sight", 6000).forGetter(Choir::sight))
                .apply(i, Choir::new));
    }

    /** Everyday numbers: healing per meal, chance to drop the sphere, how far song sight shows minds, dream wait. */
    public record Life(float mealHeals, float sphereDrop, int sight, int dreamWait) {
        static final Codec<Life> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("meal_heals", 6.0f).forGetter(Life::mealHeals),
                Codec.floatRange(0, 1).optionalFieldOf("sphere_drop", 0.25f).forGetter(Life::sphereDrop),
                Codec.INT.optionalFieldOf("sight", 40).forGetter(Life::sight),
                Codec.INT.optionalFieldOf("dream_wait", 24000).forGetter(Life::dreamWait))
                .apply(i, Life::new));
    }

    private static <T> com.mojang.serialization.MapCodec<T> part(Codec<T> codec, String name) {
        T empty = codec.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();
        return codec.optionalFieldOf(name, empty);
    }

    public static final Codec<OodTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            part(Field.CODEC, "field").forGetter(OodTuning::field),
            part(Grief.CODEC, "grief").forGetter(OodTuning::grief),
            part(Regard.CODEC, "regard").forGetter(OodTuning::regard),
            part(Rage.CODEC, "rage").forGetter(OodTuning::rage),
            part(Damper.CODEC, "damper").forGetter(OodTuning::damper),
            part(Choir.CODEC, "choir").forGetter(OodTuning::choir),
            part(Life.CODEC, "life").forGetter(OodTuning::life))
            .apply(i, OodTuning::new));
    public static final OodTuning DEFAULT = CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();
}
