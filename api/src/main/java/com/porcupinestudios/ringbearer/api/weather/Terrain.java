package com.porcupinestudios.ringbearer.api.weather;

import net.minecraft.resources.ResourceLocation;
import java.util.stream.IntStream;

/**
 * The ground the weather model sees: a world's map ({@link WeatherMap}) in cells of {@link WeatherSettings#cell} blocks, each with its mean
 * and highest ground (metres over the sea, heights counted {@code vertical_scale} times), how much of it is water,
 * its biomes' temperature and dryness, how far inland it lies, and the slope of the (smoothed) ground. Sampled once
 * from the map ({@link WeatherMap#heightAt}, 4 x 4 points a cell, rows in parallel).
 */
public final class Terrain {
    public final int nx;
    public final int nz;
    public final int cell;
    /** Block x and z of the grid's corner. */
    public final double x0;
    public final double z0;
    public final float[] height;
    public final float[] highest;
    public final float[] water;
    public final float[] baseTemp;
    public final float[] dry;
    public final float[] inland;
    /** Slope of the smoothed ground, metres a metre, eastward and southward. */
    public final float[] slopeX;
    public final float[] slopeZ;
    /** How high the ground stands over the lowest ground round it (m): what blocks the wind. */
    public final float[] relief;
    /** How far a cell lies below the ground round it (0-1, a valley or hollow), where night fog gathers. */
    public final float[] hollow;
    /** Volcanoes that pour ash (Mount Doom: {@link WeatherMap#volcanoes()}): block x, z. */
    public final java.util.List<double[]> volcanoes = new java.util.ArrayList<>();

    /**
     * @param biomeTemp each biome index's vanilla temperature
     * @param biomeDry whether each biome index has no precipitation
     */
    /** How humid the climate is, 0 (desert) to 1 (rain forest, a wet coast): the biomes' rainfall and the sea's nearness. */
    public final float[] humidity;
    /** Each row's share of the seasons (signed: negative south of the equator; WeatherSettings.seasonScale). */
    public final float[] seasonScale;

    /** The map it was sampled from (the wind near the ground reads it again). */
    public final WeatherMap map;
    /** Its world's settings file ({@link WeatherSettings#get(ResourceLocation)}): read live, so /reload applies. */
    public final ResourceLocation settingsId;
    /** The wind near the ground, per 32-block patch ({@link TerrainWind}). */
    final java.util.concurrent.ConcurrentHashMap<Long, TerrainWind.Ground> groundCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    public Terrain(WeatherMap map, ResourceLocation settingsId, float[] biomeTemp, boolean[] biomeDry) {
        this(map, settingsId, biomeTemp, biomeDry, null);
    }

