package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * What a research point costs at a tier ({@code ringrealms/research_tier/<id>.json}): items used up per point (paper
 * for tier 1, books for tier 2...). Scholars make no points while the stores lack them.
 *
 * @param tier the tier
 * @param name shown name ("Paper")
 * @param perPoint items used per point, fractions allowed (they add up between steps)
 */
public record ResearchTierDef(int tier, String name, Map<ResourceLocation, Double> perPoint) {
    public static final Codec<ResearchTierDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("tier").forGetter(ResearchTierDef::tier),
            Codec.STRING.optionalFieldOf("name", "").forGetter(ResearchTierDef::name),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("per_point", Map.of())
                    .forGetter(ResearchTierDef::perPoint))
            .apply(i, ResearchTierDef::new));
}
