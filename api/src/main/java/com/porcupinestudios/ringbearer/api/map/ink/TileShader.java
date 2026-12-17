package com.porcupinestudios.ringbearer.api.map.ink;

/**
 * Turns a region's columns into a picture in a style: block colours lit by their slopes (Xaero's 3D light and
 * JourneyMap's two-pass slope shading), brighter the higher they stand, darker where walled in, shadows cast by a low
 * sun, water washed and deepening, ink where the ground steps, then the paper showing through with its grain and the
 * chunk grid. Pure (no game state), so it runs on a worker thread and in unit tests.
 */
public final class TileShader {
    private TileShader() {}

    /**
     * The colours a style gives each biome, worked out once per tile on the main thread.
     *
     * @param water    the water colour of each of the window's biomes (ARGB)
     * @param wash     the wash colour of each biome, 0 for none
     * @param washMix  how strong each wash is, 0-255
     */
    public record Biomes(int[] water, int[] wash, int[] washMix) {
        public static Biomes plain(int count, int waterColor) {
            int[] w = new int[count];
            java.util.Arrays.fill(w, waterColor);
            return new Biomes(w, new int[count], new int[count]);
        }
    }

    /** ARGB, 512 x 512 (row z, then x); columns nobody explored are clear (0). */
    public static int[] shade(TileWindow w, InkStyle style, Biomes biomes) {
        int n = MapRegion.SIZE;
        int[] out = new int[n * n];
        InkStyle.Shading sh = style.shading();
        InkStyle.Shadow sd = style.shadow();
        InkStyle.Water wa = style.water();
        InkStyle.Ink ink = style.ink();
        InkStyle.Paper paper = style.paper();

        double az = Math.toRadians(sd.azimuth());
        double el = Math.toRadians(sd.elevation());
        // towards the sun: north is -z
        double sunX = Math.sin(az) * Math.cos(el);
        double sunZ = -Math.cos(az) * Math.cos(el);
        double sunY = Math.sin(el);
        double flat = sh.lightBase() + sh.light3d() * sunY;
        double stepX = Math.sin(az);
        double stepZ = -Math.cos(az);
        double rise = Math.tan(el);
        int nwX = (int) Math.signum(Math.round(stepX * 1.4));
        int nwZ = (int) Math.signum(Math.round(stepZ * 1.4));
        if (nwX == 0 && nwZ == 0) {
            nwX = -1;
            nwZ = -1;
        }

        for (int z = 0; z < n; z++) {
            int wz = z + TileWindow.PAD;
            for (int x = 0; x < n; x++) {
                if (!w.explored(x >> 4, z >> 4)) {
                    continue;
                }
                int wx = x + TileWindow.PAD;
                int i = wz * TileWindow.SIDE + wx;
                int h = w.height[i];
                if (h == MapRegion.UNKNOWN) {
                    continue;
                }
                int base = w.color[i];
                int depth = w.water[i] & 0xFF;
                int b = w.biome[i];

                // light from the slope (Xaero): normal from the height differences
                double gx = height(w, wx + 1, wz, h) - height(w, wx - 1, wz, h);
                double gz = height(w, wx, wz + 1, h) - height(w, wx, wz - 1, h);
                double len = Math.sqrt(gx * gx + 4 + gz * gz);
                double dot = (-gx * sunX + 2 * sunY - gz * sunZ) / len;
                double f = (sh.lightBase() + sh.light3d() * dot) / flat;

                // JourneyMap's two passes: against the block towards the sun, then the two beside it
                f *= slope(h - height(w, wx + nwX, wz + nwZ, h), sh.slopeMin(), sh.slopeMax(), sh.primaryDown(), sh.primaryUp());
                double side = (height(w, wx + nwX, wz, h) + height(w, wx, wz + nwZ, h)) / 2.0;
                f *= slope(h - side, sh.slopeMin(), sh.slopeMax(), sh.secondaryDown(), sh.secondaryUp());

                // height depth
                f *= clamp(1 + (h - sh.depthReference()) * sh.heightDepth(), sh.depthMin(), sh.depthMax());

                // walled in by higher ground
                if (sh.occlusion() > 0) {
                    int higher = 0;
                    for (int dz = -1; dz <= 1; dz++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            if ((dx != 0 || dz != 0) && height(w, wx + dx, wz + dz, h) >= h + 2) {
                                higher++;
                            }
                        }
                    }
                    f *= 1 - sh.occlusion() * higher / 8.0;
                }

                // cast shadow from a low sun
                if (sd.strength() > 0 && sd.reach() > 0) {
                    for (int s = 1; s <= sd.reach(); s++) {
                        int sx = wx + (int) Math.round(stepX * s);
                        int sz = wz + (int) Math.round(stepZ * s);
                        if (height(w, sx, sz, Integer.MIN_VALUE) > h + s * rise) {
                            f *= 1 - sd.strength();
                            break;
                        }
                    }
                }
                f = clamp(f, 0.25, 1.7);

                int c = base;
                if (depth > 0) {
                    int tint = wa.tint().orElse(b >= 0 && b < biomes.water().length ? biomes.water()[b] : 0xFF3F76E4);
                    c = lerp(scale(base, 0.85), tint, wa.alpha());
                    c = scale(c, 1 - Math.min(wa.maxDarken(), depth * wa.darken()));
                    f = 1 + (f - 1) * 0.35; // water lies flat: only a hint of the slope
                }
                c = scale(c, f);
                if (b >= 0 && b < biomes.wash().length && biomes.washMix()[b] > 0) {
                    c = lerp(c, biomes.wash()[b], biomes.washMix()[b] / 255f);
                }

                // ink where the ground steps down to the next column
                int low = Math.min(Math.min(height(w, wx + 1, wz, h), height(w, wx - 1, wz, h)),
                        Math.min(height(w, wx, wz + 1, h), height(w, wx, wz - 1, h)));
                if (h - low >= ink.outlineStep()) {
                    c = lerp(c, ink.line(), ink.outline());
                }

                c = lerp(c, paper.color(), paper.blend());
                if (paper.grain() > 0) {
                    c = scale(c, 1 + (grain(x + w.rx * n, z + w.rz * n) - 0.5) * 2 * paper.grain());
                }
                if (ink.grid() > 0 && ((x & 15) == 0 || (z & 15) == 0)) {
                    c = lerp(c, ink.line(), ink.grid());
                }
                out[z * n + x] = 0xFF000000 | c & 0xFFFFFF;
            }
        }
        return out;
    }

    /** A neighbour's height, or {@code fallback} where it is unknown (so unexplored edges read as flat). */
    private static int height(TileWindow w, int wx, int wz, int fallback) {
        if (wx < 0 || wz < 0 || wx >= TileWindow.SIDE || wz >= TileWindow.SIDE) {
            return fallback;
        }
        int h = w.height[wz * TileWindow.SIDE + wx];
        return h == MapRegion.UNKNOWN ? fallback : h;
    }

    /** JourneyMap-style: a step smaller than min is flat, larger than max counts as max. */
    static double slope(double diff, float min, float max, float down, float up) {
        double a = Math.abs(diff);
        if (a < min) {
            return 1;
        }
        double t = Math.min(a, max) / max;
        return 1 + ((diff < 0 ? down : up) - 1) * t;
    }

    static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }

    static int scale(int c, double f) {
        int r = (int) clamp(((c >> 16) & 0xFF) * f, 0, 255);
        int g = (int) clamp(((c >> 8) & 0xFF) * f, 0, 255);
        int b = (int) clamp((c & 0xFF) * f, 0, 255);
        return c & 0xFF000000 | r << 16 | g << 8 | b;
    }

    static int lerp(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    /** Paper grain: a steady hash of the block, 0-1. */
    static double grain(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }

    /** A smaller copy for far zooms: each pixel the average of an 8 x 8 block (clear if all clear). */
    public static int[] shrink(int[] full, int by) {
        int n = MapRegion.SIZE / by;
        int[] out = new int[n * n];
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                long r = 0;
                long g = 0;
                long b = 0;
                int count = 0;
                for (int dz = 0; dz < by; dz++) {
                    for (int dx = 0; dx < by; dx++) {
                        int c = full[(z * by + dz) * MapRegion.SIZE + x * by + dx];
                        if (c != 0) {
                            r += (c >> 16) & 0xFF;
                            g += (c >> 8) & 0xFF;
                            b += c & 0xFF;
                            count++;
                        }
                    }
                }
                if (count * 2 >= by * by) {
                    out[z * n + x] = 0xFF000000 | (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
                }
            }
        }
        return out;
    }
}
