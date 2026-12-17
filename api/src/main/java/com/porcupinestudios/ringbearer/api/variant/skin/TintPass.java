package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

/**
 * Maps every visible pixel's brightness onto a three-colour metal ramp, keeping a share of the source's own colour,
 * so markings (a cow's patches, a hobbit's waistcoat) still read as darker or lighter plates. Runs on the whole
 * texture, not just captured faces, so parts hidden when the model was read are tinted too.
 *
 * @param dark     ramp colour for black
 * @param mid      ramp colour for mid grey
 * @param light    ramp colour for white
 * @param keepHue  0 = pure metal, 1 = the source's colour offsets kept in full
 * @param contrast brightness spread around the middle (1 = as the source)
 * @param headContrast the same for the head's faces, so hair and skin can fade into one smooth helmet
 */
public record TintPass(String dark, String mid, String light, float keepHue, float contrast, float headContrast)
        implements SkinPass {
    public static final String TYPE = "tint";
    public static final MapCodec<TintPass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("dark").forGetter(TintPass::dark),
            Codec.STRING.fieldOf("mid").forGetter(TintPass::mid),
            Codec.STRING.fieldOf("light").forGetter(TintPass::light),
            Codec.floatRange(0, 1).optionalFieldOf("keep_hue", 0.15f).forGetter(TintPass::keepHue),
            Codec.floatRange(0, 4).optionalFieldOf("contrast", 1.2f).forGetter(TintPass::contrast),
            Codec.floatRange(0, 4).optionalFieldOf("head_contrast").forGetter(p -> Optional.of(p.headContrast())))
            .apply(i, (d, m, l, k, c, hc) -> new TintPass(d, m, l, k, c, hc.orElse(c))));

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void paint(SkinCanvas c) {
        int d = SkinMath.parse(dark);
        int m = SkinMath.parse(mid);
        int l = SkinMath.parse(light);
        boolean[] head = new boolean[c.width * c.height];
        for (UvFace f : c.faces) {
            if (f.head()) {
                for (int y = Math.max(0, f.y0()); y < Math.min(c.height, f.y1()); y++) {
                    for (int x = Math.max(0, f.x0()); x < Math.min(c.width, f.x1()); x++) {
                        head[y * c.width + x] = true;
                    }
                }
            }
        }
        for (int y = 0; y < c.height; y++) {
            for (int x = 0; x < c.width; x++) {
                if (!c.solid(x, y)) {
                    continue;
                }
                int src = c.source(x, y);
                float lum = SkinMath.luma(src);
                float k = head[y * c.width + x] ? headContrast : contrast;
                float t = SkinMath.clamp01((lum - 0.5f) * k + 0.5f);
                int metal = t < 0.5f ? SkinMath.lerp(d, m, t * 2) : SkinMath.lerp(m, l, (t - 0.5f) * 2);
                int grey = Math.round(lum * 255);
                int r = SkinMath.r(metal) + Math.round((SkinMath.r(src) - grey) * keepHue);
                int g = SkinMath.g(metal) + Math.round((SkinMath.g(src) - grey) * keepHue);
                int b = SkinMath.b(metal) + Math.round((SkinMath.b(src) - grey) * keepHue);
                c.set(x, y, SkinMath.argb(255, r, g, b));
            }
        }
    }
}
