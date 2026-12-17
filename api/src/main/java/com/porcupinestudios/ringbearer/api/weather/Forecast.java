package com.porcupinestudios.ringbearer.api.weather;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.GsonHelper;

/**
 * A weather forecast, made as real ones are (lotr/docs/weather.md "Forecast"): an ensemble of copies of the model run
 * ahead from now ({@code members}, each with its own seed for the storms yet to be born and its lows nudged a little),
 * summed over periods of {@code period_hours} for {@code days} days on a coarse grid. Where the members agree the
 * forecast is sure; where they part it gives chances. The first hours are near certain (the storms already out there);
 * days ahead, the lows not yet born are guesses, as on Earth. Made off the server thread once per period, on the first
 * asking, and kept for everyone. Tuning: {@code forecast} in {@code weather/settings.json}.
 */
public final class Forecast {
    /** Per period and coarse cell: what the members saw. */
    public record Result(long madeAt, int periods, int periodTicks, int members, int step, int nx, int nz, Terrain t,
            float[][] rainChance, float[][] rainMean, float[][] rainMax, float[][] thunderChance, float[][] thunderMax,
            float[][] tMin, float[][] tMax, float[][] windU, float[][] windV, float[][] cover, float[][] snowShare,
            float[][] hailChance) {
        /** The coarse cell nearest a block. */
        public int cell(double x, double z) {
            int i = Math.clamp(Math.round((float) (t.cellX(x) / step)), 0, nx - 1);
            int j = Math.clamp(Math.round((float) (t.cellZ(z) / step)), 0, nz - 1);
            return j * nx + i;
        }
    }

    private Forecast() {}

    /** The forecast's tuning ({@code clouds.forecast}) in a world's settings. */
    public static JsonObject data(WeatherSettings s) {
        JsonObject o = s.clouds;
        return o.has("forecast") ? o.getAsJsonObject("forecast") : new JsonObject();
    }

    /** Runs the ensemble from the live model at {@code dayTime} (off the server thread). */
    public static Result make(WeatherSim live, long dayTime) {
        JsonObject d = data(live.t.settings());
        return make(live, dayTime, Math.max(1, GsonHelper.getAsInt(d, "members", 3)),
                Math.max(1, GsonHelper.getAsInt(d, "days", 3)));
    }

