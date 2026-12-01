package com.porcupinestudios.lotrport.weather;

/**
 * The weather at one place, read from the model's {@link WeatherSim.Snapshot} (docs/plans/weather.md, "What players
 * get"): the grid is 1 km, so the rain is broken up by a noise field moving with the wind (squall edges, showers
 * passing), and the temperature follows the lapse rate to the height asked for.
 *
 * @param rain mm/h falling (0 under a clear sky)
 * @param thunder 0-1
 * @param windU wind toward east, m/s
 * @param windV wind toward south, m/s
 * @param cloud 0-1
 * @param temperature degrees C
 * @param dust 0-1, lifted dust
 * @param ash 0-1+, Orodruin's ash in the air
 * @param fog 0-1, radiation or sea fog
 */
public record LocalWeather(float rain, float thunder, float windU, float windV, float cloud, float temperature,
        float dust, float ash, float fog) {
    public static final LocalWeather CLEAR = new LocalWeather(0, 0, 0, 0, 0, 15, 0, 0, 0);

    /** How strong the rain looks, 0-1 (vanilla's rain level). */
    public float rainLevel(WeatherSettings s) {
        return (float) Math.clamp((rain - s.rainThreshold) / (s.rainFull - s.rainThreshold) + (rain > s.rainThreshold ? 0.2 : 0), 0, 1);
    }

    public boolean raining(WeatherSettings s) {
        return rain > s.rainThreshold;
    }

    /** The model's temperature (C) at a block: the cell's, carried to this height by the lapse rate. */
    public static double temperature(WeatherSim.Snapshot snap, double x, double y, double z, double seaLevel) {
        WeatherSettings s = WeatherSettings.get();
        Terrain t = snap.t();
        double ground = t.sample(t.height, x, z);
        double here = Math.max(0, y - seaLevel) * s.verticalScale;
        return t.sample(snap.temp(), x, z) - s.lapse * (here - ground) / 1000;
    }

    public static LocalWeather at(WeatherSim.Snapshot snap, double x, double y, double z, double seaLevel, long now) {
        if (snap == null) {
            return CLEAR;
        }
        WeatherSettings s = WeatherSettings.get();
        Terrain t = snap.t();
        float u = t.sample(snap.u(), x, z);
        float v = t.sample(snap.v(), x, z);
        float r = t.sample(snap.rain(), x, z);
        // showers: a noise field drifting with the wind, so rain comes in bands and cells and has edges
        double n = flow(x, z, u, v, now, s);
        float rain = (float) Math.max(0, r * (1 + s.detailStrength * (2 * n - 1) * 1.4));
        float thunder = 0;
        double[] scratch = new double[2];
        for (Storm st : snap.storms()) {
            thunder = Math.max(thunder, (float) st.thunder(x, z, scratch));
        }
        if (thunder > 0) {
            rain = Math.max(rain, 6 * thunder);
        }
        float cloud = Math.clamp(t.sample(snap.cloud(), x, z) / 0.6f + rain / 3, 0, 1);
        double ground = t.sample(t.height, x, z);
        double here = Math.max(0, y - seaLevel) * s.verticalScale;
        float temp = (float) (t.sample(snap.temp(), x, z) - s.lapse * (here - ground) / 1000);
        float dust = t.sample(snap.dust(), x, z);
        float ash = t.sample(snap.ash(), x, z);
        // fog lies low: it thins above the valley floor (the cell's ground) over ~60 blocks
        float fog = t.sample(snap.fog(), x, z) * (float) Math.clamp(1 - (here - ground) / (60 * s.verticalScale), 0, 1);
        return new LocalWeather(rain, thunder, u, v, cloud, temp, dust, ash, fog);
    }

    /** Only whether it rains here (mm/h over the threshold), for the per-entity, per-tick checks: no storms walked. */
    public static boolean raining(WeatherSim.Snapshot snap, double x, double z, long now) {
        if (snap == null) {
            return false;
        }
        WeatherSettings s = WeatherSettings.get();
        Terrain t = snap.t();
        float r = t.sample(snap.rain(), x, z);
        if (r <= s.rainThreshold / (1 + s.detailStrength * 1.4)) {
            return false;
        }
        float u = t.sample(snap.u(), x, z);
        float v = t.sample(snap.v(), x, z);
        double n = flow(x, z, u, v, now, s);
        return r * (1 + s.detailStrength * (2 * n - 1) * 1.4) > s.rainThreshold;
    }

    /** Ticks a layer of the shower noise drifts before it fades and a fresh one takes over. */
    private static final long CYCLE = 12000;

    /**
     * Shower noise carried by the local wind: two layers on staggered cycles, each drifting for one cycle and faded
     * in and out, so the pattern moves with the wind without ever shearing apart where winds differ.
     */
    static double flow(double x, double z, double u, double v, long ticks, WeatherSettings s) {
        double total = 0;
        for (int layer = 0; layer < 2; layer++) {
            long t = ticks + layer * CYCLE / 2;
            long cycle = Math.floorDiv(t, CYCLE);
            double phase = (double) Math.floorMod(t, CYCLE) / CYCLE;
            double weight = 1 - Math.abs(2 * phase - 1);
            double drift = s.blocksPerTick(1) * phase * CYCLE;
            double ox = cycle * 31.7 + layer * 5.3;
            double px = (x - u * drift) / s.detailScale + ox;
            double pz = (z - v * drift) / s.detailScale - ox;
            double n = 0.65 * noise(px, pz) + 0.35 * noise(px * 3.2 + 17.3, pz * 3.2);
            total += weight * n;
        }
        return total; // the two weights sum to 1
    }

    /** Smooth value noise 0-1. */
    public static double noise(double x, double z) {
        int xi = (int) Math.floor(x);
        int zi = (int) Math.floor(z);
        double tx = x - xi;
        double tz = z - zi;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = hash(xi, zi) + (hash(xi + 1, zi) - hash(xi, zi)) * tx;
        double b = hash(xi, zi + 1) + (hash(xi + 1, zi + 1) - hash(xi, zi + 1)) * tx;
        return a + (b - a) * tz;
    }

    private static double hash(int x, int z) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
