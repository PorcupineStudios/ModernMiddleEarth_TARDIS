package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Cables down limbs: on long thin side faces (legs, arms, necks) a tube runs from top to bottom, a lit core with a
 * dark groove each side, with a collar band every few pixels. Only on faces at least {@code aspect} times taller than
 * wide and {@code minWidth} wide.
 */
public record TubesPass(float aspect, int minWidth, int collar, float depth) implements SkinPass {
    public static final String TYPE = "tubes";
    public static final MapCodec<TubesPass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.floatRange(1, 16).optionalFieldOf("aspect", 1.6f).forGetter(TubesPass::aspect),
            Codec.intRange(3, 64).optionalFieldOf("min_width", 3).forGetter(TubesPass::minWidth),
            Codec.intRange(0, 64).optionalFieldOf("collar", 4).forGetter(TubesPass::collar),
            Codec.floatRange(0, 1).optionalFieldOf("depth", 0.4f).forGetter(TubesPass::depth))
            .apply(i, TubesPass::new));

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void paint(SkinCanvas c) {
        for (UvFace f : c.faces) {
            if (f.facing() != Facing.SIDE || f.head() || f.width() < minWidth || f.height() < f.width() * aspect) {
                continue;
            }
            int mid = f.x0() + f.width() / 2;
            for (int y = f.y0() + 1; y < f.y1() - 1; y++) {
                c.light(mid, y, depth * 0.6f);
                c.shade(mid - 1, y, 1 - depth);
                if (collar > 0 && (y - f.y0()) % collar == 0) {
                    c.light(mid - 1, y, depth * 0.5f);
                    c.light(mid + 1, y, depth * 0.5f);
                }
            }
        }
    }
}
