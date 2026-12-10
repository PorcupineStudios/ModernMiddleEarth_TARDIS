package com.porcupinestudios.ringbearer.api.weather;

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
 * @param blizzard 0-1: snow driven by a strong wind, or snow blown off the ground in deep cold
 */
public record LocalWeather(float rain, float thunder, float windU, float windV, float cloud, float temperature,
        float dust, float ash, float fog, float blizzard) {
    public static final LocalWeather CLEAR = new LocalWeather(0, 0, 0, 0, 0, 15, 0, 0, 0, 0);

    /**
     * Whether precipitation at a temperature (C) and rate (mm/h) falls as snow. By default below 0.5 C, or up to 2.5 C
     * while light (under 1 mm/h); the LOTR port sets its seasons' rule ({@code season/Seasons.snows}).
     */
    public static volatile java.util.function.BiPredicate<Double, Double> snows =
            (t, rate) -> t < 0.5 || t < 2.5 && rate < 1.0;

    /**
     * How much of a blizzard: falling snow ({@link #snows}) or, below {@code blowing_snow_below}, snow lifted
     * off the ground, driven by wind from {@code blizzard_wind} to full at {@code blizzard_full} m/s; times
     * {@code boost} (the Misty Mountains', Forodwaith's: {@code blizzard_boost}). Pure, for tests.
     */
    public static float blizzard(double temp, double rain, double speed, double boost, WeatherSettings s) {
        double windK = Math.clamp((speed * Math.sqrt(boost) - s.blizzardWind) / (s.blizzardFull - s.blizzardWind), 0, 1);
        windK = windK * windK * (3 - 2 * windK);
        double falling = rain > 0.05 && snows.test(temp, rain)
                ? Math.min(1, 0.45 + rain / 2) : 0;
        double blowing = temp < s.blowingBelow ? Math.min(0.7, (s.blowingBelow - temp) / 10 + 0.3) : 0;
        return (float) Math.clamp(windK * Math.max(falling, blowing) * boost, 0, 1);
    }

    /** How strong the rain looks, 0-1 (vanilla's rain level). */
    public float rainLevel(WeatherSettings s) {
        return (float) Math.clamp((rain - s.rainThreshold) / (s.rainFull - s.rainThreshold) + (rain > s.rainThreshold ? 0.2 : 0), 0, 1);
    }

    public boolean raining(WeatherSettings s) {
        return rain > s.rainThreshold;
    }

    /** The model's temperature (C) at a block: the cell's, carried to this height by the lapse rate. */
    public static double temperature(WeatherSim.Snapshot snap, double x, double y, double z, double seaLevel) {
        Terrain t = snap.t();
        WeatherSettings s = t.settings();
        double ground = t.sample(t.height, x, z);
        double here = Math.max(0, y - seaLevel) * s.verticalScale;
        return t.sample(snap.temp(), x, z) - s.lapse * (here - ground) / 1000;
    }

    public static LocalWeather at(WeatherSim.Snapshot snap, double x, double y, double z, double seaLevel, long now) {
        return at(snap, x, y, z, seaLevel, now, 1);
    }

    /** The weather here; {@code boost} raises blizzards (the land's {@code blizzard_boost}). */
    public static LocalWeather at(WeatherSim.Snapshot snap, double x, double y, double z, double seaLevel, long now,
            double boost) {
        if (snap == null) {
            return CLEAR;
        }
        Terrain t = snap.t();
        WeatherSettings s = t.settings();
        // the wind near the ground: the model's, turned and scaled by the ridges, passes and hollows here
        // high up, the air is the free flow over the ranges, not the blocked air of the valleys: a summit stands in it
        double above = Math.max(0, y - seaLevel) * s.verticalScale;
        double free = Math.clamp((above - s.freeWindFrom) / Math.max(1, s.freeWindFull - s.freeWindFrom), 0, 1);
        free = free * free * (3 - 2 * free);
        double fu = snap.freeU() == null ? 0 : t.sample(snap.freeU(), x, z) * s.freeWindGain;
        double fv = snap.freeV() == null ? 0 : t.sample(snap.freeV(), x, z) * s.freeWindGain;
        double bu = t.sample(snap.u(), x, z) + (fu - t.sample(snap.u(), x, z)) * free;
        double bv = t.sample(snap.v(), x, z) + (fv - t.sample(snap.v(), x, z)) * free;
        double[] near = TerrainWind.apply(TerrainWind.ground(t, x, z), bu, bv, s);
        float u = (float) near[0];
        float v = (float) near[1];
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
        float blizzard = blizzard(temp, rain, Math.hypot(u, v), boost, s);
        return new LocalWeather(rain, thunder, u, v, cloud, temp, dust, ash, fog, blizzard);
    }

    /** Only whether it rains here (mm/h over the threshold), for the per-entity, per-tick checks: no storms walked. */
    public static boolean raining(WeatherSim.Snapshot snap, double x, double z, long now) {
        if (snap == null) {
            return false;
        }
        Terrain t = snap.t();
        WeatherSettings s = t.settings();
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
