package com.porcupinestudios.ringbearer.api.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A resource whose worth fades as the world ages (half-life ores, docs/plans/half-life-ores.md): a pure function of the
 * world's age, so nothing per block is stored. From the world's first tick the value falls from {@code birth} towards
 * {@code floor}, halving the difference every {@code halfLife} ticks; before it (deep time, negative age) it rises from
 * {@code birth} towards {@code deepCap}, halving the gap every {@code deepHalfLife} ticks further back. Deterministic
 * ({@link StrictMath}), so server, client and tests agree.
 */
public record Fading(double floor, double birth, long halfLife, double deepCap, long deepHalfLife) {
    public static final Codec<Fading> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(0, Double.MAX_VALUE).optionalFieldOf("floor", 0.0).forGetter(Fading::floor),
            Codec.doubleRange(0, Double.MAX_VALUE).optionalFieldOf("birth", 0.0).forGetter(Fading::birth),
            Codec.LONG.optionalFieldOf("half_life", 72_000L).forGetter(Fading::halfLife),
            Codec.doubleRange(0, Double.MAX_VALUE).optionalFieldOf("deep_cap", 0.0).forGetter(Fading::deepCap),
            Codec.LONG.optionalFieldOf("deep_half_life", 348_000L).forGetter(Fading::deepHalfLife))
            .apply(i, Fading::new));

    public Fading {
        halfLife = Math.max(1, halfLife);
        deepHalfLife = Math.max(1, deepHalfLife);
    }

    /** The worth at world age {@code age} (ticks of the fading clock; negative = before the world began). */
    public double value(long age) {
        if (age >= 0) {
            return floor + (birth - floor) * StrictMath.pow(2, -(double) age / halfLife);
        }
        double cap = Math.max(birth, deepCap);
        return cap - (cap - birth) * StrictMath.pow(2, (double) age / deepHalfLife);
    }

    /** {@link #value} rounded down to whole units, as a block gives it. */
    public long units(long age) {
        return (long) StrictMath.floor(value(age) + 1e-9);
    }
}
