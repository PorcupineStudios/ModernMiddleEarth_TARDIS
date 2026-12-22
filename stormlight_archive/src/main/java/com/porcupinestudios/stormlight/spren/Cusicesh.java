package com.porcupinestudios.stormlight.spren;

import com.google.gson.JsonObject;

/**
 * Cusicesh, the great spren of Kasitor's bay (docs/plans/roshar-regions/iri.md). Canon (TWoK Interlude 5; Coppermind
 * via search, paraphrased): it rises out of the bay at the same time every morning, so the city sets its clocks by it,
 * while crowds watch from a platform by the docks. It's a towering translucent column of water, deep blue at the core
 * and paler at the skin, with four long arms whose hands come to rest on the water. Its face looks east, toward the
 * Origin, and flickers through one human face after another; after a while it sinks back into the bay.
 * This class holds only the numbers and the timing, so the server side can test them; client/CusiceshFx draws it.
 * Numbers in {@code assets/stormlight_archive/spren/cusicesh.json}.
 */
public final class Cusicesh {
    private Cusicesh() {
    }

    /**
     * Where and when it rises, and its size. riseTime: the day time it starts to rise (0 is sunrise); showTicks: how
     * long it stays up, the first and last riseTicks of that spent rising and sinking.
     */
    public record Settings(int x, int z, int riseTime, int showTicks, int riseTicks, double height, double radius,
                           double armReach, double viewRange, int bodyPerTick, int armPerTick, float faceSize, int faceTicks) {
        public static final Settings DEFAULT = new Settings(-55080, -11740, 1767, 600, 100, 52, 7.5, 15, 512, 110, 14, 9, 4);

        public static Settings of(JsonObject j) {
            Settings d = DEFAULT;
            return new Settings(i(j, "x", d.x), i(j, "z", d.z), i(j, "rise_time", d.riseTime), i(j, "show_ticks", d.showTicks),
                    Math.max(1, i(j, "rise_ticks", d.riseTicks)), f(j, "height", d.height), f(j, "radius", d.radius),
                    f(j, "arm_reach", d.armReach), f(j, "view_range", d.viewRange), i(j, "body_per_tick", d.bodyPerTick),
                    i(j, "arm_per_tick", d.armPerTick), (float) f(j, "face_size", d.faceSize), Math.max(1, i(j, "face_ticks", d.faceTicks)));
        }

        private static int i(JsonObject j, String k, int d) {
            return j.has(k) ? j.get(k).getAsInt() : d;
        }

        private static double f(JsonObject j, String k, double d) {
            return j.has(k) ? j.get(k).getAsDouble() : d;
        }
    }

    /** How far risen it is at this day time: 0 under the water, 1 fully up. */
    public static double risen(Settings s, long dayTime) {
        long t = Math.floorMod(dayTime, 24000L) - s.riseTime();
        if (t < 0 || t > s.showTicks()) {
            return 0;
        }
        return Math.max(0, Math.min(1, Math.min(t / (double) s.riseTicks(), (s.showTicks() - t) / (double) s.riseTicks())));
    }

    /**
     * A point on one of its four arms (arm 0..3, along it s 0..1) for a body of height h, relative to its foot on the
     * water: each arm leaves the body at half its height, arches out and comes down so the hand rests on the water.
     */
    public static double[] arm(Settings s, int arm, double along, double h) {
        double ang = Math.PI / 4 + arm * Math.PI / 2;
        double out = s.radius() * 0.8 + s.armReach() * along;
        double y = h * 0.55 * (1 - along) + Math.sin(Math.PI * along) * h * 0.18;
        return new double[] {Math.cos(ang) * out, y, Math.sin(ang) * out};
    }
}
