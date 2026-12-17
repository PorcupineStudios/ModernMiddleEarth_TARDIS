package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Rivets (never on the head, which stays a smooth helmet): one in each corner of faces at least {@code minFace} pixels both ways, set just inside the bevel, and along
 * the top and bottom edges every {@code spacing} pixels on faces at least {@code rowFace} wide. A rivet is a lit pixel
 * with its shadow below and right, so it reads as a raised head at any size.
 */
public record RivetsPass(int minFace, int rowFace, int spacing, float strength) implements SkinPass {
    public static final String TYPE = "rivets";
    public static final MapCodec<RivetsPass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(3, 64).optionalFieldOf("min_face", 5).forGetter(RivetsPass::minFace),
            Codec.intRange(3, 256).optionalFieldOf("row_face", 12).forGetter(RivetsPass::rowFace),
            Codec.intRange(2, 64).optionalFieldOf("spacing", 4).forGetter(RivetsPass::spacing),
            Codec.floatRange(0, 1).optionalFieldOf("strength", 0.5f).forGetter(RivetsPass::strength))
            .apply(i, RivetsPass::new));

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void paint(SkinCanvas c) {
        for (UvFace f : c.faces) {
            if (f.minSide() < minFace || f.head()) {
                continue;
            }
            int in = f.minSide() >= 10 ? 2 : 1;
            int left = f.x0() + in;
            int right = f.x1() - 1 - in - 1;
            int top = f.y0() + in;
            int bottom = f.y1() - 1 - in - 1;
            rivet(c, left, top);
            rivet(c, right, top);
            rivet(c, left, bottom);
            rivet(c, right, bottom);
            if (f.width() >= rowFace) {
                for (int x = left + spacing; x < right - 1; x += spacing) {
                    rivet(c, x, top);
                    rivet(c, x, bottom);
                }
            }
        }
    }

    private void rivet(SkinCanvas c, int x, int y) {
        c.light(x, y, strength);
        c.shade(x + 1, y + 1, 1 - strength * 0.8f);
        c.shade(x + 1, y, 1 - strength * 0.3f);
        c.shade(x, y + 1, 1 - strength * 0.3f);
    }
}
