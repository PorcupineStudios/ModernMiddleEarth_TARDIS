package com.porcupinestudios.ringbearer.api.variant.skin;

import java.util.List;

/**
 * The texture being painted: the source pixels (read only), the output pixels, and the model's faces on it. Passes
 * read {@link #source} and change {@link #out}. Pixels with no alpha in the source stay untouched by every helper, so
 * see-through parts (hat layers, gaps) stay see-through.
 */
public final class SkinCanvas {
    public final int width;
    public final int height;
    private final int[] source;
    private final int[] out;
    public final List<UvFace> faces;
    public final long seed;
    /** The regions labelled by hand, or {@link Masks#AUTO}. */
    public final Masks masks;

    public SkinCanvas(int width, int height, int[] source, List<UvFace> faces, long seed) {
        this(width, height, source, faces, seed, Masks.AUTO);
    }

    public SkinCanvas(int width, int height, int[] source, List<UvFace> faces, long seed, Masks masks) {
        if (source.length != width * height) {
            throw new IllegalArgumentException("source is " + source.length + " pixels, not " + width + "x" + height);
        }
        this.width = width;
        this.height = height;
        this.source = source;
        this.out = source.clone();
        this.faces = List.copyOf(masks.mark(faces));
        this.seed = seed;
        this.masks = masks;
    }

    public boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    public int source(int x, int y) {
        return source[y * width + x];
    }

    public int get(int x, int y) {
        return out[y * width + x];
    }

    /** True if the source has a visible pixel there. */
    public boolean solid(int x, int y) {
        return inside(x, y) && SkinMath.a(source(x, y)) > 0;
    }

    /** Sets a pixel if it is solid in the source, keeping the source's alpha. */
    public void set(int x, int y, int argb) {
        if (solid(x, y)) {
            out[y * width + x] = (argb & 0x00FFFFFF) | (source(x, y) & 0xFF000000);
        }
    }

    /** Sets a pixel even where the source is clear (cut-outs, glows). */
    public void force(int x, int y, int argb) {
        if (inside(x, y)) {
            out[y * width + x] = argb;
        }
    }

    public void shade(int x, int y, float factor) {
        if (solid(x, y)) {
            set(x, y, SkinMath.scale(get(x, y), factor));
        }
    }

    public void light(int x, int y, float amount) {
        if (solid(x, y)) {
            set(x, y, SkinMath.lighten(get(x, y), amount));
        }
    }

    /** The painted pixels, ARGB, row by row. */
    public int[] result() {
        return out.clone();
    }
}
