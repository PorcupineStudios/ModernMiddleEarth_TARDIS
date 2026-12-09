package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * A research project ({@code data/<ns>/ringrealms/research/<id>.json}), Graveyard Keeper style: what it names in
 * {@code unlocks} stays locked for a colony until the colony has finished it.
 *
 * @param name shown name
 * @param description shown under the name
 * @param lane the tree's column it sits in ("society", "industry", or a race's lane)
 * @param tier its tier: which items each point costs ({@code ringrealms/research_tier/<tier>.json})
 * @param cost points to finish it
 * @param requires projects that must be finished first
 * @param excludes rivals in a fork: finishing this closes them, and finishing one of them closes this
 * @param race only scholars of this race work it
 * @param prestige prestige the colony's owner needs before it can start
 * @param minLevel colony level it needs before it can start
 * @param milestone a condition that must hold before it can start (shared conditions, with the colony in
 *     {@code extra.ringrealms})
 * @param unlocks what it unlocks: {@code job:<id>}, {@code room:<id>}, {@code site:<id>}, {@code policy:<id>} or
 *     {@code rule_block:<type>}
 * @param perks colony modifiers it adds for good, like a policy's ({@code work_speed}, {@code farm_yield}...)
 */
public record ResearchDef(String name, String description, String lane, int tier, double cost,
        List<ResourceLocation> requires, List<ResourceLocation> excludes, Optional<ResourceLocation> race, int prestige,
        int minLevel, Optional<Condition> milestone, List<String> unlocks, Map<String, Double> perks) {
    public static final Codec<ResearchDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(ResearchDef::name),
            Codec.STRING.optionalFieldOf("description", "").forGetter(ResearchDef::description),
            Codec.STRING.optionalFieldOf("lane", "general").forGetter(ResearchDef::lane),
            Codec.INT.optionalFieldOf("tier", 1).forGetter(ResearchDef::tier),
            Codec.DOUBLE.fieldOf("cost").forGetter(ResearchDef::cost),
            ResourceLocation.CODEC.listOf().optionalFieldOf("requires", List.of()).forGetter(ResearchDef::requires),
            ResourceLocation.CODEC.listOf().optionalFieldOf("excludes", List.of()).forGetter(ResearchDef::excludes),
            ResourceLocation.CODEC.optionalFieldOf("race").forGetter(ResearchDef::race),
            Codec.INT.optionalFieldOf("prestige", 0).forGetter(ResearchDef::prestige),
            Codec.INT.optionalFieldOf("min_level", 1).forGetter(ResearchDef::minLevel),
            Conditions.CODEC.optionalFieldOf("milestone").forGetter(ResearchDef::milestone),
            Codec.STRING.listOf().optionalFieldOf("unlocks", List.of()).forGetter(ResearchDef::unlocks),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("perks", Map.of())
                    .forGetter(ResearchDef::perks))
            .apply(i, ResearchDef::new));
}
