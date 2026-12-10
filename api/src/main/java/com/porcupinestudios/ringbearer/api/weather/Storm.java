package com.porcupinestudios.ringbearer.api.weather;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One weather system of the model (docs/plans/weather.md, steps 6-7), in block coordinates.
 * <ul>
 * <li>A <b>cyclone</b> ({@code kind} 0): a low of {@code depth} hPa and {@code radius} blocks, its winds turning
 * counter-clockwise round it, broad rising air in its middle, a narrow cold front trailing south-west behind it
 * (a squall line, thunder in deep lows) and a broad warm front ahead. It drifts with the mid-level wind and a little
 * poleward, deepens over warm sea and fills over land and mountains.</li>
 * <li>A <b>thunderstorm</b> ({@code kind} 1): a small cell grown from a hot, humid afternoon; {@code depth} is its
 * strength 0-1 over a life of {@code life} game hours, drifting with the wind. Over dry land it rains little and
 * blows out dust.</li>
 * </ul>
 */
public final class Storm {
    public static final int CYCLONE = 0;
    public static final int THUNDERSTORM = 1;

    public static final Codec<Storm> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("kind").forGetter(s -> s.kind),
            Codec.DOUBLE.fieldOf("x").forGetter(s -> s.x),
            Codec.DOUBLE.fieldOf("z").forGetter(s -> s.z),
            Codec.DOUBLE.fieldOf("radius").forGetter(s -> s.radius),
            Codec.DOUBLE.fieldOf("depth").forGetter(s -> s.depth),
            Codec.DOUBLE.fieldOf("age").forGetter(s -> s.age),
            Codec.DOUBLE.optionalFieldOf("life", 0.0).forGetter(s -> s.life),
            Codec.DOUBLE.optionalFieldOf("move_x", 1.0).forGetter(s -> s.mx),
            Codec.DOUBLE.optionalFieldOf("move_z", 0.0).forGetter(s -> s.mz),
            Codec.INT.optionalFieldOf("id", 0).forGetter(s -> s.id)).apply(i, Storm::new));

    public final int kind;
    public double x;
    public double z;
    public double radius;
    /** A cyclone's pressure deficit (hPa), or a thunderstorm's peak strength (0-1). */
    public double depth;
    /** Game hours since it formed. */
    public double age;
    /** A thunderstorm's life in game hours. */
    public double life;
    /** The direction it moves in (unit), for its fronts. */
    public double mx;
    public double mz;
    public int id;

    public Storm(int kind, double x, double z, double radius, double depth, double age, double life, double mx,
            double mz, int id) {
        this.kind = kind;
        this.x = x;
        this.z = z;
        this.radius = radius;
        this.depth = depth;
        this.age = age;
        this.life = life;
        this.mx = mx;
        this.mz = mz;
        this.id = id;
    }

    public Storm copy() {
        return new Storm(kind, x, z, radius, depth, age, life, mx, mz, id);
    }

    /** A thunderstorm's strength now (0-1): it builds fast and dies away. */
    public double strength() {
        if (kind == CYCLONE) {
            return Math.min(1, depth / 25);
        }
        double t = life <= 0 ? 1 : age / life;
        return t >= 1 ? 0 : depth * Math.sin(Math.PI * Math.pow(t, 0.6));
    }

    /** The strongest wind round a cyclone (m/s): the gradient wind of its depth. */
    public double maxWind() {
        return kind == CYCLONE ? 3.6 * Math.sqrt(Math.max(0, depth)) : 14 * strength();
    }

    /**
     * Distance (blocks) from a point to the cold front, and how far along it (0-1.6 radii, as {@code out[1]}); the
     * front trails south-west of a low moving east, bowing forward. {@code out} gets {distance, along}.
     */
    public void coldFront(double px, double pz, double[] out) {
        double perpX = -mz;
        double perpZ = mx;
        double dx = -0.55 * mx + perpX;
        double dz = -0.55 * mz + perpZ;
        double len = Math.hypot(dx, dz);
        dx /= len;
        dz /= len;
        nearest(px, pz, dx, dz, 1.6, 0.25, out);
    }

    /** As {@link #coldFront} for the warm front, ahead and to the right of the low. */
    public void warmFront(double px, double pz, double[] out) {
        double perpX = -mz;
        double perpZ = mx;
        double dx = mx + 0.5 * perpX;
        double dz = mz + 0.5 * perpZ;
        double len = Math.hypot(dx, dz);
        dx /= len;
        dz /= len;
        nearest(px, pz, dx, dz, 1.0, -0.15, out);
    }

    /**
     * {@code n} points along the cold ({@code cold}) or warm front, as {x, z, along} (blocks, radii): what the client
     * draws as a line of storm cells.
     */
    public double[][] frontPoints(boolean cold, int n) {
        double perpX = -mz;
        double perpZ = mx;
        double dx = cold ? -0.55 * mx + perpX : mx + 0.5 * perpX;
        double dz = cold ? -0.55 * mz + perpZ : mz + 0.5 * perpZ;
        double len = Math.hypot(dx, dz);
        dx /= len;
        dz /= len;
        double length = cold ? 1.4 : 1.0;
        double bow = cold ? 0.25 : -0.15;
        double[][] out = new double[n][];
        for (int k = 0; k < n; k++) {
            double s = cold ? 0.2 + (length - 0.2) * k / Math.max(1, n - 1) : 0.2 + (length - 0.2) * k / Math.max(1, n - 1);
            out[k] = new double[] { x + (dx * s + mx * bow * s * s) * radius, z + (dz * s + mz * bow * s * s) * radius, s };
        }
        return out;
    }

    private void nearest(double px, double pz, double dx, double dz, double length, double bow, double[] out) {
        double best = Double.MAX_VALUE;
        double along = 0;
        double ax = x;
        double az = z;
        for (int k = 1; k <= 10; k++) {
            double s = length * k / 10;
            double bx = x + (dx * s + mx * bow * s * s) * radius;
            double bz = z + (dz * s + mz * bow * s * s) * radius;
            // distance to the segment a-b
            double ex = bx - ax;
            double ez = bz - az;
            double t = Math.clamp(((px - ax) * ex + (pz - az) * ez) / (ex * ex + ez * ez + 1e-9), 0, 1);
            double d = Math.hypot(px - ax - ex * t, pz - az - ez * t);
            if (d < best) {
                best = d;
                along = length * (k - 1 + t) / 10;
            }
            ax = bx;
            az = bz;
        }
        out[0] = best;
        out[1] = along;
    }

    /**
     * How fast air rises (m/s) at a point because of this system: a cyclone's broad ascent and its fronts, a
     * thunderstorm's updraught.
     */
    public double lift(double px, double pz, WeatherSettings s, double[] scratch) {
        double r = Math.hypot(px - x, pz - z);
        if (kind == THUNDERSTORM) {
            double q = r / (0.4 * radius); // a cell rains over ~13 km; its anvil spreads wider (client/SkyStorms)
            return q > 3 ? 0 : s.convectionLift * strength() * Math.exp(-q * q);
        }
        if (r > 2.4 * radius) {
            return 0;
        }
        double k = Math.min(1.5, depth / 20);
        double q = r / radius;
        double w = s.stormLift * k * Math.exp(-q * q);
        coldFront(px, pz, scratch);
        double cf = scratch[0] / (0.12 * radius);
        double fade = scratch[1] < 0.15 ? scratch[1] / 0.15 : scratch[1] > 1.2 ? Math.max(0, (1.6 - scratch[1]) / 0.4) : 1;
        w += s.frontLift * k * Math.exp(-cf * cf) * fade;
        warmFront(px, pz, scratch);
        double wf = scratch[0] / (0.35 * radius);
        w += 0.35 * s.frontLift * k * Math.exp(-wf * wf) * Math.min(1, scratch[1] / 0.2);
        return w;
    }

    /** Thunder at a point (0-1): in a thunderstorm's core, on the cold front of a deep low. */
    public double thunder(double px, double pz, double[] scratch) {
        double r = Math.hypot(px - x, pz - z);
        if (kind == THUNDERSTORM) {
            return r < 0.8 * radius && strength() > 0.35 ? strength() : 0;
        }
        if (depth < 15 || r > 2 * radius) {
            return 0;
        }
        coldFront(px, pz, scratch);
        return scratch[0] < 0.1 * radius && scratch[1] > 0.2 && scratch[1] < 1.3 ? Math.min(1, (depth - 12) / 15) : 0;
    }
}
