package com.porcupinestudios.ringbearer.api.variant.skin;

/** Colour and hash helpers for the skin painter. Colours are ARGB ints. */
public final class SkinMath {
    private SkinMath() {}

    public static int a(int c) {
        return c >>> 24;
    }

    public static int r(int c) {
        return c >> 16 & 0xFF;
    }

    public static int g(int c) {
        return c >> 8 & 0xFF;
    }

    public static int b(int c) {
        return c & 0xFF;
    }

    public static int argb(int a, int r, int g, int b) {
        return clamp(a) << 24 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    public static int clamp(int v) {
        return v < 0 ? 0 : Math.min(v, 255);
    }

    public static float clamp01(float v) {
        return v < 0 ? 0 : Math.min(v, 1);
    }

    /** Perceived brightness, 0..1. */
    public static float luma(int c) {
        return (0.299f * r(c) + 0.587f * g(c) + 0.114f * b(c)) / 255f;
    }

    public static int lerp(int from, int to, float t) {
        return argb(a(from), Math.round(r(from) + (r(to) - r(from)) * t), Math.round(g(from) + (g(to) - g(from)) * t),
                Math.round(b(from) + (b(to) - b(from)) * t));
    }

    /** Multiplies the colour by {@code f} (below 1 darkens), keeping alpha. */
    public static int scale(int c, float f) {
        return argb(a(c), Math.round(r(c) * f), Math.round(g(c) * f), Math.round(b(c) * f));
    }

    /** Moves the colour {@code t} of the way to white, keeping alpha. */
    public static int lighten(int c, float t) {
        return lerp(c, c | 0x00FFFFFF, t);
    }

    /** Parses {@code #RRGGBB} or {@code RRGGBB} to an opaque ARGB colour. */
    public static int parse(String hex) {
        String s = hex.startsWith("#") ? hex.substring(1) : hex;
        return 0xFF000000 | Integer.parseInt(s, 16);
    }

    public static String hex(int c) {
        return String.format("#%06X", c & 0xFFFFFF);
    }

    /** SplitMix64 finaliser: a well spread hash of {@code z}. */
    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** A float in [0, 1) from a hash and an index. */
    public static float unit(long hash, int index) {
        return (mix(hash + index * 0x632BE59BD9B4E019L) >>> 40) / (float) (1 << 24);
    }
}
