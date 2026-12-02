package com.porcupinestudios.lotrport.weather;

import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The wind close to the ground, from the heights the mountains are generated with ({@code MiddleEarthMap}): the
 * model's 2 km cells see the ranges but not their ridges, passes and valleys. For each 32-block patch the ground round
 * it (two rings of eight points, {@code local_wind_near} and {@code local_wind_far} blocks out) gives
 * <ul>
 * <li>its <b>exposure</b>: how far it stands above the ground round it. Wind speeds up over a crest by about 2H/L
 * (H the crest's height over its surroundings, L the distance to them; the hill speed-up of boundary-layer
 * meteorology), and drops in hollows;</li>
 * <li>a <b>gap</b>: walls on both sides of an axis (a pass, a gorge, a valley). Wind along the gap is funnelled and
 * strengthened (a wind tunnel: the same air through a narrower way), wind across it is mostly blocked, and what
 * gets in is turned along the gap.</li>
 * </ul>
 * Static, so it is worked out once per patch and kept ({@code MAX} patches). Numbers in the weather settings
 * ({@code crest_speedup}, {@code channel_speedup}, {@code channel_wall_m}, {@code shelter}).
 */
public final class TerrainWind {
    /** The ground round a patch: exposure (m above its surroundings), the gap's axis (unit) and its walls (m, 0 none). */
    public record Ground(double exposure, double axisX, double axisZ, double walls) {
        public static final Ground FLAT = new Ground(0, 1, 0, 0);
    }

    private static final int MAX = 60000;
    private static final ConcurrentHashMap<Long, Ground> CACHE = new ConcurrentHashMap<>();

    private TerrainWind() {}

    /** The ground round a block position (cached per 32-block patch). */
    public static Ground ground(double x, double z) {
        int px = (int) Math.floor(x) >> 5;
        int pz = (int) Math.floor(z) >> 5;
        long key = (long) px << 32 | (pz & 0xFFFFFFFFL);
        Ground g = CACHE.get(key);
        if (g == null) {
            if (CACHE.size() > MAX) {
                CACHE.clear();
            }
            g = measure((px << 5) + 16, (pz << 5) + 16);
            CACHE.put(key, g);
        }
        return g;
    }

    private static Ground measure(int x, int z) {
        MiddleEarthMap map = MiddleEarthMap.get();
        if (map == null) {
            return Ground.FLAT;
        }
        WeatherSettings s = WeatherSettings.get();
        double vs = s.verticalScale;
        double h0 = map.mapHeightAt(x, z);
        int near = (int) s.localWindNear;
        int far = (int) s.localWindFar;
        double[] hn = new double[8];
        double[] hf = new double[8];
        double sum = 0;
        for (int d = 0; d < 8; d++) {
            double a = d * Math.PI / 4;
            hn[d] = map.mapHeightAt(x + (int) Math.round(Math.cos(a) * near), z + (int) Math.round(Math.sin(a) * near));
            hf[d] = map.mapHeightAt(x + (int) Math.round(Math.cos(a) * far), z + (int) Math.round(Math.sin(a) * far));
            sum += hn[d] + hf[d];
        }
        double exposure = (h0 - sum / 16) * vs;
        // the gap: the pair of opposite directions whose lower wall stands highest; the gap runs square to it
        double bestWall = 0;
        int bestPair = 0;
        for (int d = 0; d < 4; d++) {
            double wall = Math.min(Math.max(hn[d], hf[d]), Math.max(hn[d + 4], hf[d + 4])) - h0;
            if (wall > bestWall) {
                bestWall = wall;
                bestPair = d;
            }
        }
        double a = bestPair * Math.PI / 4 + Math.PI / 2; // along the gap
        return new Ground(exposure, Math.cos(a), Math.sin(a), Math.max(0, bestWall * vs));
    }

    /**
     * The wind near the ground at a patch from the free wind over it ({@code u, v} m/s east and south): sped up on
     * crests, slowed in hollows, funnelled along gaps and blocked across them. Pure, for tests.
     */
    public static double[] apply(Ground g, double u, double v, WeatherSettings s) {
        double far = s.localWindFar * s.metresPerBlock;
        double speedup = 2 * g.exposure() / far; // 2H/L
        double k = speedup >= 0 ? 1 + Math.min(s.crestSpeedup, speedup * s.crestSpeedup)
                : Math.max(s.shelter, 1 + speedup);
        double w = Math.clamp(g.walls() / s.channelWallM, 0, 1);
        w = w * w * (3 - 2 * w);
        double along = u * g.axisX() + v * g.axisZ();
        double cu = u - along * g.axisX();
        double cv = v - along * g.axisZ();
        double gain = 1 + s.channelSpeedup * w;
        double across = 1 - 0.75 * w;
        double ou = (g.axisX() * along * gain + cu * across) * k;
        double ov = (g.axisZ() * along * gain + cv * across) * k;
        return new double[] {ou, ov};
    }
}
