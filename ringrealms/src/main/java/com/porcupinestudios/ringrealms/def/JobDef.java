package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A job ({@code ringrealms/job/<id>.json}). Colonists are generalists: anyone may take any job their race isn't
 * barred from, at their skill's speed.
 *
 * @param name shown name
 * @param skill the skill it trains and is worked at (jobs may share one)
 * @param stat the stat that helps it most
 * @param place where it is worked: {@code site:<site type>}, {@code room:<room type>} or {@code colony} (anywhere)
 * @param work what the body does near players: {@code farm}, {@code chop}, {@code cook}, {@code build},
 *             {@code haul}, {@code tend} (stand and work at the place); {@code heal} (an infirmary's healer: {@code per_worker} health a
 *             day for the hurt and sick); and what the job is for: {@code research},
 *             {@code operate}, {@code repair}, {@code guard} (keeps the peace, catches crime; per_worker colonists
 *             a guard covers), {@code judge} (tries cases in court), {@code handle} (watches slaves)
 * @param perWorker how much of the place one worker covers (cells of a site, batches of a recipe a day)
 * @param recipes for room jobs: what a day's batches turn into what
 * @param priority default order when the colony fills jobs (lower first)
 * @param defaultQuota how many work it with no rule set; -1 = as many as the places allow
 * @param freeOnly slaves never do it (judges, scholars, guards)
 * @param animation the body's work animation ({@code assets/<ns>/colonist_animations/}), played at its work spot
 * @param tool the item the body holds at work (only shown; it is never taken from the stores)
 * @param station a block or {@code #tag} in its room or site that the body stands at and faces while it works
 */
public record JobDef(String name, String skill, String stat, String place, String work, double perWorker,
        List<Recipe> recipes, int priority, int defaultQuota, boolean freeOnly, String animation,
        Optional<ResourceLocation> tool, Optional<String> station) {
    public static final Codec<JobDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(JobDef::name),
            Codec.STRING.fieldOf("skill").forGetter(JobDef::skill),
            Codec.STRING.optionalFieldOf("stat", "strength").forGetter(JobDef::stat),
            Codec.STRING.fieldOf("place").forGetter(JobDef::place),
            Codec.STRING.optionalFieldOf("work", "tend").forGetter(JobDef::work),
            Codec.DOUBLE.optionalFieldOf("per_worker", 1.0).forGetter(JobDef::perWorker),
            Recipe.CODEC.listOf().optionalFieldOf("recipes", List.of()).forGetter(JobDef::recipes),
            Codec.INT.optionalFieldOf("priority", 50).forGetter(JobDef::priority),
            Codec.INT.optionalFieldOf("default_quota", -1).forGetter(JobDef::defaultQuota),
            Codec.BOOL.optionalFieldOf("free_only", false).forGetter(JobDef::freeOnly),
            Codec.STRING.optionalFieldOf("animation", "").forGetter(JobDef::animation),
            ResourceLocation.CODEC.optionalFieldOf("tool").forGetter(JobDef::tool),
            Codec.STRING.optionalFieldOf("station").forGetter(JobDef::station))
            .apply(i, JobDef::new));

    /** One batch: takes {@code consumes} from the stores and puts {@code produces} in. */
    public record Recipe(Map<ResourceLocation, Integer> consumes, Map<ResourceLocation, Integer> produces,
            Optional<Integer> keep) {
        public static final Codec<Recipe> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).fieldOf("consumes").forGetter(Recipe::consumes),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).fieldOf("produces").forGetter(Recipe::produces),
                Codec.INT.optionalFieldOf("keep").forGetter(Recipe::keep))
                .apply(i, Recipe::new));
    }

    /** The site or room type this job is worked at, if any. */
    public Optional<ResourceLocation> placeType() {
        int c = place.indexOf(':');
        if (c < 0 || place.equals("colony")) {
            return Optional.empty();
        }
        return Optional.ofNullable(ResourceLocation.tryParse(place.substring(c + 1)));
    }

    public boolean atSite() {
        return place.startsWith("site:");
    }

    public boolean atRoom() {
        return place.startsWith("room:");
    }
}
