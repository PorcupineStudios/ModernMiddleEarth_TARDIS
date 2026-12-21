package com.porcupinestudios.ringbearer.api.variant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * What an entity carries when it is a variant: which one, a seed, and whether it is frozen (the variant's
 * {@code frozen} behaviour, kept on the mark so clients know without the variant's data). This is all that is saved;
 * the look, name and behaviour are worked out from the variant's data each time, so changing the data changes every
 * marked mob.
 */
public record VariantMark(ResourceLocation variant, int seed, boolean frozen) {
    /** No variant: the plain mob. */
    public static final VariantMark NONE = new VariantMark(ResourceLocation.withDefaultNamespace("none"), 0);

    public static final Codec<VariantMark> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("variant").forGetter(VariantMark::variant),
            Codec.INT.optionalFieldOf("seed", 0).forGetter(VariantMark::seed),
            Codec.BOOL.optionalFieldOf("frozen", false).forGetter(VariantMark::frozen))
            .apply(i, VariantMark::new));

    public static final StreamCodec<ByteBuf, VariantMark> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, VariantMark::variant, ByteBufCodecs.VAR_INT, VariantMark::seed,
            ByteBufCodecs.BOOL, VariantMark::frozen, VariantMark::new);

    public VariantMark(ResourceLocation variant, int seed) {
        this(variant, seed, false);
    }

    public boolean isNone() {
        return variant.equals(NONE.variant);
    }

    public boolean is(ResourceLocation id) {
        return variant.equals(id);
    }
}
