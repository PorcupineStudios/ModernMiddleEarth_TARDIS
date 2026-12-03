package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A thought ({@code ringrealms/thought/<id>.json}), RimWorld style: mood is the base mood plus every thought.
 *
 * @param name shown text ("Hungry")
 * @param mood mood points while held (negative is bad)
 * @param days how long a memory lasts; 0 = only while its cause holds (needs, policies, home)
 * @param stack how many of it count at once
 * @param stackFactor each extra copy counts this much of the one before (0.5: 10, 5, 2.5...)
 */
public record ThoughtDef(String name, double mood, double days, int stack, double stackFactor) {
    public static final Codec<ThoughtDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(ThoughtDef::name),
            Codec.DOUBLE.fieldOf("mood").forGetter(ThoughtDef::mood),
            Codec.DOUBLE.optionalFieldOf("days", 0.0).forGetter(ThoughtDef::days),
            Codec.INT.optionalFieldOf("stack", 1).forGetter(ThoughtDef::stack),
            Codec.DOUBLE.optionalFieldOf("stack_factor", 0.5).forGetter(ThoughtDef::stackFactor))
            .apply(i, ThoughtDef::new));
}
