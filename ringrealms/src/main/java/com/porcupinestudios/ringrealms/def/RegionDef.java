package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A land ({@code ringrealms/region/<id>.json}; the LOTR port ships Middle-earth's): its biomes, its goods and how they
 * are made there. A colony is in a land when the biome at its Town Hall is one of the land's.
 *
 * @param name shown name ("The Shire")
 * @param biomes biome ids or {@code #tags}
 * @param goods the land's own goods: cheap at home ({@code homeFactor} on the price), dear elsewhere
 *              ({@code awayFactor})
 * @param recipes job id -> recipes that job runs only in a colony of this land
 * @param fishingLoot the loot table a fishery here rolls instead of its own (pearls off Lindon)
 */
public record RegionDef(String name, List<String> biomes, List<ResourceLocation> goods, double homeFactor,
        double awayFactor, Map<ResourceLocation, List<JobDef.Recipe>> recipes, Optional<ResourceLocation> fishingLoot) {
    public static final Codec<RegionDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(RegionDef::name),
            Codec.STRING.listOf().fieldOf("biomes").forGetter(RegionDef::biomes),
            ResourceLocation.CODEC.listOf().optionalFieldOf("goods", List.of()).forGetter(RegionDef::goods),
            Codec.DOUBLE.optionalFieldOf("home_factor", 0.6).forGetter(RegionDef::homeFactor),
            Codec.DOUBLE.optionalFieldOf("away_factor", 1.8).forGetter(RegionDef::awayFactor),
            Codec.unboundedMap(ResourceLocation.CODEC, JobDef.Recipe.CODEC.listOf()).optionalFieldOf("recipes", Map.of())
                    .forGetter(RegionDef::recipes),
            ResourceLocation.CODEC.optionalFieldOf("fishing_loot").forGetter(RegionDef::fishingLoot))
            .apply(i, RegionDef::new));
}
