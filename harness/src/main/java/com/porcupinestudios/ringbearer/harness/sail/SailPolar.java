package com.porcupinestudios.ringbearer.harness.sail;

import java.util.List;

/**
 * The sail's polar and trim, pure maths (JUnit {@code SailPolarTest}): faked from how sails behave rather than
 * worked out from flow, so it costs a table lookup. Angles in degrees: 0 the apparent wind from dead ahead, 180 from
 * dead astern.
 */
public final class SailPolar {
    private SailPolar() {}

    /** A [angle, value] table read at {@code deg}, eased (smoothstep) between points, flat past the ends. */
    public static double table(List<List<Double>> points, double deg) {
        if (points.isEmpty()) {
            return 0;
        }
        if (deg <= points.get(0).get(0)) {
            return points.get(0).get(1);
        }
        for (int k = 1; k < points.size(); k++) {
            double a0 = points.get(k - 1).get(0);
            double a1 = points.get(k).get(0);
            if (deg <= a1) {
                double t = (deg - a0) / Math.max(1e-6, a1 - a0);
                t = t * t * (3 - 2 * t);
                return points.get(k - 1).get(1) + (points.get(k).get(1) - points.get(k - 1).get(1)) * t;
            }
        }
        return points.get(points.size() - 1).get(1);
    }

    /**
     * Where the apparent wind comes from relative to the heading: {angle 0-180, side} where side is +1 when it comes
     * over the starboard side (the right, looking ahead), -1 port. {@code hx, hz}: the heading (level, unit);
     * {@code ax, az}: the apparent wind, the way it blows.
     */
    public static double[] angle(double hx, double hz, double ax, double az) {
        double fx = -ax;
        double fz = -az; // where it comes from
        double len = Math.hypot(fx, fz);
        if (len < 1e-6) {
            return new double[] {0, 1};
        }
        fx /= len;
        fz /= len;
        double cos = Math.clamp(hx * fx + hz * fz, -1, 1);
        // starboard of a heading (hx, hz) in Minecraft's x-east, z-south frame is (-hz, hx)
        double side = (-hz * fx + hx * fz) >= 0 ? 1 : -1;
        return new double[] {Math.toDegrees(Math.acos(cos)), side};
    }

    /**
     * The sail's trim off the centreline (degrees, to leeward): eased out as the wind goes aft, as a crew sheets out:
     * close in close-hauled, square across on a run; luffing (pointing into the wind) in the no-go zone.
     */
    public static double trim(SailRig rig, double deg) {
        if (deg < rig.noGo()) {
            return deg; // weathercocked: the sail lies along the wind, flapping
        }
        double t = (deg - rig.noGo()) / Math.max(1, 180 - rig.noGo());
        return 12 + (rig.maxTrim() - 12) * Math.min(1, t * 1.15);
    }

    /** Whether the wind going from one side to the other at this angle is a jibe (over the stern) rather than a tack. */
    public static boolean jibe(double deg) {
        return deg > 90;
    }
}
