package com.porcupinestudios.ringbearer.api.variant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * What an entity carries when it is a variant: which one and a seed. This is all that is saved; the look, name and
 * behaviour are worked out from the variant's data each time, so changing the data changes every marked mob.
 */
public record VariantMark(ResourceLocation variant, int seed) {
    /** No variant: the plain mob. */
    public static final VariantMark NONE = new VariantMark(ResourceLocation.withDefaultNamespace("none"), 0);

    public static final Codec<VariantMark> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("variant").forGetter(VariantMark::variant),
            Codec.INT.optionalFieldOf("seed", 0).forGetter(VariantMark::seed))
            .apply(i, VariantMark::new));

    public static final StreamCodec<ByteBuf, VariantMark> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, VariantMark::variant, ByteBufCodecs.VAR_INT, VariantMark::seed,
            VariantMark::new);

    public boolean isNone() {
        return equals(NONE);
    }

    public boolean is(ResourceLocation id) {
        return variant.equals(id);
    }
}
