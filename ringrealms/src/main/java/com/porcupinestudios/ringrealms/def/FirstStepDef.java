package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.Conditions;

/**
 * A line of the colony's first-steps list on the Overview page ({@code ringrealms/first_step/<id>.json}; plan
 * {@code ring-realms-ux.md}, slice 5): it ticks itself off when {@code done} holds for the colony.
 *
 * @param order lines run from the lowest
 * @param text what to do, short
 * @param hint how to do it, in the game's words (shown under the first line not done, and as a tooltip)
 * @param done a condition from the shared registry ({@code ringrealms:has_building}, {@code beds_for_all},
 *             {@code job_held}, {@code food_days}, {@code researching}, {@code has_policy}, or any other)
 */
public record FirstStepDef(int order, String text, String hint, Condition done) {
    public static final Codec<FirstStepDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("order", 0).forGetter(FirstStepDef::order),
            Codec.STRING.fieldOf("text").forGetter(FirstStepDef::text),
            Codec.STRING.optionalFieldOf("hint", "").forGetter(FirstStepDef::hint),
            Conditions.CODEC.fieldOf("done").forGetter(FirstStepDef::done))
            .apply(i, FirstStepDef::new));
}
