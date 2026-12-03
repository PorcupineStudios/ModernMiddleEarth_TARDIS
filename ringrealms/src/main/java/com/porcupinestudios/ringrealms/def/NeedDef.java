package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A need ({@code ringrealms/need/<id>.json}): a bar from 0 to 100 that falls by {@code decayPerDay} (times the race's
 * rate) and is filled by what the colony gives (see {@code sim/NeedSources}). The id's path is the need's key
 * ({@code food}, {@code rest}...). A mod adds a race need with {@code races} set: only those races have it.
 *
 * @param name shown name
 * @param decayPerDay points lost per day
 * @param start value a newcomer arrives with
 * @param thoughts thoughts given while the bar is at or under a level (lowest matching wins)
 * @param races the races that have this need; empty = every race
 */
public record NeedDef(String name, double decayPerDay, double start, List<Level> thoughts, List<ResourceLocation> races) {
    public static final Codec<NeedDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(NeedDef::name),
            Codec.DOUBLE.optionalFieldOf("decay_per_day", 50.0).forGetter(NeedDef::decayPerDay),
            Codec.DOUBLE.optionalFieldOf("start", 80.0).forGetter(NeedDef::start),
            Level.CODEC.listOf().optionalFieldOf("thoughts", List.of()).forGetter(NeedDef::thoughts),
            ResourceLocation.CODEC.listOf().optionalFieldOf("races", List.of()).forGetter(NeedDef::races))
            .apply(i, NeedDef::new));

    /** A thought while the bar is at or under {@code max} (and over {@code min}, when given). */
    public record Level(double max, Optional<Double> min, ResourceLocation thought) {
        public static final Codec<Level> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("max").forGetter(Level::max),
                Codec.DOUBLE.optionalFieldOf("min").forGetter(Level::min),
                ResourceLocation.CODEC.fieldOf("thought").forGetter(Level::thought))
                .apply(i, Level::new));
    }

    public boolean appliesTo(ResourceLocation race) {
        return races.isEmpty() || races.contains(race);
    }
}
