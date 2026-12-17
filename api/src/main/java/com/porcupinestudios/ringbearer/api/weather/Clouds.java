package com.porcupinestudios.ringbearer.api.weather;

import com.google.gson.JsonObject;
import java.util.Arrays;
import java.util.stream.IntStream;
import net.minecraft.util.GsonHelper;

/**
 * The clouds by kind (WMO genera), worked out each step from the model (lotr/docs/weather.md "Clouds"): three layers a
 * cell, each with its cover and its kind, the cloud's water (how dark it is from below) and how tall its towers stand.
 *
 * <ul>
 * <li><b>Low</b> (base ~0.5-2 km): cumulus (afternoon convection over land, after a cold front), stratocumulus (moist
 * air without lift), stratus (saturated still air, sea and valley), nimbostratus (steady rain under a front's
 * shield), cumulonimbus (thunderstorms and a cold front's line).</li>
 * <li><b>Mid</b> (~3-5 km): altostratus (a warm front's shield, over nimbostratus), altocumulus (patches in moist mid
 * air; castellanus on mornings before storms).</li>
 * <li><b>High</b> (~8-11 km): cirrus (far ahead of a warm front, the jet's streaks, thunderstorms' anvils),
 * cirrostratus (the veil nearer the front), cirrocumulus (rare grains).</li>
 * </ul>
 *
 * A warm front coming brings them in the order seen on Earth: cirrus, cirrostratus, altostratus, nimbostratus and the
 * rain; a cold front's towers pass, then showers in the clear cold air. Patches come from a slowly changing noise of
 * place and time (the same for the same world: the clouds of a past moment are the same for a time traveller).
 * Tuning: {@code clouds} in {@code weather/settings.json}.
 */
public final class Clouds {
    public static final int NONE = 0;
    public static final int CUMULUS = 1;
    public static final int STRATOCUMULUS = 2;
    public static final int STRATUS = 3;
    public static final int NIMBOSTRATUS = 4;
    public static final int CUMULONIMBUS = 5;
    public static final int ALTOCUMULUS = 6;
    public static final int ALTOSTRATUS = 7;
    public static final int CIRRUS = 8;
    public static final int CIRROSTRATUS = 9;
    public static final int CIRROCUMULUS = 10;
    public static final String[] NAMES = {"clear", "cumulus", "stratocumulus", "stratus", "nimbostratus",
        "cumulonimbus", "altocumulus", "altostratus", "cirrus", "cirrostratus", "cirrocumulus"};

    /** Bytes a cell: low cover, low kind, mid cover, mid kind, high cover, high kind, water, tower. */
    public static final int STRIDE = 8;
    public static final int LOW_COVER = 0;
    public static final int LOW_KIND = 1;
    public static final int MID_COVER = 2;
    public static final int MID_KIND = 3;
    public static final int HIGH_COVER = 4;
    public static final int HIGH_KIND = 5;
    public static final int WATER = 6;
    /** Tower top, 0-255 = 0-12.75 km (50 m a step). */
    public static final int TOWER = 7;

    /** What the storms stamp each step: the fronts' cloud and the thunderstorms' cells. */
    static final class Fields {
        final float[] ns;
        final float[] as;
        final float[] cs;
        final float[] ci;
        final float[] cbLine;
        final float[] post;
        final float[] cb;
        final float[] anvil;

        Fields(int n) {
            ns = new float[n];
            as = new float[n];
            cs = new float[n];
            ci = new float[n];
            cbLine = new float[n];
            post = new float[n];
            cb = new float[n];
            anvil = new float[n];
        }

        void reset() {
            for (float[] f : new float[][] {ns, as, cs, ci, cbLine, post, cb, anvil}) {
                Arrays.fill(f, 0);
            }
        }
    }

    private Clouds() {}

    /** How far ahead of a low (in its radii) its cloud reaches: the cirrus of a warm front. */
    static double reach(JsonObject c) {
        return GsonHelper.getAsDouble(c, "cirrus_to", 3.2) + 0.2;
    }

