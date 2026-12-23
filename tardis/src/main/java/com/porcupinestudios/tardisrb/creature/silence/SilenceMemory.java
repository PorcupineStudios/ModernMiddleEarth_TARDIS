package com.porcupinestudios.tardisrb.creature.silence;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;

/**
 * What the Silence have done to a player, kept with them (attachment {@code tardis_rb:silence}, never sent to the
 * client: the player isn't supposed to know). Small on purpose: counts, and the suggestions still to come.
 */
public final class SilenceMemory {
    /** Bump when the saved layout changes, and migrate in the codec. */
    public static final int DATA_VERSION = 1;

    /** A suggestion on its way: {@code delay} ticks left, then {@code age} ticks in force. */
    public static final class Pending {
        static final Codec<Pending> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("suggestion").forGetter(p -> p.suggestion),
                GlobalPos.CODEC.fieldOf("where").forGetter(p -> p.where),
                Codec.INT.fieldOf("delay").forGetter(p -> p.delay),
                Codec.INT.optionalFieldOf("age", 0).forGetter(p -> p.age)).apply(i, Pending::new));

        public final ResourceLocation suggestion;
        public final GlobalPos where;
        public int delay;
        public int age;

        public Pending(ResourceLocation suggestion, GlobalPos where, int delay, int age) {
            this.suggestion = suggestion;
            this.where = where;
            this.delay = delay;
            this.age = age;
        }
    }

    public static final Codec<SilenceMemory> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("dataVersion", DATA_VERSION).forGetter(m -> DATA_VERSION),
            Codec.INT.optionalFieldOf("encounters", 0).forGetter(m -> m.encounters),
            Codec.FLOAT.optionalFieldOf("attention", 0F).forGetter(m -> m.attention),
            Codec.LONG.optionalFieldOf("whispered_at", Long.MIN_VALUE / 2).forGetter(m -> m.whisperedAt),
            Pending.CODEC.listOf().optionalFieldOf("pending", List.of()).forGetter(m -> m.pending))
            .apply(i, (v, e, a, w, p) -> {
                SilenceMemory m = new SilenceMemory();
                m.encounters = e;
                m.attention = a;
                m.whisperedAt = w;
                m.pending.addAll(p);
                return m;
            }));

    /** Times this player has met and forgotten them. */
    public int encounters;
    /** How much they are interested in this player, 0 to 100 ({@link Haunting}). */
    public float attention;
    /** Game time of the last suggestion. */
    public long whisperedAt = Long.MIN_VALUE / 2;
    public final List<Pending> pending = new ArrayList<>();

    public void addAttention(float by) {
        attention = Math.clamp(attention + by, 0F, 100F);
    }
}
