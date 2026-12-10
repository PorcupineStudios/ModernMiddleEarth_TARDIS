package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Brushed metal and grime: faint vertical streaks (seeded per column, so no two faces match) and a darkening toward
 * the bottom of side faces, where dirt would gather. Gives flat faces depth instead of a cartoon fill.
 *
 * @param streaks how strong the brushed streaks are (fraction of brightness)
 * @param grime   how much darker the bottom of a side face gets
 */
public record WearPass(float streaks, float grime) implements SkinPass {
    public static final String TYPE = "wear";
    public static final MapCodec<WearPass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.floatRange(0, 1).optionalFieldOf("streaks", 0.06f).forGetter(WearPass::streaks),
            Codec.floatRange(0, 1).optionalFieldOf("grime", 0.18f).forGetter(WearPass::grime))
            .apply(i, WearPass::new));

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void paint(SkinCanvas c) {
        for (UvFace f : c.faces) {
            long h = f.hash(c.seed);
            boolean side = f.facing() == Facing.SIDE || f.facing() == Facing.FRONT;
            for (int x = f.x0(); x < f.x1(); x++) {
                float column = (SkinMath.unit(h, x - f.x0()) - 0.5f) * 2 * streaks;
                for (int y = f.y0(); y < f.y1(); y++) {
                    float speck = (SkinMath.unit(h, 1000 + (x - f.x0()) * 97 + (y - f.y0())) - 0.5f) * streaks;
                    float dirt = 0;
                    if (side && f.height() >= 4) {
                        float down = (y - f.y0() + 0.5f) / f.height();
                        dirt = down > 0.6f ? (down - 0.6f) / 0.4f * grime : 0;
                    }
                    c.shade(x, y, 1 + column + speck - dirt);
                }
            }
        }
    }
}