    /**
     * A low's cloud at a cell ({@code dx, dz} from its middle, {@code r} away): ahead of the warm front the shield
     * (nimbostratus near the front, altostratus, cirrostratus, cirrus far ahead), the comma head poleward of the middle,
     * the cold front's line of cumulonimbus, and the showery cold air behind it.
     */
    static void stampLow(Fields f, int c, Storm st, double dx, double dz, double r, double hemi, JsonObject cs) {
        double k = Math.min(1, st.depth / GsonHelper.getAsDouble(cs, "full_depth", 22));
        if (k <= 0.02) {
            return;
        }
        double along = (dx * st.mx + dz * st.mz) / r;
        double side = (dx * -st.mz + dz * st.mx) / r * hemi; // + toward the equator
        double a = Math.toDegrees(Math.atan2(side, along)); // 0 ahead, 90 equatorward, 180 behind
        double q = r / st.radius;
        double warmFront = 26.6;
        double coldFront = 118.8;
        if (a < warmFront && a > -110) {
            // distance ahead of the warm front line, in radii (the front runs out from the middle at warmFront)
            double ahead = q * Math.sin(Math.toRadians(warmFront - a));
            double nsTo = GsonHelper.getAsDouble(cs, "nimbostratus_to", 0.45);
            double asTo = GsonHelper.getAsDouble(cs, "altostratus_to", 1.2);
            double csTo = GsonHelper.getAsDouble(cs, "cirrostratus_to", 2.0);
            double ciTo = GsonHelper.getAsDouble(cs, "cirrus_to", 3.2);
            // the shield thins toward its poleward flank and far from the middle along the front
            double flank = 1 - smooth((-a - 40) / 70);
            double length = 1 - smooth((q - ciTo) / 0.8);
            double w = k * flank * length;
            max(f.ns, c, w * (1 - smooth((ahead - nsTo) / 0.15)));
            max(f.as, c, w * bump(ahead, 0.05, asTo, 0.25));
            max(f.cs, c, w * bump(ahead, asTo * 0.75, csTo, 0.3));
            max(f.ci, c, w * bump(ahead, csTo * 0.8, ciTo, 0.5));
        }
        // the comma head: wrapped cloud poleward of the middle
        if (a <= -40 && a > -150 && q < 1.3) {
            double w = k * (1 - smooth((q - 0.8) / 0.5));
            max(f.ns, c, w * 0.8);
            max(f.as, c, w);
        }
        // the cold front's line, and the clear cold air behind it with its showers
        double fromCold = Math.abs(a - coldFront);
        if (q < 1.6) {
            double line = Math.exp(-Math.pow(fromCold / GsonHelper.getAsDouble(cs, "cold_front_width", 11), 2))
                    * (1 - smooth((q - 1.2) / 0.4));
            max(f.cbLine, c, k * line);
        }
        if ((a > coldFront + 12 || a < -150) && q < 2.2) {
            max(f.post, c, k * (1 - smooth((q - 1.5) / 0.7)));
        }
    }

    /** A thunderstorm: its tower over its core, its anvil spread wider (downwind). */
    static void stampCell(Fields f, int c, Storm st, double r) {
        double k = st.strength();
        if (k <= 0.02) {
            return;
        }
        double q = r / (0.5 * st.radius);
        max(f.cb, c, k * Math.exp(-q * q));
        max(f.anvil, c, k * Math.max(0, 1 - r / (1.8 * st.radius)));
    }