    /** The ensemble with {@code members} runs for {@code days} days. */
    public static Result make(WeatherSim live, long dayTime, int members, int days) {
        WeatherSettings s = live.t.settings();
        JsonObject d = data(s);
        int periodHours = Math.max(1, GsonHelper.getAsInt(d, "period_hours", 6));
        int step = Math.max(1, GsonHelper.getAsInt(d, "grid_step", 2));
        double nudge = GsonHelper.getAsDouble(d, "nudge", 0.6);
        double rainFrom = GsonHelper.getAsDouble(d, "rain_from", 0.3);
        Terrain t = live.t;
        int nx = (t.nx + step - 1) / step;
        int nz = (t.nz + step - 1) / step;
        int cells = nx * nz;
        int periodTicks = periodHours * 1000;
        int periods = days * 24 / periodHours;
        int stepsPerPeriod = Math.max(1, periodTicks / s.stepTicks);
        // the period starts on the clock's quarter of the day (MC day time 0 is 6:00)
        long start = dayTime;
        float[][] rainChance = new float[periods][cells];
        float[][] rainMean = new float[periods][cells];
        float[][] rainMax = new float[periods][cells];
        float[][] thunderChance = new float[periods][cells];
        float[][] thunderMax = new float[periods][cells];
        float[][] tMin = new float[periods][cells];
        float[][] tMax = new float[periods][cells];
        float[][] windU = new float[periods][cells];
        float[][] windV = new float[periods][cells];
        float[][] cover = new float[periods][cells];
        float[][] snowShare = new float[periods][cells];
        float[][] hailChance = new float[periods][cells];
        for (float[] a : tMin) {
            java.util.Arrays.fill(a, Float.MAX_VALUE);
        }
        for (float[] a : tMax) {
            java.util.Arrays.fill(a, -Float.MAX_VALUE);
        }
        float[] memberRain = new float[cells];
        float[] memberThunder = new float[cells];
        float[] memberSnow = new float[cells];
        for (int m = 0; m < members; m++) {
            WeatherSim sim = live.forecastCopy(live.seedValue() ^ (0x5F0CA57L * (m + 1)) ^ dayTime, m == 0 ? 0.2 * nudge : nudge);
            for (int p = 0; p < periods; p++) {
                java.util.Arrays.fill(memberRain, 0);
                java.util.Arrays.fill(memberThunder, 0);
                java.util.Arrays.fill(memberSnow, 0);
                for (int k = 0; k < stepsPerPeriod; k++) {
                    long now = start + ((long) p * stepsPerPeriod + k) * s.stepTicks;
                    sim.step(now);
                    float[] rain = sim.rainField();
                    float[] temp = sim.tempField();
                    float[] u = sim.windUField();
                    float[] v = sim.windVField();
                    byte[] sky = sim.skyField();
                    List<Storm> storms = sim.storms();
                    for (int j = 0; j < nz; j++) {
                        for (int i = 0; i < nx; i++) {
                            int g = Math.min(t.nz - 1, j * step) * t.nx + Math.min(t.nx - 1, i * step);
                            int c = j * nx + i;
                            float r = rain[g];
                            memberRain[c] = Math.max(memberRain[c], r);
                            if (r > rainFrom && temp[g] < 0.5f) {
                                memberSnow[c] += 1f / stepsPerPeriod;
                            }
                            rainMean[p][c] += r / stepsPerPeriod / members;
                            tMin[p][c] = Math.min(tMin[p][c], temp[g]);
                            tMax[p][c] = Math.max(tMax[p][c], temp[g]);
                            windU[p][c] += u[g] / stepsPerPeriod / members;
                            windV[p][c] += v[g] / stepsPerPeriod / members;
                            int o = g * Clouds.STRIDE;
                            float cv = Math.max(Clouds.f(sky[o + Clouds.LOW_COVER]),
                                    Math.max(0.7f * Clouds.f(sky[o + Clouds.MID_COVER]), 0.3f * Clouds.f(sky[o + Clouds.HIGH_COVER])));
                            cover[p][c] += cv / stepsPerPeriod / members;
                            if (sky[o + Clouds.LOW_KIND] == Clouds.CUMULONIMBUS) {
                                memberThunder[c] = Math.max(memberThunder[c], Clouds.f(sky[o + Clouds.LOW_COVER]));
                            }
                        }
                    }
                    for (Storm st : storms) { // thunderstorm cells: their thunder where they stand
                        if (st.kind == Storm.THUNDERSTORM) {
                            int i = Math.clamp(Math.round((float) (t.cellX(st.x) / step)), 0, nx - 1);
                            int j = Math.clamp(Math.round((float) (t.cellZ(st.z) / step)), 0, nz - 1);
                            memberThunder[j * nx + i] = Math.max(memberThunder[j * nx + i], (float) st.strength());
                        }
                    }
                }
                for (int c = 0; c < cells; c++) {
                    if (memberRain[c] > rainFrom) {
                        rainChance[p][c] += 1f / members;
                    }
                    rainMax[p][c] = Math.max(rainMax[p][c], memberRain[c]);
                    if (Severity.storm(memberThunder[c]) > 0) {
                        thunderChance[p][c] += 1f / members;
                    }
                    thunderMax[p][c] = Math.max(thunderMax[p][c], memberThunder[c]);
                    snowShare[p][c] += Math.min(1, memberSnow[c] * 2) / members;
                    if (Severity.storm(memberThunder[c]) >= 3) {
                        hailChance[p][c] += 1f / members;
                    }
                }
            }
        }
        return new Result(dayTime, periods, periodTicks, members, step, nx, nz, t, rainChance, rainMean, rainMax,
                thunderChance, thunderMax, tMin, tMax, windU, windV, cover, snowShare, hailChance);
    }

