package com.porcupinestudios.ringbearer.api.provider;

/**
 * The wind at a place, for anything that sails, turns or blows (sails, windmills, kites, smoke, arrows): read it with
 * {@link Providers#wind}. Real units: m/s at the usual 10 m over the ground, eastward ({@code +x}) and southward
 * ({@code +z}); {@code gustiness} 0 (steady) to 1 (squally). In Middle-earth it comes from the LOTR port's weather
 * model (storms passing, air channelled round mountains); elsewhere from a gentle default that strengthens in rain
 * and thunder.
 *
 * @param east m/s toward +x
 * @param south m/s toward +z
 * @param gustiness 0-1
 * @param roughness the ground's roughness length in metres (0.0002 open water, 0.03 grass, 0.5-1 forest and towns)
 */
public record Wind(double east, double south, double gustiness, double roughness) {
    public static final Wind CALM = new Wind(0, 0, 0, 0.03);

    /** Speed, m/s. */
    public double speed() {
        return Math.hypot(east, south);
    }

    /** The compass bearing it blows from, degrees (0 north, 90 east, 180 south, 270 west). */
    public double fromDegrees() {
        return (Math.toDegrees(Math.atan2(-east, south)) + 360) % 360;
    }

    /**
     * The wind {@code metres} over the ground (one block is one metre up): the logarithmic profile of the surface
     * layer, so a tall mast catches more wind than a low sail and the wind dies near the ground. Clamped to 0.5 m and
     * 300 m.
     */
    public Wind atHeight(double metres) {
        double z0 = Math.max(1e-4, roughness);
        double z = Math.clamp(metres, 0.5, 300);
        double k = Math.max(0, Math.log(z / z0) / Math.log(10 / z0));
        return new Wind(east * k, south * k, gustiness, roughness);
    }

    /**
     * A gust multiplier for this moment and place (about 1 - gustiness to 1 + gustiness), smooth over a few seconds
     * and different a few dozen blocks apart, so neighbouring sails don't twitch in step. {@code gameTime} in ticks.
     */
    public double gust(long gameTime, double x, double z) {
        if (gustiness <= 0) {
            return 1;
        }
        double t = gameTime / 20.0;
        double a = Math.sin(t * 0.9 + x * 0.031) * Math.sin(t * 0.37 + z * 0.027 + 1.3);
        double b = Math.sin(t * 2.3 + (x + z) * 0.05);
        return 1 + gustiness * (0.75 * a + 0.25 * b);
    }

    /** Wind speed in blocks a tick at a real time scale (20 ticks a second, a block a metre), for physics. */
    public double blocksPerTick() {
        return speed() / 20;
    }
}
