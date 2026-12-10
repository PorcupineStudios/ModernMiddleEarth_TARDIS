package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The 9-slice border of every face: the top and left edges catch the light, the bottom and right edges fall into
 * shadow, so each face reads as a raised plate. The border grows with the face ({@code per} pixels of short side per
 * border pixel, up to {@code max}), fading inward, like a UI panel whose frame scales with it.
 */
public record BevelPass(float light, float shadow, int per, int max) implements SkinPass {
    public static final String TYPE = "bevel";
    public static final MapCodec<BevelPass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.floatRange(0, 1).optionalFieldOf("light", 0.28f).forGetter(BevelPass::light),
            Codec.floatRange(0, 1).optionalFieldOf("shadow", 0.32f).forGetter(BevelPass::shadow),
            Codec.intRange(2, 64).optionalFieldOf("per", 8).forGetter(BevelPass::per),
            Codec.intRange(1, 8).optionalFieldOf("max", 2).forGetter(BevelPass::max))
            .apply(i, BevelPass::new));

    @Override
    public String type() {
        return TYPE;
    }

    /** Border width for a face: what the scaler gives it. 0 on faces too small to frame. */
    public int width(UvFace f) {
        if (f.minSide() < 3) {
            return 0;
        }
        return Math.max(1, Math.min(max, f.minSide() / per));
    }

    @Override
    public void paint(SkinCanvas c) {
        for (UvFace f : c.faces) {
            int w = width(f);
            for (int ring = 0; ring < w; ring++) {
                float fade = 1f / (ring + 1);
                int x0 = f.x0() + ring;
                int y0 = f.y0() + ring;
                int x1 = f.x1() - 1 - ring;
                int y1 = f.y1() - 1 - ring;
                for (int x = x0; x <= x1; x++) {
                    c.light(x, y0, light * fade);
                    c.shade(x, y1, 1 - shadow * fade);
                }
                for (int y = y0 + 1; y < y1; y++) {
                    c.light(x0, y, light * fade * 0.6f);
                    c.shade(x1, y, 1 - shadow * fade * 0.7f);
                }
            }
        }
    }
}
