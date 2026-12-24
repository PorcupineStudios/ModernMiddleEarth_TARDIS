package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;

/**
 * The face: two eye sockets with the teardrop trail beneath, a mouth slot, and a vent grille on a snout. Where they are
 * comes from the mob's labelled masks, or is found by {@link AutoMasks} with this pass's proportions.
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
        FaceMarks face = FaceMarks.of(c, new AutoMasks(eyeRow, eyeGap, mouthRow, eyeScale));
        if (!c.masks.hasFace()) { // a faint brow plate above the eyes
            face.eyes().stream().filter(e -> e.on().facing() == Facing.FRONT).limit(1).forEach(e -> {
                for (int x = e.on().x0() + 1; x < e.on().x1() - 1; x++) {
                    c.shade(x, e.y() - 1, 0.82f);
                }
            });
        }
        face.eyes().forEach(e -> eye(c, e));
        face.mouths().forEach(m -> mouth(c, m));
        face.vents().forEach(v -> grille(c, v.on()));
    }

    /** A socket, lit inside if there is room, and the teardrop under it, which fades out on a head's front. */
    private void eye(SkinCanvas c, FaceMarks.Mark e) {
        int dark = SkinMath.parse(socket);
        for (int dy = 0; dy < e.h(); dy++) {
            for (int dx = 0; dx < e.w(); dx++) {
                c.set(e.x() + dx, e.y() + dy, dark);
            }
        }
        boolean side = e.on().facing() == Facing.SIDE;
        if (glow.isPresent() && (side || e.w() >= 2)) {
            c.set(e.x() + e.w() / 2, e.y() + e.h() / 2, SkinMath.parse(glow.get()));
        }
        int x = e.x() + e.w() / 2;
        // a labelled face can be a whole tall body (an ent's trunk): no longer than on a square one
        int face = c.masks.hasFace() ? Math.min(e.on().height(), e.on().width()) : e.on().height();
        int length = Math.max(1, Math.round(face * tear));
        for (int k = 0; k < length; k++) {
            int y = e.y() + e.h() + k;
            if (c.masks.hasFace() && y >= e.on().y1()) {
                break; // a labelled eye can be a box of its own, with something else below it on the texture
            }
            float dim = side ? 0.5f : 0.35f + 0.6f * (1 - (k + 1f) / (length + 1));
            c.set(x, y, SkinMath.lerp(c.get(x, y), dark, dim));
        }
    }

    private void mouth(SkinCanvas c, FaceMarks.Mark m) {
        int dark = SkinMath.parse(socket);
        boolean bars = m.on().width() >= 12;
        for (int dx = 0; dx < m.w(); dx++) {
            int x = m.x() + dx;
            for (int r = 0; r < m.h(); r++) {
                boolean bar = bars && dx % 2 == 1 && r == 0;
                c.set(x, m.y() + r, bar ? SkinMath.lerp(dark, c.get(x, m.y() + r), 0.35f) : dark);
            }
            c.light(x, m.y() + m.h(), 0.25f);
        }
    }

    /** A snout's front becomes a vent: dark slots on every other row, so it reads as a mouth, never as eyes. */
    private void grille(SkinCanvas c, UvFace f) {
        int dark = SkinMath.parse(socket);
        int w = f.width();
        int h = f.height();
        int inset = w >= 5 ? 1 : 0;
        int y0 = f.y0() + (h >= 4 ? 1 : 0);
        int y1 = f.y1() - (h >= 4 ? 1 : 0);
        for (int y = y0; y < y1; y++) {
            boolean slot = (y - y0) % 2 == (h >= 4 ? 1 : 0);
            for (int x = f.x0() + inset; x < f.x1() - inset; x++) {
                if (slot) {
                    c.set(x, y, SkinMath.lerp(c.get(x, y), dark, 0.8f));
                } else {
                    c.light(x, y, 0.2f);
                }
            }
        }
    }
}
