package com.porcupinestudios.ringbearer.api.variant.skin;

/**
 * One face of a model as it lies on the texture: a pixel rectangle {@code [x0, x1) x [y0, y1)}, which way the face
 * points and whether it belongs to the head. Read from the model by rendering it (client {@code ModelCapture}), or
 * laid out by hand for generated parts.
 *
 * @param at where the face sits in the model, or null when unknown (faces laid out by hand)
 */
public record UvFace(int x0, int y0, int x1, int y1, Facing facing, boolean head, Placement at) {
    public UvFace(int x0, int y0, int x1, int y1, Facing facing, boolean head) {
        this(x0, y0, x1, y1, facing, head, null);
    }

    /**
     * A face's bounds in model space (y points down, the front is -z) with the head unrotated, so passes can tell a
     * snout from the skull behind it.
     *
     * @param frontAtLowU whether the face's low-u (left) edge is its front-most edge; only meaningful on side faces
     */
    public record Placement(float x0, float y0, float z0, float x1, float y1, float z1, boolean frontAtLowU) {
        /** The area seen from the front. */
        public float area() {
            return (x1 - x0) * (y1 - y0);
        }

        /** Whether the two overlap when seen from the front. */
        public boolean overlapsFront(Placement o) {
            return x0 < o.x1 && o.x0 < x1 && y0 < o.y1 && o.y0 < y1;
        }
    }

    public int width() {
        return x1 - x0;
    }

    public int height() {
        return y1 - y0;
    }

    /** The shorter side: what decides how much detail fits (the "scaler" rule). */
    public int minSide() {
        return Math.min(width(), height());
    }

    /** A number for this face alone, from its place on the texture, so details never repeat between faces. */
    public long hash(long seed) {
        long h = seed ^ 0x9E3779B97F4A7C15L;
        h = SkinMath.mix(h + x0 * 31L + y0);
        return SkinMath.mix(h + x1 * 131L + y1 * 7L);
    }
}
