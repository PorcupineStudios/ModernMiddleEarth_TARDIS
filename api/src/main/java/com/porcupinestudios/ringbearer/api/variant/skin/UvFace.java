package com.porcupinestudios.ringbearer.api.variant.skin;

/**
 * One face of a model as it lies on the texture: a pixel rectangle {@code [x0, x1) x [y0, y1)}, which way the face
 * points and whether it belongs to the head. Read from the model by rendering it (client {@code ModelCapture}), or
 * laid out by hand for generated parts.
 */
public record UvFace(int x0, int y0, int x1, int y1, Facing facing, boolean head) {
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
