package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Splits the centre of big faces into plates: a dark seam with a lit lip below or right of it. Plates are cut along
 * the long side at seeded spacings between {@code min} and {@code max} pixels; a face big both ways is also cut the
 * other way, staggered row by row like armour. Faces with a short side under {@code minFace} keep a single plate.
 */
public record PlatesPass(int minFace, int min, int max, float seam) implements SkinPass {
    public static final String TYPE = "plates";
    public static final MapCodec<PlatesPass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(3, 64).optionalFieldOf("min_face", 6).forGetter(PlatesPass::minFace),
            Codec.intRange(2, 64).optionalFieldOf("min", 3).forGetter(PlatesPass::min),
            Codec.intRange(2, 64).optionalFieldOf("max", 6).forGetter(PlatesPass::max),
            Codec.floatRange(0, 1).optionalFieldOf("seam", 0.45f).forGetter(PlatesPass::seam))
            .apply(i, PlatesPass::new));

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void paint(SkinCanvas c) {
        for (UvFace f : c.faces) {
            if (f.head()) {
                continue; // helmets stay smooth; the face pass owns the head's front
            }
            long h = f.hash(c.seed);
            boolean wide = f.width() >= f.height();
            int along = wide ? f.width() : f.height();
            int across = wide ? f.height() : f.width();
            if (across < 3 || along < minFace) {
                continue;
            }
            int[] cuts = cuts(along, h, 0);
            for (int cut : cuts) {
                seam(c, f, wide, cut, 1, across - 1);
            }
            if (across >= minFace * 2) {
                // second direction, staggered between the first cuts
                int start = 0;
                for (int k = 0; k <= cuts.length; k++) {
                    int end = k < cuts.length ? cuts[k] : along;
                    int[] cross = cuts(across, h, 50 + k);
                    for (int cut : cross) {
                        seam(c, f, !wide, cut, start + 1, end);
                    }
                    start = end;
                }
            }
        }
    }

    /** Seam positions along a span of {@code length}, at least 2 from either end. */
    private int[] cuts(int length, long h, int salt) {
        int[] out = new int[length];
        int n = 0;
        int pos = 0;
        int i = salt * 16;
        while (true) {
            pos += min + (int) (SkinMath.unit(h, i++) * (max - min + 1));
            if (pos > length - 2 || pos < 2) {
                break;
            }
            out[n++] = pos;
        }
        return java.util.Arrays.copyOf(out, n);
    }

    /** A seam across the face at {@code cut} (along the long side if {@code wide}), from {@code from} to {@code to}. */
    private void seam(SkinCanvas c, UvFace f, boolean vertical, int cut, int from, int to) {
        for (int t = from; t < to; t++) {
            int x = vertical ? f.x0() + cut : f.x0() + t;
            int y = vertical ? f.y0() + t : f.y0() + cut;
            c.shade(x, y, 1 - seam);
            if (vertical) {
                c.light(x + 1, y, seam * 0.4f);
            } else {
                c.light(x, y + 1, seam * 0.4f);
            }
        }
    }
}
