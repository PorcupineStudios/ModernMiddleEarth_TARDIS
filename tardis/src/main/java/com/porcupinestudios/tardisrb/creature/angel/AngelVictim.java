package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What angels have done to a player (a saved attachment; death clears it).
 *
 * @param nights nights to sleep in the past until the slow path comes round to the present (0: not stranded)
 * @param slept how many of them they have slept
 */
public record AngelVictim(int nights, int slept) {
    public static final AngelVictim NONE = new AngelVictim(0, 0);
    public static final Codec<AngelVictim> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("nights", 0).forGetter(AngelVictim::nights),
            Codec.INT.optionalFieldOf("slept", 0).forGetter(AngelVictim::slept)).apply(i, AngelVictim::new));

    public boolean isStranded() {
        return nights > 0;
    }
}
