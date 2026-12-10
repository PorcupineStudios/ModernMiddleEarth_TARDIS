package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A 3D part added to the mob's model, built in boxes from the size of the part it hangs on. {@code kind} picks the
 * builder (client {@code VariantParts}); the numbers are fractions of the host part, so the part scales with the mob.
 *
 * @param kind  builder name, such as {@code "handles"} (Cyber ear handles on the head)
 * @param size  main size as a fraction of the host part's height
 * @param reach how far it reaches beyond the host, as a fraction of the host's height
 */
public record PartSpec(String kind, float size, float reach) {
    public static final Codec<PartSpec> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("kind").forGetter(PartSpec::kind),
            Codec.floatRange(0, 4).optionalFieldOf("size", 0.3f).forGetter(PartSpec::size),
            Codec.floatRange(0, 4).optionalFieldOf("reach", 0.3f).forGetter(PartSpec::reach))
            .apply(i, PartSpec::new));
}