    public Terrain(WeatherMap map, ResourceLocation settingsId, float[] biomeTemp, boolean[] biomeDry,
            float[] biomeWet) {
        this.map = map;
        this.settingsId = settingsId;
        WeatherSettings s = WeatherSettings.get(settingsId);
        cell = s.cell;
        int bpp = map.blocksPerPixel();
        x0 = map.originX();
        z0 = map.originZ();
        nx = (int) Math.ceil((double) map.width() * bpp / cell);
        nz = (int) Math.ceil((double) map.height() * bpp / cell);
        int n = nx * nz;
        height = new float[n];
        highest = new float[n];
        water = new float[n];
        baseTemp = new float[n];
        dry = new float[n];
        humidity = new float[n];
        seasonScale = new float[nz];
        for (int j = 0; j < nz; j++) {
            seasonScale[j] = (float) s.seasonScale(z0 + (j + 0.5) * cell);
        }
        float[] wetSum = new float[n];
        double sea = map.seaLevel();
        // the land's and the sea's biome temperature apart: the sea's is replaced below by the nearby land's
        float[] landT = new float[n];
        float[] landW = new float[n];
        float[] seaT = new float[n];
        IntStream.range(0, nz).parallel().forEach(j -> {
            for (int i = 0; i < nx; i++) {
                double sum = 0;
                double max = 0;
                int wet = 0;
                double temp = 0;
                double rainy = 0;
                double landTemp = 0;
                double seaTemp = 0;
                int dryCount = 0;
                for (int a = 0; a < 4; a++) {
                    for (int b = 0; b < 4; b++) {
                        int bx = (int) (x0 + (i + (a + 0.5) / 4) * cell);
                        int bz = (int) (z0 + (j + (b + 0.5) / 4) * cell);
                        double h = map.heightAt(bx, bz) - sea;
                        if (h <= 0) {
                            wet++;
                        }
                        double m = Math.max(0, h) * s.verticalScale;
                        sum += m;
                        max = Math.max(max, m);
                        int biome = map.biomeAt(bx, bz);
                        double bt = 0.5;
                        if (biome >= 0 && biome < biomeTemp.length) {
                            bt = biomeTemp[biome];
                            rainy += biomeWet != null && biome < biomeWet.length ? biomeWet[biome] : 0.5;
                            dryCount += biomeDry[biome] ? 1 : 0;
                        }
                        temp += bt;
                        if (h <= 0) {
                            seaTemp += bt;
                        } else {
                            landTemp += bt;
                        }
                    }
                }
                int k = j * nx + i;
                height[k] = (float) (sum / 16);
                highest[k] = (float) max;
                water[k] = wet / 16f;
                baseTemp[k] = (float) (s.tempScale * temp / 16 + s.tempOffset);
                landT[k] = (float) (landTemp / 16);
                wetSum[k] = (float) (rainy / 16);
                landW[k] = (16 - wet) / 16f;
                seaT[k] = wet == 0 ? 0 : (float) (seaTemp / wet);
                dry[k] = dryCount / 16f;
            }
        });
        // Seas take the temperature of the land round them (the biome map gives every sea the same temperate ocean,
        // which made the Ice Bay of Forochel as warm as Belfalas and the far north wet and overcast all winter):
        // within sea_from_land_km of land a cell's water is as warm as the nearby land, the open ocean keeps its own.
        int r = (int) Math.max(1, Math.round(s.seaFromLandKm * 1000 / (s.metresPerBlock * cell)));
        float[] nearW = blur(landW, r, 3);
        float[] nearT = blur(landT, r, 3);
        for (int k = 0; k < n; k++) {
            if (water[k] <= 0) {
                continue;
            }
            double near = nearW[k] > 1e-4 ? nearT[k] / nearW[k] : seaT[k];
            double k2 = Math.min(1, nearW[k] / 0.15); // how much land is near
            double sT = seaT[k] + (near - seaT[k]) * k2;
            double t = landT[k] + water[k] * sT; // landT is already a share of 16
            baseTemp[k] = (float) (s.tempScale * t + s.tempOffset);
        }
        // High ground is as cold as its height makes it: a biome's temperature is its lowland's, so a mountain cell
        // takes the lowland round it (within lowland_km, cells under lowland_m) less the lapse rate for the height
        // between, or its biome's if colder (the Misty Mountains' peaks had kept summer warmth, 8 C at 11 km)
        float[] lowW = new float[n];
        float[] lowT = new float[n];
        float[] lowH = new float[n];
        for (int k = 0; k < n; k++) {
            if (height[k] < s.lowlandM && water[k] < 0.5f) {
                lowW[k] = 1;
                lowT[k] = baseTemp[k];
                lowH[k] = height[k];
            }
        }
        int rl = (int) Math.max(1, Math.round(s.lowlandKm * 1000 / (s.metresPerBlock * cell)));
        float[] bw = blur(lowW, rl, 3);
        float[] bt = blur(lowT, rl, 3);
        float[] bh = blur(lowH, rl, 3);
        for (int k = 0; k < n; k++) {
            if (height[k] >= s.lowlandM && bw[k] > 1e-3) {
                double lowland = bt[k] / bw[k];
                double above = height[k] - bh[k] / bw[k];
                baseTemp[k] = (float) Math.min(baseTemp[k], lowland - s.lapse * above / 1000);
            }
        }
        inland = blur(water, Math.max(1, 12288 / cell), 3); // ~12 km
        // the climate's humidity: the biomes' rainfall (their downfall), wetter toward the sea
        float[] wetBlur = blur(wetSum, 2, 2);
        float[] seaNear = blur(water, Math.max(1, (int) Math.round(60000 / (s.metresPerBlock * cell))), 3);
        for (int k = 0; k < n; k++) {
            humidity[k] = (float) Math.clamp(0.7 * wetBlur[k] + 0.45 * Math.min(1, seaNear[k] * 2.5) - 0.1, 0, 1);
        }
        for (int k = 0; k < n; k++) {
            inland[k] = 1 - Math.min(1, inland[k] * 2.5f);
        }
        float[] smooth = blur(height, 1, 2);
        slopeX = new float[n];
        slopeZ = new float[n];
        double span = 2 * cell * s.metresPerBlock;
        for (int j = 0; j < nz; j++) {
            for (int i = 0; i < nx; i++) {
                int k = j * nx + i;
                slopeX[k] = (float) ((smooth[at(i + 1, j)] - smooth[at(i - 1, j)]) / span);
                slopeZ[k] = (float) ((smooth[at(i, j + 1)] - smooth[at(i, j - 1)]) / span);
            }
        }
        // relief: highest ground over the lowest mean ground within 6 cells (the base the air comes from)
        float[] low = minFilter(height, Math.max(1, 6144 / cell)); // the base within ~6 km
        float[] top = maxFilter(highest, 1); // a ridge blocks as a band, not a line of single cells
        relief = new float[n];
        for (int k = 0; k < n; k++) {
            relief[k] = Math.max(0, top[k] - low[k]);
        }
        float[] round = blur(height, Math.max(1, 8192 / cell), 2);
        hollow = new float[n];
        for (int k = 0; k < n; k++) {
            hollow[k] = (float) Math.clamp((round[k] - height[k]) / s.fogHollow, 0, 1);
        }
        volcanoes.addAll(map.volcanoes());
    }

