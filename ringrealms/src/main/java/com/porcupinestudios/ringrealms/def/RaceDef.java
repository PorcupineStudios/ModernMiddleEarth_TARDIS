package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A colonist race ({@code data/<ns>/ringrealms/race/<id>.json}): what every person of it shares. Subraces inherit all
 * of it and change little (see {@link SubraceDef}).
 *
 * @param name shown name ("Man", "Dwarf")
 * @param weight weight in the first recruitment roll; subraces are rolled after, so their number never changes this
 * @param skins textures for bodies (any loaded texture, vanilla player skins by default)
 * @param scale body size (hobbits and dwarves are small)
 * @param adultAge age in years (days) when a child comes of age
 * @param lifespan age in years at which old age kills; 0 = never dies of age (elves)
 * @param foodPerDay food points (vanilla nutrition) eaten a day
 * @param needRates per need, how much faster (above 1) or slower it falls than the need's own rate
 * @param stats per stat (strength, intelligence, charisma, wisdom, dexterity), the range rolled at birth
 * @param passions per skill, the chance (0-1) of a passion; a second, much smaller chance gives one anyway (outliers)
 * @param barredJobs jobs this race never does
 * @param jobFactors per job, a work speed factor (0.5 = half as fast)
 * @param morality natural morality from -1 (evil) to 1 (good), the value a colonist is pulled back to
 * @param corruptionResistance 0-1, how hard it is to push a colonist's morality away from the natural one
 * @param nocturnal sleeps by day and works by night
 * @param names first names to pick from (subraces may bring their own)
 * @param schedule the day's activities, or the default schedule ({@code ringrealms:default})
 * (extra) comfortMin, comfortMax: the air temperature (degrees C, as a colonist feels it: sheltered if housed;
 *     {@code Settings.Climate}) the race is comfortable in
 */
public record RaceDef(String name, double weight, List<ResourceLocation> skins, float scale, int adultAge, int lifespan,
        double foodPerDay, Map<String, Double> needRates, Map<String, StatRange> stats, Map<String, Double> passions,
        List<ResourceLocation> barredJobs, Map<String, Double> jobFactors, Extra extra) {

    public static final Codec<RaceDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(RaceDef::name),
            Codec.DOUBLE.optionalFieldOf("weight", 1.0).forGetter(RaceDef::weight),
            ResourceLocation.CODEC.listOf().optionalFieldOf("skins", List.of()).forGetter(RaceDef::skins),
            Codec.FLOAT.optionalFieldOf("scale", 1.0f).forGetter(RaceDef::scale),
            Codec.INT.optionalFieldOf("adult_age", 18).forGetter(RaceDef::adultAge),
            Codec.INT.optionalFieldOf("lifespan", 80).forGetter(RaceDef::lifespan),
            Codec.DOUBLE.optionalFieldOf("food_per_day", 4.0).forGetter(RaceDef::foodPerDay),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("need_rates", Map.of())
                    .forGetter(RaceDef::needRates),
            Codec.unboundedMap(Codec.STRING, StatRange.CODEC).optionalFieldOf("stats", Map.of())
                    .forGetter(RaceDef::stats),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("passions", Map.of())
                    .forGetter(RaceDef::passions),
            ResourceLocation.CODEC.listOf().optionalFieldOf("barred_jobs", List.of()).forGetter(RaceDef::barredJobs),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("job_factors", Map.of())
                    .forGetter(RaceDef::jobFactors),
            Extra.CODEC.forGetter(RaceDef::extra))
            .apply(i, RaceDef::new));

    /** A stat's range at birth. */
    public record StatRange(int min, int max) {
        public static final Codec<StatRange> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("min").forGetter(StatRange::min),
                Codec.INT.fieldOf("max").forGetter(StatRange::max))
                .apply(i, StatRange::new));
    }

    /** The rest of a race (a second group, codecs hold at most 16 fields). */
    public record Extra(double morality, double corruptionResistance, boolean nocturnal, List<String> names,
            Optional<ResourceLocation> schedule, double comfortMin, double comfortMax) {
        public static final com.mojang.serialization.MapCodec<Extra> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("morality", 0.0).forGetter(Extra::morality),
                Codec.DOUBLE.optionalFieldOf("corruption_resistance", 0.5).forGetter(Extra::corruptionResistance),
                Codec.BOOL.optionalFieldOf("nocturnal", false).forGetter(Extra::nocturnal),
                Codec.STRING.listOf().optionalFieldOf("names", List.of()).forGetter(Extra::names),
                ResourceLocation.CODEC.optionalFieldOf("schedule").forGetter(Extra::schedule),
                Codec.DOUBLE.optionalFieldOf("comfort_min", 0.0).forGetter(Extra::comfortMin),
                Codec.DOUBLE.optionalFieldOf("comfort_max", 26.0).forGetter(Extra::comfortMax))
                .apply(i, Extra::new));
    }

    public double needRate(String need) {
        return needRates.getOrDefault(need, 1.0);
    }

    public double jobFactor(ResourceLocation job) {
        return barredJobs.contains(job) ? 0 : jobFactors.getOrDefault(job.toString(), 1.0);
    }
}
