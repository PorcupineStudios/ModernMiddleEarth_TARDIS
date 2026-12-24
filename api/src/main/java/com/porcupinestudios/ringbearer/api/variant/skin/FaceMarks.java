package com.porcupinestudios.ringbearer.api.variant.skin;

import java.util.Comparator;
import java.util.List;

/**
 * Where a mob's eyes, mouth and snout are on its texture: found by {@link AutoMasks}, or labelled by hand
 * ({@link Masks}). What a face pass paints on, whatever variant it is for.
 */
public record FaceMarks(List<Mark> eyes, List<Mark> mouths, List<Mark> vents) {
    static final FaceMarks NONE = new FaceMarks(List.of(), List.of(), List.of());

    /** One of them, and the model face it lies on. */
    public record Mark(int x, int y, int w, int h, UvFace on) {}

    /** The mob's marks: as labelled, or found with these proportions if its face isn't. */
    static FaceMarks of(SkinCanvas c, AutoMasks auto) {
        Masks m = c.masks;
        return m.hasFace()
                ? new FaceMarks(marks(c, Masks.EYES), marks(c, Masks.MOUTH), marks(c, Masks.VENTS))
                : auto.find(c.faces);
    }

    private static List<Mark> marks(SkinCanvas c, String name) {
        return c.masks.get(name).stream().map(r -> new Mark(r.x(), r.y(), r.w(), r.h(), c.faces.stream()
                .filter(f -> f.x0() <= r.x() && f.y0() <= r.y() && f.x1() >= r.x() + r.w() && f.y1() >= r.y() + r.h())
                .min(Comparator.comparingInt(f -> f.width() * f.height()))
                .orElseGet(() -> new UvFace(r.x(), r.y(), r.x() + r.w(), r.y() + r.h(), Facing.FRONT, true)))).toList();
    }
}