    /** The settings now (a /reload changes them). */
    public WeatherSettings settings() {
        return WeatherSettings.get(settingsId);
    }

    private WindField[] winds;

    /** The surface and mid-level wind responses for this terrain, solved once (the first call builds them). */
    public synchronized WindField[] winds(WeatherSettings s) {
        if (winds == null) {
            winds = new WindField[] { new WindField(this, 0, 1, s), new WindField(this, s.midLevelLift, s.midLevelSpeed, s) };
        }
        return winds;
    }

    /** The cell index of a column, clamped to the grid. */
    public int at(int i, int j) {
        return Math.clamp(j, 0, nz - 1) * nx + Math.clamp(i, 0, nx - 1);
    }

    /** The cell (fractional) of a block x, z. */
    public double cellX(double blockX) {
        return (blockX - x0) / cell - 0.5;
    }

    public double cellZ(double blockZ) {
        return (blockZ - z0) / cell - 0.5;
    }

    public double blockX(double cellX) {
        return x0 + (cellX + 0.5) * cell;
    }

    public double blockZ(double cellZ) {
        return z0 + (cellZ + 0.5) * cell;
    }

    /** Bilinear sample of a grid field at a block position. */
    public float sample(float[] f, double blockX, double blockZ) {
        double cx = cellX(blockX);
        double cz = cellZ(blockZ);
        int i = (int) Math.floor(cx);
        int j = (int) Math.floor(cz);
        float tx = (float) (cx - i);
        float tz = (float) (cz - j);
        float a = f[at(i, j)] + (f[at(i + 1, j)] - f[at(i, j)]) * tx;
        float b = f[at(i, j + 1)] + (f[at(i + 1, j + 1)] - f[at(i, j + 1)]) * tx;
        return a + (b - a) * tz;
    }

    /** A box blur of radius r, run {@code passes} times (about a Gaussian). */
    float[] blur(float[] f, int r, int passes) {
        float[] a = f.clone();
        float[] b = new float[a.length];
        for (int p = 0; p < passes; p++) {
            for (int j = 0; j < nz; j++) { // along x
                double sum = 0;
                for (int i = -r; i <= r; i++) {
                    sum += a[at(i, j)];
                }
                for (int i = 0; i < nx; i++) {
                    b[j * nx + i] = (float) (sum / (2 * r + 1));
                    sum += a[at(i + r + 1, j)] - a[at(i - r, j)];
                }
            }
            for (int i = 0; i < nx; i++) { // along z
                double sum = 0;
                for (int j = -r; j <= r; j++) {
                    sum += b[at(i, j)];
                }
                for (int j = 0; j < nz; j++) {
                    a[j * nx + i] = (float) (sum / (2 * r + 1));
                    sum += b[at(i, j + r + 1)] - b[at(i, j - r)];
                }
            }
        }
        return a;
    }

    private float[] maxFilter(float[] f, int r) {
        float[] neg = new float[f.length];
        for (int k = 0; k < f.length; k++) {
            neg[k] = -f[k];
        }
        float[] m = minFilter(neg, r);
        for (int k = 0; k < m.length; k++) {
            m[k] = -m[k];
        }
        return m;
    }

    private float[] minFilter(float[] f, int r) {
        float[] a = new float[f.length];
        float[] b = new float[f.length];
        for (int j = 0; j < nz; j++) {
            for (int i = 0; i < nx; i++) {
                float m = Float.MAX_VALUE;
                for (int d = -r; d <= r; d++) {
                    m = Math.min(m, f[at(i + d, j)]);
                }
                a[j * nx + i] = m;
            }
        }
        for (int j = 0; j < nz; j++) {
            for (int i = 0; i < nx; i++) {
                float m = Float.MAX_VALUE;
                for (int d = -r; d <= r; d++) {
                    m = Math.min(m, a[at(i, j + d)]);
                }
                b[j * nx + i] = m;
            }
        }
        return b;
    }
}
