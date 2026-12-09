package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.Optional;

/**
 * A trait ({@code ringrealms/trait/<id>.json}), rolled once when a colonist arrives.
 *
 * @param name shown name
 * @param chance chance (0-1) a newcomer has it
 * @param group only one trait of a group (bigot or tolerant)
 * @param modifiers factors the systems read, 1 when missing: {@code bigotry} (how strongly they hate),
 *                  {@code acclimation} (how fast they take the colony's view), {@code crime} (how likely they steal),
 *                  {@code corruptibility} (how readily they take a bribe as guard, witness or judge)
 * @param moralityPerDay how far it pushes their morality a day (negative toward evil)
 */
public record TraitDef(String name, double chance, Optional<String> group, Map<String, Double> modifiers,
        double moralityPerDay) {
    public static final Codec<TraitDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(TraitDef::name),
            Codec.DOUBLE.optionalFieldOf("chance", 0.0).forGetter(TraitDef::chance),
            Codec.STRING.optionalFieldOf("group").forGetter(TraitDef::group),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("modifiers", Map.of())
                    .forGetter(TraitDef::modifiers),
            Codec.DOUBLE.optionalFieldOf("morality_per_day", 0.0).forGetter(TraitDef::moralityPerDay))
            .apply(i, TraitDef::new));
}
