package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;

/**
 * An angel's image on paper. It comes on while nobody looks at it, wherever it is: only when that began is kept, so a
 * drawing shut in a chest costs nothing and is still further on when it comes out.
 *
 * @param real drawn from an angel, not from a statue
 * @param grown how far the angel had come when it was last looked at (0-1)
 * @param since the game tick it was last looked at, or -1 while it is
 * @param ticks unseen ticks from the first line to the last
 */
public record Likeness(boolean real, float grown, long since, int ticks) {
    public static final Codec<Likeness> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("real", false).forGetter(Likeness::real),
            Codec.FLOAT.optionalFieldOf("grown", 0F).forGetter(Likeness::grown),
            Codec.LONG.optionalFieldOf("since", -1L).forGetter(Likeness::since),
            Codec.INT.optionalFieldOf("ticks", 1).forGetter(Likeness::ticks)).apply(i, Likeness::new));

    /** How far the angel has come (0-1): at 1 there is nothing of the drawing left in it. */
    public float at(long now) {
        if (!real) {
            return 0;
        }
        long unseen = since < 0 ? 0 : Math.max(0, now - since);
        return Mth.clamp(grown + unseen / (float) Math.max(1, ticks), 0, 1);
    }

    /** The same drawing once someone starts or stops looking. Itself when nothing changed. */
    public Likeness seen(boolean seen, long now) {
        if (seen == since < 0) {
            return this;
        }
        return new Likeness(real, at(now), seen ? -1 : now, ticks);
    }
}
