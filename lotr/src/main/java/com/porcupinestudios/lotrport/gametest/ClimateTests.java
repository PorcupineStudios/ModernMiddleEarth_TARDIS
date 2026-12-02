package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.season.Seasons;
import com.porcupinestudios.lotrport.weather.LocalWeather;
import com.porcupinestudios.lotrport.weather.Storm;
import com.porcupinestudios.lotrport.weather.Terrain;
import com.porcupinestudios.lotrport.weather.WeatherSettings;
import com.porcupinestudios.lotrport.weather.WeatherSim;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The climate through the year (docs/plans/seasons.md): fronts bring their air, the seasons follow latitude (and turn
 * round south of the equator), and, run by hand, a report of the year's weather in each land for plotting.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClimateTests {
    private static final String EMPTY = "empty";
    private static final long DAY = 24000;

    private ClimateTests() {}

    /** A low heading east: warm in its warm sector, cold behind its cold front, a little cool ahead. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 100)
    public static void frontsBringTheirAir(GameTestHelper helper) {
        WeatherSettings s = WeatherSettings.get();
        Storm low = new Storm(Storm.CYCLONE, 0, 0, 10000, 25, 0, 0, 1, 0, 0); // heading east (+x); south is +z
        double warm = WeatherSim.frontAir(low, 4000, 5000, Math.hypot(4000, 5000), 1, s); // south-east
        double cold = WeatherSim.frontAir(low, -6000, -2000, Math.hypot(6000, 2000), 1, s); // behind, poleward
        double ahead = WeatherSim.frontAir(low, 8000, -1000, Math.hypot(8000, 1000), 1, s); // ahead
        double southern = WeatherSim.frontAir(low, 4000, -5000, Math.hypot(4000, 5000), -1, s); // mirrored
        LotrPort.LOG.info("[weather] a 25 hPa low's air: warm sector {}, behind {}, ahead {}; south of the equator {}",
                r(warm), r(cold), r(ahead), r(southern));
        helper.assertTrue(warm > 2, "no warm sector: " + warm);
        helper.assertTrue(cold < -3, "no cold air behind: " + cold);
        helper.assertTrue(ahead < 0 && ahead > cold, "ahead of the warm front: " + ahead);
        helper.assertTrue(southern > 2, "the south's warm sector isn't mirrored: " + southern);
        helper.succeed();
    }

    /** The seasons by latitude: the Shire's full, the far north's more, the far south's little, reversed past the equator. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 100)
    public static void seasonsFollowLatitude(GameTestHelper helper) {
        WeatherSettings s = WeatherSettings.get();
        double shire = s.seasonScale(0);
        double north = s.seasonScale(-90000);
        double harad = s.seasonScale(165000);
        double south = s.seasonScale(400000);
        double beyond = s.seasonScale(520000);
        LotrPort.LOG.info("[weather] seasons by latitude: Shire {} ({} N), far north {}, Harad {}, the map's south {} ({}), beyond"
                + " the equator {}", r(shire), r(s.latitude(0)), r(north), r(harad), r(south), r(s.latitude(400000)), r(beyond));
        helper.assertTrue(Math.abs(shire - 1) < 1e-6, "the Shire's seasons aren't full");
        helper.assertTrue(north > 1 && harad < 0.8 && south < 0.2 && beyond < 0, "the seasons don't follow latitude");
        helper.assertTrue(Seasons.of(6000, 520000).kind() == com.porcupinestudios.ringbearer.api.provider.Season.Kind.SUMMER,
                "midwinter isn't summer south of the equator");
        helper.succeed();
    }

    private static volatile boolean reportDone;

    /**
     * The year's climate, by hand only ({@code -Dlotr_port.climatereport=<dir>}): 24 samples through the Shire
     * Reckoning year (a day settling, a day measured) in eleven lands, and a low passing the Shire step by step,
     * written as CSV for plotting (docs/plans/seasons.md). Runs off the server thread; a few minutes.
     */
    @GameTest(template = EMPTY, batch = "climate_report", timeoutTicks = 72000)
    public static void climateReport(GameTestHelper helper) {
        String dir = System.getProperty("lotr_port.climatereport");
        if (dir == null) {
            helper.succeed();
            return;
        }
        WeatherSim base = WeatherTests.sim(helper);
        reportDone = false;
        CompletableFuture.runAsync(() -> {
            try {
                report(base.t, Path.of(dir));
            } catch (Exception e) {
                LotrPort.LOG.error("[weather] the climate report failed", e);
            }
            reportDone = true;
        });
        helper.succeedWhen(() -> helper.assertTrue(reportDone, "still running"));
    }

    private static void report(Terrain t, Path dir) throws IOException {
        Files.createDirectories(dir);
        WeatherSettings s = WeatherSettings.get();
        MiddleEarthMap map = MiddleEarthMap.get();
        double sea = map.seaLevel();
        String[] wanted = {"forodwaith", "angmar", "misty_mountains", "lindon", "shire", "rivendell", "rohan", "gondor",
            "gorgoroth", "near_harad", "far_harad_jungle"};
        Map<String, double[]> places = new LinkedHashMap<>();
        for (String name : wanted) {
            double sx = 0;
            double sz = 0;
            int n = 0;
            for (int j = 0; j < t.nz; j++) {
                for (int i = 0; i < t.nx; i++) {
                    int b = map.pixelBiomeAt((int) t.blockX(i), (int) t.blockZ(j));
                    if (b >= 0 && b < map.biomes().size() && map.biomes().get(b).id().endsWith(":" + name)) {
                        sx += t.blockX(i);
                        sz += t.blockZ(j);
                        n++;
                    }
                }
            }
            if (n == 0) {
                continue;
            }
            // the cell of that land nearest its middle
            double cx = sx / n;
            double cz = sz / n;
            double best = Double.MAX_VALUE;
            double[] at = null;
            for (int j = 0; j < t.nz; j++) {
                for (int i = 0; i < t.nx; i++) {
                    int b = map.pixelBiomeAt((int) t.blockX(i), (int) t.blockZ(j));
                    if (b >= 0 && b < map.biomes().size() && map.biomes().get(b).id().endsWith(":" + name)) {
                        double d = Math.hypot(t.blockX(i) - cx, t.blockZ(j) - cz);
                        if (d < best) {
                            best = d;
                            at = new double[] {t.blockX(i), t.blockZ(j), sea + t.height[j * t.nx + i] / s.verticalScale};
                        }
                    }
                }
            }
            places.put(name, at);
        }
        StringBuilder csv = new StringBuilder("sample,day,place,x,z,latitude,t_mean,t_min,t_max,rain_mm,snow_mm,cloud,wind,rh\n");
        WeatherSim sim = new WeatherSim(t, 12345L);
        int perDay = (int) (DAY / s.stepTicks);
        int samples = 24;
        for (int k = 0; k < samples; k++) {
            long day0 = Math.round(k * 365.0 / samples);
            for (int st = 0; st < perDay; st++) { // a day settling into the season
                sim.step(day0 * DAY + (long) st * s.stepTicks);
            }
            Map<String, double[]> acc = new LinkedHashMap<>();
            for (int st = 0; st < perDay; st++) {
                sim.step((day0 + 1) * DAY + (long) st * s.stepTicks);
                var snap = sim.snapshot();
                float[] vap = st % 12 == 0 ? sim.state().vapour() : null;
                for (var e : places.entrySet()) {
                    double[] p = e.getValue();
                    double[] a = acc.computeIfAbsent(e.getKey(), x -> new double[] {0, 99, -99, 0, 0, 0, 0, 0});
                    double temp = LocalWeather.temperature(snap, p[0], p[2], p[1], sea);
                    double rain = snap.t().sample(snap.rain(), p[0], p[1]) * s.stepTicks * s.secondsPerTick / 3600;
                    a[0] += temp / perDay;
                    a[1] = Math.min(a[1], temp);
                    a[2] = Math.max(a[2], temp);
                    if (Seasons.snows(temp, rain * 3600 / (s.stepTicks * s.secondsPerTick))) {
                        a[4] += rain;
                    } else {
                        a[3] += rain;
                    }
                    a[5] += snap.t().sample(snap.cloud(), p[0], p[1]) / perDay;
                    if (st % 12 == 0) { // the air's relative humidity at the ground, ten times a day
                        double q = snap.t().sample(vap, p[0], p[1]);
                        a[7] += q / WeatherSim.saturation(snap.t().sample(snap.temp(), p[0], p[1]),
                                snap.t().sample(snap.t().height, p[0], p[1]), s) / (perDay / 12.0);
                    }
                    a[6] += Math.hypot(snap.t().sample(snap.u(), p[0], p[1]), snap.t().sample(snap.v(), p[0], p[1])) / perDay;
                }
            }
            for (var e : acc.entrySet()) {
                double[] a = e.getValue();
                double[] p = places.get(e.getKey());
                csv.append(String.format(java.util.Locale.ROOT, "%d,%d,%s,%.0f,%.0f,%.1f,%.2f,%.2f,%.2f,%.2f,%.2f,%.3f,%.2f,%.2f%n",
                        k, day0, e.getKey(), p[0], p[1], s.latitude(p[1]), a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7]));
            }
            LotrPort.LOG.info("[weather] climate report: sample {} of {}", k + 1, samples);
        }
        Files.writeString(dir.resolve("climate_year.csv"), csv.toString());
        // a low passing the Shire: the step-by-step weather there
        double[] shire = places.get("shire");
        StringBuilder front = new StringBuilder("step,hour,t,rain_mmh,wind_u,wind_v,wind_from,cloud,low_dx_km,low_dz_km,low_depth\n");
        WeatherSim f = new WeatherSim(t, 777L);
        long d = 300 * DAY; // late autumn
        for (int st = 0; st < perDay; st++) {
            f.step(d + (long) st * s.stepTicks);
            f.removeNear(0, 0, 1e9);
        }
        f.add(new Storm(Storm.CYCLONE, shire[0] - 30000, shire[1] + 3000, 16000, 24, 0, 0, 1, 0, 0));
        for (int st = 0; st < 2 * perDay; st++) {
            f.step(d + DAY + (long) st * s.stepTicks);
            var snap = f.snapshot();
            LocalWeather w = LocalWeather.at(snap, shire[0], shire[2], shire[1], sea, 0);
            double from = (Math.toDegrees(Math.atan2(-w.windU(), w.windV())) + 360) % 360;
            // where the low is from the Shire (km; +x east, +z south) and how deep
            Storm low = snap.storms().stream().filter(x -> x.kind == Storm.CYCLONE)
                    .min(java.util.Comparator.comparingDouble(x -> Math.hypot(x.x - shire[0], x.z - shire[1]))).orElse(null);
            double km = s.metresPerBlock / 1000;
            front.append(String.format(java.util.Locale.ROOT, "%d,%.2f,%.2f,%.3f,%.2f,%.2f,%.0f,%.3f,%.0f,%.0f,%.1f%n", st,
                    st * s.stepTicks * s.secondsPerTick / 3600, w.temperature(), w.rain(), w.windU(), w.windV(), from,
                    w.cloud(), low == null ? Double.NaN : (low.x - shire[0]) * km,
                    low == null ? Double.NaN : (low.z - shire[1]) * km, low == null ? 0 : low.depth));
        }
        Files.writeString(dir.resolve("front_passage.csv"), front.toString());
        LotrPort.LOG.info("[weather] climate report written to {}", dir.toAbsolutePath());
    }

    private static double r(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