    /** One line a period for a place: "Tomorrow, afternoon: heavy showers likely (80%), thunder (40%), 12 to 17 C, ...". */
    public static List<String> describe(Result r, double x, double z, long now) {
        List<String> out = new ArrayList<>();
        int c = r.cell(x, z);
        float prevT = Float.NaN;
        float prevDir = Float.NaN;
        for (int p = 0; p < r.periods; p++) {
            long at = r.madeAt + (long) p * r.periodTicks;
            StringBuilder b = new StringBuilder(when(at, now)).append(": ");
            float chance = r.rainChance[p][c];
            float snow = r.snowShare[p][c];
            float cov = r.cover[p][c];
            b.append(sky(cov, chance));
            if (chance >= 0.15f) {
                boolean isSnow = snow > 0.5f;
                int cls = Math.max(Severity.DRIZZLE, Severity.rain(r.rainMax[p][c]));
                String what = (isSnow ? Severity.SNOW : Severity.RAIN)[cls];
                boolean showery = r.thunderChance[p][c] > 0 || r.rainMean[p][c] < 0.35f * r.rainMax[p][c];
                if (showery && !isSnow) {
                    what = what.replace("rain", "showers");
                }
                b.append(", ").append(what).append(' ').append(likely(chance));
            }
            if (r.thunderChance[p][c] >= 0.15f) {
                int st = Severity.storm(r.thunderMax[p][c]);
                b.append(", ").append(st >= 3 ? "severe thunderstorms" : st == 2 ? "strong thunderstorms" : "thunder")
                        .append(' ').append(likely(r.thunderChance[p][c]));
                if (r.hailChance[p][c] >= 0.15f && r.tMax[p][c] > 0) {
                    b.append(" with hail");
                }
            }
            float lo = r.tMin[p][c];
            float hi = r.tMax[p][c];
            b.append(String.format(Locale.ROOT, ", %d to %d C", Math.round(lo), Math.round(hi)));
            float u = r.windU[p][c];
            float v = r.windV[p][c];
            float speed = (float) Math.hypot(u, v);
            float from = (float) ((Math.toDegrees(Math.atan2(-u, v)) + 360) % 360);
            b.append(String.format(Locale.ROOT, ", wind %s %d m/s", compass(from), Math.round(speed)));
            // a front passing: the air cools sharply as the wind backs round to the north-west (a cold front), or
            // warms under rain as it veers to the south-west (a warm front)
            float mid = (lo + hi) / 2;
            if (!Float.isNaN(prevT)) {
                float turn = (float) (((from - prevDir) + 540) % 360 - 180);
                if (mid < prevT - 3.5f && turn > 20 && chance > 0.3f) {
                    b.append("; a cold front passes");
                } else if (mid > prevT + 2.5f && chance > 0.4f) {
                    b.append("; a warm front comes in");
                }
            }
            prevT = mid;
            prevDir = from;
            out.add(b.toString());
        }
        return out;
    }

    static String sky(float cover, float rainChance) {
        if (cover < 0.12f) {
            return "clear";
        }
        if (cover < 0.35f) {
            return rainChance > 0.3f ? "sunny spells" : "fair, some cloud";
        }
        if (cover < 0.65f) {
            return "partly cloudy";
        }
        return cover < 0.85f ? "mostly cloudy" : "overcast";
    }

    static String likely(float chance) {
        String w = chance >= 0.75f ? "likely" : chance >= 0.45f ? "probable" : "possible";
        return w + " (" + Math.round(chance * 100) + "%)";
    }

    static String compass(float from) {
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return names[Math.round(from / 45) % 8];
    }

    /** "This afternoon", "Tonight", "Tomorrow, morning", "In 2 days, evening" (MC day time 0 is 6:00). */
    static String when(long at, long now) {
        long dayNow = Math.floorDiv(now + 6000, 24000);
        long dayAt = Math.floorDiv(at + 6000, 24000);
        int hour = (int) Math.floorMod((at + 6000) / 1000, 24);
        String part = hour < 6 ? "night" : hour < 12 ? "morning" : hour < 18 ? "afternoon" : "evening";
        long days = dayAt - dayNow;
        if (days == 0) {
            return part.equals("night") ? "Tonight, small hours" : "Today, " + part;
        }
        if (days == 1) {
            return part.equals("night") ? "Tonight, late" : "Tomorrow, " + part;
        }
        return "In " + days + " days, " + part;
    }
}
