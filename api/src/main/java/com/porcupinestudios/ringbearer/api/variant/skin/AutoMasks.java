package com.porcupinestudios.ringbearer.api.variant.skin;

import com.porcupinestudios.ringbearer.api.variant.skin.FaceMarks.Mark;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Finds a face on any head without being told: everything is anchored to fractions of the head's front, like UI
 * anchors, and sized from it, so a rabbit, a cow and an orc all get a face that fits. Only the biggest front face of
 * the head that isn't a snout carries the eyes. A snout (a front face standing out in front of the skull, found from
 * the model's 3D boxes) becomes a vent instead of a mouth; the eyes go on the skull above it, or on the skull's sides
 * when the snout covers its whole front.
 *
 * @param eyeRow   eye height as a fraction of the face, from the top
 * @param eyeGap   eye centre distance from each side, as a fraction of the width
 * @param mouthRow mouth height as a fraction of the face
 * @param eyeScale one eye pixel per this many pixels of face
 */
public record AutoMasks(float eyeRow, float eyeGap, float mouthRow, int eyeScale) {

    FaceMarks find(List<UvFace> faces) {
        List<UvFace> all = faces.stream()
                .filter(f -> f.head() && f.facing() == Facing.FRONT && f.width() >= 2 && f.height() >= 2).toList();
        List<UvFace> fronts = all.stream().filter(f -> all.stream().noneMatch(o -> isNeck(f, o))).toList();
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
            return FaceMarks.NONE;
        }
        UvFace s = skull.get();
        List<UvFace> covering = s.at() == null ? List.of() : snouts.stream()
                .filter(n -> n.at().z0() < s.at().z0() && n.at().overlapsFront(s.at())
                        && n.at().area() < 0.8f * s.at().area()).toList();
        if (covering.isEmpty()) {
            List<Mark> eyes = frontEyes(s);
            return new FaceMarks(eyes, List.of(mouth(s, eyes)), List.of());
        }
        // eyes go on the skull above the snout when there is room, else on its sides, like an animal's
        float top = (float) covering.stream().mapToDouble(n -> n.at().y0()).min().orElse(s.at().y1());
        int open = Math.round((top - s.at().y0()) / (s.at().y1() - s.at().y0()) * s.height());
        List<Mark> eyes = open >= Math.max(3, s.height() / 3)
                ? frontEyes(new UvFace(s.x0(), s.y0(), s.x1(), s.y0() + open, Facing.FRONT, true, s.at()))
                : sideEyes(faces, s, top);
        return new FaceMarks(eyes, List.of(), covering.stream()
                .map(n -> new Mark(n.x0(), n.y0(), n.width(), n.height(), n)).toList());
    }

    /** Whether {@code f} is a neck under the head's front {@code o}: long, and topped by it (a deer's, a camel's). */
    private static boolean isNeck(UvFace f, UvFace o) {
        return o != f && f.at() != null && o.at() != null && o.width() >= 4 && o.height() >= 4
                && isNeck(f.at().x1() - f.at().x0(), f.at().y0(), f.at().y1(), o.at().y1());
    }

    /** Whether a box this wide, from {@code top} down to {@code bottom}, is a neck under one that ends at {@code end}. */
    public static boolean isNeck(float width, float top, float bottom, float end) {
        return bottom - top >= 1.5f * width && end <= top + 0.25f * (bottom - top);
    }

    private List<Mark> frontEyes(UvFace f) {
        int w = f.width();
        int h = f.height();
        int sw = Math.max(1, Math.round(w / (float) eyeScale));
        int sh = Math.max(1, Math.round(h / (float) eyeScale));
        int y = f.y0() + Math.round(h * eyeRow) - sh / 2;
        int gap = Math.round(w * eyeGap);
        int left = f.x0() + gap - sw / 2;
        int right = f.x1() - gap - (sw + 1) / 2;
        if (right <= left + sw) {
            right = left + sw + 1;
        }
        return List.of(new Mark(left, y, sw, sh, f), new Mark(right, y, sw, sh, f));
    }

    /** Centred, and narrower than the eyes so their tears never join it into a grin. */
    private Mark mouth(UvFace f, List<Mark> eyes) {
        int w = f.width();
        int between = eyes.get(1).x() - eyes.get(0).x() - eyes.get(0).w();
        int mw = Math.max(1, Math.min(between, Math.round(w * 0.3f)));
        return new Mark(f.x0() + (w - mw) / 2, f.y0() + Math.round(f.height() * mouthRow), mw,
                f.height() >= 12 ? 2 : 1, f);
    }

    /**
     * One eye on each side of the skull's box, near its front and just above the snout's top, for heads whose front is
     * mostly snout (horses, llamas). Sized from the side's shorter edge, so a llama's long head-and-neck box doesn't
     * get a huge eye.
     */
    private List<Mark> sideEyes(List<UvFace> faces, UvFace skull, float snoutTop) {
        UvFace.Placement a = skull.at();
        float eps = 1e-3f;
        List<Mark> eyes = new ArrayList<>();
        faces.stream()
                .filter(f -> f.head() && f.facing() == Facing.SIDE && f.at() != null && f.width() >= 2 && f.height() >= 3
                        && Math.abs(f.at().z0() - a.z0()) < eps && Math.abs(f.at().y0() - a.y0()) < eps
                        && Math.abs(f.at().y1() - a.y1()) < eps)
                .forEach(f -> {
                    int sw = Math.max(1, Math.round(f.minSide() / (float) eyeScale));
                    int inset = Math.max(1, Math.round(f.width() * 0.2f));
                    int x = f.at().frontAtLowU() ? f.x0() + inset : f.x1() - inset - sw;
                    int above = Math.round((snoutTop - a.y0()) / (a.y1() - a.y0()) * f.height());
                    eyes.add(new Mark(x, f.y0() + Math.max(1, above - sw), sw, sw, f));
                });
        return eyes;
    }
}
