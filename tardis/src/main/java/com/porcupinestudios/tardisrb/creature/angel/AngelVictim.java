package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What angels have done to a player (a saved attachment; death clears it).
 *
 * @param image the angel in their eye: up to 1 it is taking hold, from 1 to 2 it counts down, at 2 it climbs out
 * @param nights nights to sleep in the past until the slow path comes round to the present (0: not stranded)
 * @param slept how many of them they have slept
 */
public record AngelVictim(float image, int nights, int slept) {
    public static final AngelVictim NONE = new AngelVictim(0, 0, 0);
    public static final Codec<AngelVictim> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("image", 0F).forGetter(AngelVictim::image),
            Codec.INT.optionalFieldOf("nights", 0).forGetter(AngelVictim::nights),
            Codec.INT.optionalFieldOf("slept", 0).forGetter(AngelVictim::slept)).apply(i, AngelVictim::new));

    public AngelVictim withImage(float v) {
        return new AngelVictim(v, nights, slept);
    }

    public AngelVictim stranded(int nights, int slept) {
        return new AngelVictim(image, nights, slept);
    }

    public boolean isStranded() {
        return nights > 0;
    }
}