    /**
     * The clouds of every cell, packed {@link #STRIDE} bytes a cell. {@code rh}: the air's relative humidity,
     * {@code noon}: 1 mid-afternoon, -1 before dawn; {@code hours}: game hours, for the patches' slow change.
     */
    static void classify(Terrain t, float[] vapour, float[] cloud, float[] rain, float[] lift, float[] temp,
            float[] baseU, float[] baseV, Fields f, double noon, double hours, long seed, WeatherSettings s,
            byte[] out) {
        JsonObject cs = s.clouds;
        double convHeat = s.convectionHeat;
        double cuFrom = GsonHelper.getAsDouble(cs, "cumulus_rh", 0.12);
        double cuWarm = GsonHelper.getAsDouble(cs, "cumulus_warm", 8);
        double cuMax = GsonHelper.getAsDouble(cs, "cumulus_cover", 0.5);
        double scFrom = GsonHelper.getAsDouble(cs, "stratocumulus_rh", 0.72);
        double stFrom = GsonHelper.getAsDouble(cs, "stratus_rh", 0.9);
        double stLift = GsonHelper.getAsDouble(cs, "stratus_still_lift", 0.02);
        double nsRain = GsonHelper.getAsDouble(cs, "nimbostratus_rain", 0.6);
        double cbRain = GsonHelper.getAsDouble(cs, "cumulonimbus_rain", 1.2);
        double cbInst = GsonHelper.getAsDouble(cs, "cumulonimbus_instability", 1.3);
        double acFrom = GsonHelper.getAsDouble(cs, "altocumulus_rh", 0.5);
        double acPatch = GsonHelper.getAsDouble(cs, "altocumulus_patch", 0.62);
        double jet = GsonHelper.getAsDouble(cs, "jet_cirrus_wind", 9);
        double patch = GsonHelper.getAsDouble(cs, "patch_km", 120) * 1000 / s.metresPerBlock;
        double change = GsonHelper.getAsDouble(cs, "patch_hours", 9);
        double waterFull = GsonHelper.getAsDouble(cs, "water_full", 0.6);
        int n = t.nx * t.nz;
        IntStream.range(0, n).parallel().forEach(c -> {
            double x = t.blockX(c % t.nx);
            double z = t.blockZ(c / t.nx);
            double rh = vapour[c] / Math.max(1e-6, WeatherSim.saturation(temp[c], t.height[c], s));
            double rr = rain[c];
            double w = lift[c];
            double land = 1 - t.water[c];
            double inst = (temp[c] - convHeat) / 6 + (rh - 0.6) * 4 + 0.5 * Math.max(0, noon);
            double nA = noise(seed, x / patch, z / patch, hours / change);
            double nB = noise(seed ^ 0x5DEECE66DL, x / (patch * 0.6), z / (patch * 0.6), hours / (change * 0.7));
            // --- low ---
            double cb = Math.max(f.cb[c], f.cbLine[c] * (rr > 0.2 ? 1 : 0.6));
            if (inst > cbInst && rr > cbRain) {
                cb = Math.max(cb, smooth((inst - cbInst) / 1.0) * smooth(rr / (2 * cbRain)));
            }
            double ns = Math.max(f.ns[c], rr > nsRain && w > 0 && inst < cbInst ? smooth((rr - nsRain) / nsRain) : 0);
            double st = smooth((rh - stFrom) / 0.07) * (Math.abs(w) < stLift ? 1 : 0.4)
                    * (0.6 + 0.4 * Math.max(t.water[c], Math.max(0, -noon)));
            double cu = 0;
            if (land > 0.3 && noon > 0) { // the day's warmth lifting bubbles over land: fair-weather cumulus
                double warm = Math.clamp((temp[c] - cuWarm) / 18, 0, 1);
                // bubbles rise wherever the ground warms; drier air lifts their bases higher but still makes them, save
                // in deserts (the climate's humidity)
                cu = Math.min(cuMax, (0.25 + 0.75 * warm) * smooth((rh - cuFrom) / 0.2) * noon * land
                        * (0.35 + 0.65 * t.humidity[c]) * (0.6 + 0.4 * nA) + Math.max(0, inst) * 0.25);
            }
            cu = Math.max(cu, f.post[c] * 0.7 * (0.5 + 0.5 * nA)); // showers in the cold air behind a front
            double sc = smooth((rh - scFrom) / 0.15) * (0.55 + 0.45 * nA) * (1 - 0.6 * st);
            int lowKind = NONE;
            double lowCover = 0;
            double[] scores = {0, cu, sc, st, ns, cb};
            double[] weight = {0, 1, 0.9, 1, 1.4, 2};
            double best = 0.05;
            for (int k = 1; k < scores.length; k++) {
                if (scores[k] * weight[k] > best) {
                    best = scores[k] * weight[k];
                    lowKind = k;
                    lowCover = scores[k];
                }
            }
            if (lowKind == NIMBOSTRATUS || lowKind == CUMULONIMBUS) {
                lowCover = Math.max(lowCover, 0.85);
            }
            // --- mid ---
            double as = Math.max(f.as[c], ns > 0.5 ? 0.8 * ns : 0);
            double ac = smooth((nB - acPatch) / 0.2) * smooth((rh - acFrom) / 0.25) * 0.7;
            if (noon < 0 && inst > 0.3) { // castellanus on a sultry morning: storms later
                ac = Math.max(ac, 0.5 * smooth(inst - 0.3));
            }
            int midKind = as >= ac ? ALTOSTRATUS : ALTOCUMULUS;
            double midCover = Math.max(as, ac);
            if (midCover < 0.05) {
                midKind = NONE;
                midCover = 0;
            }
            // --- high ---
            double speed = Math.hypot(baseU[c], baseV[c]);
            double jetCi = smooth((speed - jet) / jet) * smooth((nA - 0.5) / 0.25) * 0.45;
            double ci = Math.max(Math.max(f.ci[c], f.anvil[c]), jetCi);
            double cirroCs = f.cs[c];
            double cc = smooth((nB - 0.8) / 0.1) * 0.5 * smooth((rh - 0.5) / 0.3);
            int highKind = NONE;
            double highCover = 0;
            if (cirroCs >= ci && cirroCs >= cc && cirroCs > 0.05) {
                highKind = CIRROSTRATUS;
                highCover = cirroCs;
            } else if (ci >= cc && ci > 0.05) {
                highKind = CIRRUS;
                highCover = ci;
            } else if (cc > 0.05) {
                highKind = CIRROCUMULUS;
                highCover = cc;
            }
            // --- the water (how dark from below) and the towers ---
            double water = Math.clamp((cloud[c] / waterFull) + rr / 4 + 0.35 * ns + 0.5 * cb, 0, 1);
            double towerKm = switch (lowKind) {
                case CUMULUS -> 0.9 + Math.clamp(inst, 0, 2.5) * 1.8; // humilis to congestus
                case CUMULONIMBUS -> 8 + 4 * Math.min(1, cb);
                case NIMBOSTRATUS -> 3.5;
                case STRATOCUMULUS -> 1.4;
                case STRATUS -> 0.8;
                default -> 0;
            };
            int o = c * STRIDE;
            out[o + LOW_COVER] = b(lowCover);
            out[o + LOW_KIND] = (byte) lowKind;
            out[o + MID_COVER] = b(midCover);
            out[o + MID_KIND] = (byte) midKind;
            out[o + HIGH_COVER] = b(highCover);
            out[o + HIGH_KIND] = (byte) highKind;
            out[o + WATER] = b(water);
            out[o + TOWER] = (byte) Math.clamp(Math.round(towerKm * 20), 0, 255);
        });
    }

