package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Cuts every face into crystal facets: seeded points scattered about {@code size} pixels apart split the face into
 * cells (nearest point wins), each cell lit or shaded by up to {@code spread} as if tilted to the light, with a pale
 * line where two cells meet and a few cells flashing bright ({@code glint} is the share of them). Faces smaller than
 * three pixels both ways get one flat shade. For crystal, ice and gem variants.
 */
public record FacetsPass(int size, float spread, float edge, float glint) implements SkinPass {
    public static final String TYPE = "facets";
    public static final MapCodec<FacetsPass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(2, 64).optionalFieldOf("size", 4).forGetter(FacetsPass::size),
            Codec.floatRange(0, 1).optionalFieldOf("spread", 0.22f).forGetter(FacetsPass::spread),
            Codec.floatRange(0, 1).optionalFieldOf("edge", 0.35f).forGetter(FacetsPass::edge),
            Codec.floatRange(0, 1).optionalFieldOf("glint", 0.08f).forGetter(FacetsPass::glint))
            .apply(i, FacetsPass::new));

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void paint(SkinCanvas c) {
        for (UvFace f : c.faces) {
            long h = f.hash(c.seed);
            int w = f.width();
            int ht = f.height();
            if (w <= 0 || ht <= 0) {
                continue;
            }
            if (w < 3 && ht < 3) {
                float t = SkinMath.unit(h, 0) * 2 - 1;
                fill(c, f, t);
                continue;
            }
            // one point per size x size cell of a grid, jittered inside it
            int gx = Math.max(1, (w + size - 1) / size);
            int gy = Math.max(1, (ht + size - 1) / size);
            float[] px = new float[gx * gy];
            float[] py = new float[gx * gy];
            float[] tone = new float[gx * gy];
            for (int j = 0; j < gy; j++) {
                for (int i = 0; i < gx; i++) {
                    int k = j * gx + i;
                    px[k] = (i + 0.15f + SkinMath.unit(h, 3 * k) * 0.7f) * w / gx;
                    py[k] = (j + 0.15f + SkinMath.unit(h, 3 * k + 1) * 0.7f) * ht / gy;
                    float u = SkinMath.unit(h, 3 * k + 2);
                    tone[k] = u < glint ? 2 : u * 2 - 1;
                }
            }
            int[] owner = new int[w * ht];
            for (int y = 0; y < ht; y++) {
                for (int x = 0; x < w; x++) {
                    float best = Float.MAX_VALUE;
                    int who = 0;
                    for (int k = 0; k < px.length; k++) {
                        float dx = x + 0.5f - px[k];
                        float dy = y + 0.5f - py[k];
                        float d = dx * dx + dy * dy;
                        if (d < best) {
                            best = d;
                            who = k;
                        }
                    }
                    owner[y * w + x] = who;
                }
            }
            for (int y = 0; y < ht; y++) {
                for (int x = 0; x < w; x++) {
                    int k = owner[y * w + x];
                    int ax = f.x0() + x;
                    int ay = f.y0() + y;
                    boolean seam = (x + 1 < w && owner[y * w + x + 1] != k) || (y + 1 < ht && owner[(y + 1) * w + x] != k);
                    if (seam) {
                        c.light(ax, ay, edge);
                    } else if (tone[k] > 1) {
                        c.light(ax, ay, spread * 2.2f);
                    } else if (tone[k] >= 0) {
                        c.light(ax, ay, spread * tone[k]);
                    } else {
                        c.shade(ax, ay, 1 + spread * tone[k]);
                    }
                }
            }
        }
    }

    private void fill(SkinCanvas c, UvFace f, float t) {
        for (int y = f.y0(); y < f.y1(); y++) {
            for (int x = f.x0(); x < f.x1(); x++) {
                if (t >= 0) {
                    c.light(x, y, spread * t);
                } else {
                    c.shade(x, y, 1 + spread * t);
                }
            }
        }
    }
}
