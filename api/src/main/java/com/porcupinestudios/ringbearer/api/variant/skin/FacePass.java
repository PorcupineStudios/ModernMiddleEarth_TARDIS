package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The face on the head's front: two eye sockets with the teardrop trail beneath, and a mouth slot. Everything is
 * anchored to fractions of the face, like UI anchors, and sized from it (a socket is one pixel per {@code eyeScale}
 * pixels of face width), so a rabbit, a cow and an orc all get a face that fits. Only the biggest front face of the
 * head that isn't a snout carries the eyes. A snout (a front face standing out in front of the skull, found from the
 * model's 3D boxes) gets a vent grille instead; the eyes go on the skull above it, or on the skull's sides when the
 * snout covers its whole front.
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
        List<UvFace> fronts = c.faces.stream()
                .filter(f -> f.head() && f.facing() == Facing.FRONT && f.width() >= 2 && f.height() >= 2).toList();
        // a snout (muzzle, beak, trunk, nose) is a smaller front face standing out in front of one it overlaps;
        // a hat layer is in front too, but no smaller, so it isn't one
        List<UvFace> snouts = fronts.stream().filter(f -> f.at() != null && fronts.stream()
                .anyMatch(o -> o != f && o.at() != null && o.at().z0() > f.at().z0() + 1e-3f
                        && o.at().overlapsFront(f.at()) && f.at().area() < 0.8f * o.at().area())).toList();
        Optional<UvFace> skull = fronts.stream()
                .filter(f -> f.width() >= 4 && f.height() >= 4 && !snouts.contains(f))
                .max(Comparator.comparingInt(f -> f.width() * f.height()));
        if (skull.isEmpty()) {
            skull = fronts.stream().filter(f -> f.width() >= 4 && f.height() >= 4)
                    .max(Comparator.comparingInt(f -> f.width() * f.height()));
        }
        if (skull.isEmpty()) {
            return;
        }
        UvFace s = skull.get();
        List<UvFace> covering = s.at() == null ? List.of() : snouts.stream()
                .filter(n -> n.at().z0() < s.at().z0() && n.at().overlapsFront(s.at())
                        && n.at().area() < 0.8f * s.at().area()).toList();
        if (covering.isEmpty()) {
            face(c, s, true);
            return;
        }
        // eyes go on the skull above the snout when there is room, else on its sides, like an animal's
        float top = (float) covering.stream().mapToDouble(n -> n.at().y0()).min().orElse(s.at().y1());
        int open = Math.round((top - s.at().y0()) / (s.at().y1() - s.at().y0()) * s.height());
        if (open >= Math.max(3, s.height() / 3)) {
            face(c, new UvFace(s.x0(), s.y0(), s.x1(), s.y0() + open, Facing.FRONT, true, s.at()), false);
        } else {
            sideEyes(c, s, top);
        }
        for (UvFace n : covering) {
            grille(c, n);
        }
    }

    /**
     * One eye on each side of the skull's box, near its front and just above the snout's top, for heads whose front is
     * mostly snout (horses, llamas). Sized from the side's shorter edge, so a llama's long head-and-neck box doesn't
     * get a huge eye.
     */
    private void sideEyes(SkinCanvas c, UvFace skull, float snoutTop) {
        UvFace.Placement a = skull.at();
        float eps = 1e-3f;
        int dark = SkinMath.parse(socket);
        c.faces.stream()
                .filter(f -> f.head() && f.facing() == Facing.SIDE && f.at() != null && f.width() >= 2 && f.height() >= 3
                        && Math.abs(f.at().z0() - a.z0()) < eps && Math.abs(f.at().y0() - a.y0()) < eps
                        && Math.abs(f.at().y1() - a.y1()) < eps)
                .forEach(f -> {
                    int sw = Math.max(1, Math.round(f.minSide() / (float) eyeScale));
                    int inset = Math.max(1, Math.round(f.width() * 0.2f));
                    int x = f.at().frontAtLowU() ? f.x0() + inset : f.x1() - inset - sw;
                    int above = Math.round((snoutTop - a.y0()) / (a.y1() - a.y0()) * f.height());
                    int y = f.y0() + Math.max(1, above - sw);
                    for (int dy = 0; dy < sw; dy++) {
                        for (int dx = 0; dx < sw; dx++) {
                            c.set(x + dx, y + dy, dark);
                        }
                    }
                    if (glow.isPresent()) {
                        c.set(x + sw / 2, y + sw / 2, SkinMath.parse(glow.get()));
                    }
                    for (int k = 0; k < Math.max(1, Math.round(f.height() * tear)); k++) {
                        c.set(x + sw / 2, y + sw + k, SkinMath.lerp(c.get(x + sw / 2, y + sw + k), dark, 0.5f));
                    }
                });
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

    private void face(SkinCanvas c, UvFace f, boolean mouth) {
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
        if (!mouth) {
            return;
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
