package com.porcupinestudios.ringbearer.api.race;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How warm a race likes it, in degrees C of the felt temperature. The API only keeps the numbers; a mod with weather to
 * feel acts on them (LOTR's {@code player/RaceClimate}).
 *
 * @param comfortMin coldest that is comfortable
 * @param comfortMax warmest that is comfortable
 * @param insulation degrees of cold shrugged off below {@code comfortMin} (fur, fat, Elvish hardiness); leather
 *     armour adds to it
 * @param heatTolerance degrees of heat shrugged off above {@code comfortMax}
 * @param exhaustion food exhaustion a second per degree past the comfortable range (the race's hunger multiplies
 *     it; vanilla: 4 is a food point)
 * @param frostFrom degrees of cold past the range before frost creeps in (vanilla's freezing look and slowness,
 *     never freezing damage)
 * @param weaknessFrom degrees of heat past the range before Weakness
 */
public record Climate(float comfortMin, float comfortMax, float insulation, float heatTolerance, float exhaustion,
        float frostFrom, float weaknessFrom) {
    public static final Climate DEFAULT = new Climate(8, 26, 0, 0, 0.005f, 6, 10);
    public static final Codec<Climate> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("comfort_min", DEFAULT.comfortMin()).forGetter(Climate::comfortMin),
            Codec.FLOAT.optionalFieldOf("comfort_max", DEFAULT.comfortMax()).forGetter(Climate::comfortMax),
            Codec.FLOAT.optionalFieldOf("insulation", DEFAULT.insulation()).forGetter(Climate::insulation),
            Codec.FLOAT.optionalFieldOf("heat_tolerance", DEFAULT.heatTolerance()).forGetter(Climate::heatTolerance),
            Codec.floatRange(0, 1).optionalFieldOf("exhaustion", DEFAULT.exhaustion()).forGetter(Climate::exhaustion),
            Codec.FLOAT.optionalFieldOf("frost_from", DEFAULT.frostFrom()).forGetter(Climate::frostFrom),
            Codec.FLOAT.optionalFieldOf("weakness_from", DEFAULT.weaknessFrom()).forGetter(Climate::weaknessFrom))
            .apply(i, Climate::new));

    /** Coldest felt temperature without discomfort, insulation counted. */
    public float coldEdge(float extraInsulation) {
        return comfortMin - insulation - extraInsulation;
    }

    /** Warmest felt temperature without discomfort. */
    public float hotEdge() {
        return comfortMax + heatTolerance;
    }

    /** This climate with one admin-screen stepper changed (whole degrees), or null if unknown. */
    public Climate with(String stepper, int value) {
        float v = Math.max(-60, Math.min(80, value));
        return switch (stepper) {
            case "comfort_min" -> new Climate(Math.min(v, comfortMax), comfortMax, insulation, heatTolerance,
                    exhaustion, frostFrom, weaknessFrom);
            case "comfort_max" -> new Climate(comfortMin, Math.max(v, comfortMin), insulation, heatTolerance,
                    exhaustion, frostFrom, weaknessFrom);
            case "insulation" -> new Climate(comfortMin, comfortMax, Math.max(0, v), heatTolerance, exhaustion,
                    frostFrom, weaknessFrom);
            case "heat_tolerance" -> new Climate(comfortMin, comfortMax, insulation, Math.max(0, v), exhaustion,
                    frostFrom, weaknessFrom);
            default -> null;
        };
    }
}
