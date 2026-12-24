package com.porcupinestudios.ringbearer.api.variant.skin;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Named regions of a mob's texture: {@code eyes}, {@code mouth}, {@code vents} (a snout's front), {@code head}, or any
 * other name a pass asks for. Labelled by hand for a mob ({@code variant_masks} files, client {@code VariantMasks}), or
 * {@link #AUTO}, where each pass finds its own ({@link AutoMasks}).
 */
public record Masks(Map<String, List<Rect>> regions) {
    public static final String EYES = "eyes";
    public static final String MOUTH = "mouth";
    public static final String VENTS = "vents";
    public static final String HEAD = "head";
    /** Nothing labelled: everything is found automatically. */
    public static final Masks AUTO = new Masks(Map.of());
    public static final Codec<Map<String, List<Rect>>> CODEC = Codec.unboundedMap(Codec.STRING, Rect.CODEC.listOf());

    /** A rectangle in texture pixels, written {@code [x, y, width, height]}. */
    public record Rect(int x, int y, int w, int h) {
        public static final Codec<Rect> CODEC = Codec.INT.listOf(4, 4)
                .xmap(l -> new Rect(l.get(0), l.get(1), l.get(2), l.get(3)), r -> List.of(r.x, r.y, r.w, r.h));

        /** Whether the middle of a face lies in it. */
        boolean holds(UvFace f) {
            int cx = f.x0() + f.x1();
            int cy = f.y0() + f.y1();
            return cx >= 2 * x && cx < 2 * (x + w) && cy >= 2 * y && cy < 2 * (y + h);
        }
    }

    public List<Rect> get(String name) {
        return regions.getOrDefault(name, List.of());
    }

    /** Whether the face is labelled by hand, so nothing about it is guessed. */
    public boolean hasFace() {
        return regions.containsKey(EYES) || regions.containsKey(MOUTH) || regions.containsKey(VENTS);
    }

    /** The same regions on a texture {@code sx} by {@code sy} times the size they were labelled at (a finer pack). */
    public Masks scaled(float sx, float sy) {
        return sx == 1 && sy == 1 ? this : new Masks(regions.entrySet().stream().collect(Collectors.toMap(
                Map.Entry::getKey, e -> e.getValue().stream().map(r -> new Rect(Math.round(r.x * sx),
                        Math.round(r.y * sy), Math.max(1, Math.round(r.w * sx)), Math.max(1, Math.round(r.h * sy))))
                        .toList())));
    }

    /** The faces, with those in the {@code head} region marked as the head's. */
    List<UvFace> mark(List<UvFace> faces) {
        List<Rect> head = get(HEAD);
        return head.isEmpty() ? faces : faces.stream()
                .map(f -> f.head() || head.stream().noneMatch(r -> r.holds(f)) ? f
                        : new UvFace(f.x0(), f.y0(), f.x1(), f.y1(), f.facing(), true, f.at()))
                .toList();
    }
}