    /** A byte 0-255 for 0-1. */
    static byte b(double v) {
        return (byte) Math.clamp(Math.round(v * 255), 0, 255);
    }

    /** 0-1 from a cloud byte. */
    public static float f(byte v) {
        return (v & 0xFF) / 255f;
    }

    private static void max(float[] a, int c, double v) {
        if (v > a[c]) {
            a[c] = (float) v;
        }
    }

    /** 1 between from and to, easing out over {@code edge} either side. */
    static double bump(double v, double from, double to, double edge) {
        return smooth((v - from + edge) / edge) * (1 - smooth((v - to) / edge));
    }

    static double smooth(double v) {
        double x = Math.clamp(v, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** Value noise in three dimensions, 0-1, smooth; the same for the same seed. */
    static double noise(long seed, double x, double y, double z) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int z0 = (int) Math.floor(z);
        double fx = x - x0;
        double fy = y - y0;
        double fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        double v = 0;
        for (int k = 0; k < 8; k++) {
            int dx = k & 1;
            int dy = (k >> 1) & 1;
            int dz = (k >> 2) & 1;
            double wgt = (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
            v += wgt * hash(seed, x0 + dx, y0 + dy, z0 + dz);
        }
        return v;
    }

    private static double hash(long seed, int x, int y, int z) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L);
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 29)) * 0x94D049BB133111EBL;
        h ^= h >>> 32;
        return (h >>> 11) * 0x1.0p-53;
    }
}
