package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.Optional;

/**
 * The face on the head's front: two eye sockets with the teardrop trail beneath, and a mouth slot. Everything is
 * anchored to fractions of the face, like UI anchors, and sized from it (a socket is one pixel per {@code eyeScale}
 * pixels of face width), so a rabbit, a cow and an orc all get a face that fits. Only the biggest front face of the
 * head is used, so snouts and horns are left alone.
 *
 * @param socket  socket and slot colour
 * @param glow    optional colour lit inside sockets two or more pixels wide
 * @param eyeRow  eye height as a fraction of the face, from the top
 * @param eyeGap  eye centre distance from each side, as a fraction of the width
 * @param mouthRow mouth height as a fraction of the face
 * @param tear    teardrop length as a fraction of the face height
 */
public record FacePass(String socket, Optional<String> glow, float eyeRow, float eyeGap, float mouthRow, float tear,
                       int eyeScale) implements SkinPass {
    public static final String TYPE = "face";
    public static final MapCodec<FacePass> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.optionalFieldOf("socket", "#0E1012").forGetter(FacePass::socket),
            Codec.STRING.optionalFieldOf("glow").forGetter(FacePass::glow),
            Codec.floatRange(0, 1).optionalFieldOf("eye_row", 0.4f).forGetter(FacePass::eyeRow),
            Codec.floatRange(0, 0.5f).optionalFieldOf("eye_gap", 0.28f).forGetter(FacePass::eyeGap),
            Codec.floatRange(0, 1).optionalFieldOf("mouth_row", 0.74f).forGetter(FacePass::mouthRow),
            Codec.floatRange(0, 1).optionalFieldOf("tear", 0.2f).forGetter(FacePass::tear),
            Codec.intRange(2, 64).optionalFieldOf("eye_scale", 6).forGetter(FacePass::eyeScale))
            .apply(i, FacePass::new));

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void paint(SkinCanvas c) {
        c.faces.stream()
                .filter(f -> f.head() && f.facing() == Facing.FRONT && f.width() >= 4 && f.height() >= 4)
                .max(Comparator.comparingInt(f -> f.width() * f.height()))
                .ifPresent(f -> face(c, f));
    }

    private void face(SkinCanvas c, UvFace f) {
        int dark = SkinMath.parse(socket);
        int w = f.width();
        int h = f.height();
        int sw = Math.max(1, Math.round(w / (float) eyeScale));
        int sh = Math.max(1, Math.round(h / (float) eyeScale));
        int ey = f.y0() + Math.round(h * eyeRow) - sh / 2;
        int gap = Math.round(w * eyeGap);
        int leftX = f.x0() + gap - sw / 2;
        int rightX = f.x1() - gap - (sw + 1) / 2;
        if (rightX <= leftX + sw) {
            rightX = leftX + sw + 1;
        }
        // a faint brow plate above the eyes
        for (int x = f.x0() + 1; x < f.x1() - 1; x++) {
            c.shade(x, ey - 1, 0.82f);
        }
        int tearLength = Math.max(1, Math.round(h * tear));
        for (int eyeX : new int[] {leftX, rightX}) {
            for (int dy = 0; dy < sh; dy++) {
                for (int dx = 0; dx < sw; dx++) {
                    c.set(eyeX + dx, ey + dy, dark);
                }
            }
            if (sw >= 2 && glow.isPresent()) {
                c.set(eyeX + sw / 2, ey + sh / 2, SkinMath.parse(glow.get()));
            }
            int tx = eyeX + sw / 2;
            for (int k = 0; k < tearLength; k++) {
                float fade = 1 - (k + 1f) / (tearLength + 1);
                c.set(tx, ey + sh + k, SkinMath.lerp(c.get(tx, ey + sh + k), dark, 0.35f + 0.6f * fade));
            }
        }
        int my = f.y0() + Math.round(h * mouthRow);
        // centred, and narrower than the eyes so the tears never join it into a grin
        int mw = Math.max(1, Math.min(rightX - leftX - sw, Math.round(w * 0.3f)));
        int mx0 = f.x0() + (w - mw) / 2;
        int mx1 = mx0 + mw;
        int rows = h >= 12 ? 2 : 1;
        for (int x = mx0; x < mx1; x++) {
            for (int r = 0; r < rows; r++) {
                boolean bar = w >= 12 && (x - mx0) % 2 == 1 && r == 0;
                c.set(x, my + r, bar ? SkinMath.lerp(dark, c.get(x, my + r), 0.35f) : dark);
            }
            c.light(x, my + rows, 0.25f);
        }
    }
}
