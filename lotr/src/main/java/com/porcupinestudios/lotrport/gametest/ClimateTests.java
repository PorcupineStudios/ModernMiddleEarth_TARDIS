package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.season.Seasons;
import com.porcupinestudios.ringbearer.api.weather.Clouds;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.Storm;
import com.porcupinestudios.ringbearer.api.weather.Terrain;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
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
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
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
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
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
        // The GameTest server ticks as fast as it can, so 72000 ticks can pass in seconds: waiting on the job itself,
        // not on a tick count, keeps this from failing whenever the machine is slow (2026-12-18).
        CompletableFuture<Void> job = CompletableFuture.runAsync(() -> {
            try {
                report(base.t, Path.of(dir));
            } catch (Exception e) {
                LotrPort.LOG.error("[weather] the climate report failed", e);
            }
            reportDone = true;
        });
        helper.succeedWhen(() -> {
            job.join();
            helper.assertTrue(reportDone, "still running");
        });
    }

    private static void report(Terrain t, Path dir) throws IOException {
        Files.createDirectories(dir);
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        MiddleEarthMap map = MiddleEarthMap.get();
        double sea = map.seaLevel();
        String[] wanted = {"forodwaith", "angmar", "misty_mountains", "lindon", "shire", "rivendell", "rohan", "gondor",
            "gorgoroth", "near_harad", "far_harad_jungle"};
        Map<String, double[]> places = new LinkedHashMap<>();
        for (String name : wanted) {
            double[] at = place(t, name);
            if (at != null) {
                places.put(name, at);
            }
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

    /** The grid cell of a land nearest its middle: {x, z, ground y}; null when the map has none of it. */
    static double[] place(Terrain t, String name) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        MiddleEarthMap map = MiddleEarthMap.get();
        double sea = map.seaLevel();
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
            return null;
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
        return at;
    }

    private static double r(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** Crops grow by the temperature: wheat stands still in frost, pipeweed wants warmth, lettuce stops in heat. */
    @GameTest(template = EMPTY, batch = "climate", timeoutTicks = 100)
    public static void cropsFollowTheWeather(GameTestHelper helper) {
        java.util.function.BiFunction<String, Double, Double> at = (id, t) -> com.porcupinestudios.lotrport.season.Crops
                .curve(com.porcupinestudios.lotrport.season.Crops.rule(
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(id))), t);
        helper.assertTrue(at.apply("minecraft:wheat", 0.0) == 0 && at.apply("minecraft:wheat", 20.0) == 1, "wheat");
        helper.assertTrue(at.apply("lotr_port:pipeweed", 10.0) == 0 && at.apply("lotr_port:pipeweed", 25.0) == 1, "pipeweed");
        helper.assertTrue(at.apply("lotr_port:lettuce_block", 30.0) == 0, "lettuce in heat");
        helper.assertTrue(Math.abs(at.apply("lotr_port:yam_block", 20.0) - 0.5) < 1e-9, "yam at 20 C");
        helper.assertTrue(at.apply("lotr_port:leek_block", 6.0) > 0.3, "leeks in a mild winter");
        helper.assertTrue(at.apply("lotr_port:bare_blackberry_bush", 0.0) == 0, "berries in frost");
        // outside Middle-earth (the test level) crops grow as vanilla's
        helper.assertTrue(com.porcupinestudios.lotrport.season.Crops.factor(helper.getLevel(), helper.absolutePos(
                new net.minecraft.core.BlockPos(1, 1, 1)), net.minecraft.world.level.block.Blocks.WHEAT) == 1, "outside");
        helper.succeed();
    }

    /** Hard winters come as often as the data says, the same for the same world, coldest at midwinter. */
    @GameTest(template = EMPTY, batch = "climate", timeoutTicks = 100)
    public static void fellWintersComeRarely(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        long seed = 12345L;
        long year = Math.round(365.0 * DAY);
        int fell = 0;
        int hard = 0;
        int extreme = 0;
        long fellYear = -1;
        int n = 2000;
        for (int y = 1; y <= n; y++) {
            // the day time whose year count is whole: midwinter
            long midwinter = Math.round((y + Math.ceil(WeatherSim.years(0, s)) - WeatherSim.years(0, s)) * year);
            int k = WeatherSim.winterKind(seed, midwinter, s);
            helper.assertTrue(k == WeatherSim.winterKind(seed, midwinter, s), "not the same twice");
            if (k == 3) {
                extreme++;
            } else if (k == 2) {
                fell++;
                if (fellYear < 0) {
                    fellYear = midwinter;
                }
            } else if (k == 1) {
                hard++;
            }
        }
        double fr = fell / (double) n;
        double hr = hard / (double) n;
        LotrPort.LOG.info("[weather] hard winters: {} Fell ({}), {} hard ({}) in {} winters", fell, fr, hard, hr, n);
        helper.assertTrue(Math.abs(fr - s.fellWinterChance) < 0.02 && Math.abs(hr - s.hardWinterChance) < 0.03,
                "rates " + fr + " " + hr);
        helper.assertTrue(fellYear > 0, "no Fell Winter in " + n + " years");
        double er = extreme / (double) n;
        LotrPort.LOG.info("[weather] extreme winters: {} ({}) in {} winters", extreme, er, n);
        helper.assertTrue(extreme > 0 && Math.abs(er - s.extremeWinterChance) < 0.01, "extreme winters " + er);
        double mid = WeatherSim.hardWinter(seed, fellYear, s);
        double summer = WeatherSim.hardWinter(seed, fellYear + year / 2, s);
        helper.assertTrue(Math.abs(mid + s.fellWinterCold) < 0.3 && summer == 0, "Fell Winter " + mid + ", summer " + summer);
        helper.succeed();
    }

    /** The lands' own weather: Fangorn's still air, the Dead Marshes' fog, Rohan's wind; Mordor and the marshes' climate. */
    @GameTest(template = EMPTY, batch = "climate", timeoutTicks = 100)
    public static void landsHaveTheirOwnWeather(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        java.util.function.Function<String, double[]> w = path -> {
            for (var e : s.biomeWeather.entrySet()) {
                String k = e.getKey();
                if (k.endsWith("*") ? path.startsWith(k.substring(0, k.length() - 1)) : path.equals(k)) {
                    return e.getValue();
                }
            }
            return new double[] {1, 0};
        };
        helper.assertTrue(w.apply("fangorn")[0] < 0.5 && w.apply("fangorn_wasteland")[0] > 0.7, "Fangorn's air");
        helper.assertTrue(w.apply("dead_marshes")[1] >= 0.4 && w.apply("barrow_downs")[1] > 0.2, "marsh and barrow fog");
        helper.assertTrue(w.apply("rohan")[0] > 1 && w.apply("shire")[0] == 1, "Rohan's wind");
        helper.assertTrue(WeatherSettings.byBiome(s.biomeTemperature, "gorgoroth", 99) < 25
                && WeatherSettings.byBiome(s.biomeTemperature, "dead_marshes_bogs", 0) > 8, "lands' climate");
        helper.succeed();
    }

    /**
     * Water freezes by weeks of cold: the Shire's ponds in an ordinary midwinter but not its river, the river in a Fell
     * Winter, Forodwaith's rivers every winter, nothing in summer; the same answer asked twice.
     */
    @GameTest(template = EMPTY, batch = "climate_ice", timeoutTicks = 2000)
    public static void riversFreezeInHardWinters(GameTestHelper helper) {
        WeatherSim sim = WeatherTests.sim(helper);
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        double[] shire = place(sim.t, "shire");
        double[] north = place(sim.t, "forodwaith");
        helper.assertTrue(shire != null && north != null, "the Shire or Forodwaith not found");
        long year = Math.round(365.0 * DAY);
        double base = WeatherSim.years(0, s);
        java.util.function.LongFunction<Long> midwinter = y -> Math.round((y + Math.ceil(base) - base) * year);
        long ordinary = -1;
        long fell = -1;
        for (long y = 1; y < 400 && (ordinary < 0 || fell < 0); y++) {
            int k = WeatherSim.winterKind(sim.seed(), midwinter.apply(y), s);
            if (k == 0 && ordinary < 0) {
                ordinary = midwinter.apply(y);
            } else if (k == 2 && fell < 0) {
                fell = midwinter.apply(y);
            }
        }
        double still = Seasons.num("ice_still", 12);
        double river = Seasons.num("ice_river", 80);
        int days = (int) Seasons.num("frost_days", 40);
        int thaw = (int) Seasons.num("thaw_days", 10);
        double w = Seasons.num("thaw_weight", 1.5);
        // a month past midwinter, when the cold has gathered
        long lag = 30 * DAY;
        double shireOrdinary = sim.frostIndex(shire[0], shire[1], ordinary + lag, 0, days, thaw, w);
        double shireFell = sim.frostIndex(shire[0], shire[1], fell + lag, 0, days, thaw, w);
        double shireSummer = sim.frostIndex(shire[0], shire[1], ordinary + year / 2, 0, days, thaw, w);
        double northOrdinary = sim.frostIndex(north[0], north[1], ordinary + lag, 0, days, thaw, w);
        LotrPort.LOG.info("[season] frost index a month past midwinter: the Shire {} (ordinary), {} (Fell Winter), {} "
                + "(midsummer); Forodwaith {}; still water needs {}, rivers {}", r(shireOrdinary), r(shireFell),
                r(shireSummer), r(northOrdinary), still, river);
        helper.assertTrue(shireOrdinary >= still && shireOrdinary < river, "the Shire's ordinary winter: " + shireOrdinary);
        helper.assertTrue(shireFell >= river, "the Brandywine doesn't freeze in a Fell Winter: " + shireFell);
        helper.assertTrue(shireSummer < 0 && northOrdinary >= river, "summer " + shireSummer + ", the north " + northOrdinary);
        helper.assertTrue(shireFell == sim.frostIndex(shire[0], shire[1], fell + lag, 0, days, thaw, w), "not the same twice");
        helper.succeed();
    }

    /**
     * The clouds by kind: ahead of a deep low's warm front the order seen on Earth (cirrus farthest, then cirrostratus,
     * altostratus, nimbostratus at the front), a line of cumulonimbus on its cold front; and over the map in a summer
     * afternoon and a winter morning, the kinds counted (logged, for tuning).
     */
    @GameTest(template = EMPTY, batch = "climate_clouds", timeoutTicks = 4000)
    public static void cloudsComeInTheirOrder(GameTestHelper helper) {
        WeatherSim base = WeatherTests.sim(helper);
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        WeatherSim sim = new WeatherSim(base.t, 99L);
        Terrain t = sim.t;
        long summerNoon = 182 * DAY + 9000;
        WeatherTests.calm(sim, 2 * (int) (DAY / s.stepTicks), 180 * DAY + 9000);
        count(sim.snapshot(), "a summer afternoon, no storms");
        // a deep low over the western sea, heading east (+x)
        double lx = t.blockX(t.nx / 4);
        double lz = t.blockZ(t.nz / 3);
        Storm low = new Storm(Storm.CYCLONE, lx, lz, 16000, 26, 0, 0, 1, 0, 0);
        sim.add(low);
        sim.step(summerNoon);
        sim.storms().removeIf(x -> x != low);
        sim.step(summerNoon + s.stepTicks);
        var snap = sim.snapshot();
        // walk out from a point on the warm front (it runs from the middle ahead and a little equatorward, +z), square
        // to it, into the air ahead of it
        StringBuilder walk = new StringBuilder();
        int lastHigh = -1;
        double[] firstAt = new double[11];
        java.util.Arrays.fill(firstAt, -1);
        double wf = Math.toRadians(26.6);
        double px = low.x + 0.6 * low.radius * Math.cos(wf);
        double pz = low.z + 0.6 * low.radius * Math.sin(wf);
        for (double q = 0.0; q <= 3.3; q += 0.1) {
            double x = px + q * low.radius * Math.cos(wf - Math.PI / 2);
            double z = pz + q * low.radius * Math.sin(wf - Math.PI / 2);
            int c = t.at((int) Math.round(t.cellX(x)), (int) Math.round(t.cellZ(z)));
            int o = c * Clouds.STRIDE;
            int lk = snap.sky()[o + Clouds.LOW_KIND];
            int mk = snap.sky()[o + Clouds.MID_KIND];
            int hk = snap.sky()[o + Clouds.HIGH_KIND];
            walk.append(String.format(java.util.Locale.ROOT, "%n  %.1f R: low %s %.2f, mid %s %.2f, high %s %.2f, water %.2f",
                    q, Clouds.NAMES[lk], Clouds.f(snap.sky()[o + Clouds.LOW_COVER]), Clouds.NAMES[mk],
                    Clouds.f(snap.sky()[o + Clouds.MID_COVER]), Clouds.NAMES[hk], Clouds.f(snap.sky()[o + Clouds.HIGH_COVER]),
                    Clouds.f(snap.sky()[o + Clouds.WATER])));
            for (int k : new int[] {lk, mk, hk}) {
                if (k != 0 && firstAt[k] < 0) {
                    firstAt[k] = q;
                }
            }
            lastHigh = hk;
        }
        LotrPort.LOG.info("[weather] ahead of a 26 hPa low's warm front:{}", walk);
        count(snap, "a summer afternoon with a deep low");
        helper.assertTrue(firstAt[Clouds.NIMBOSTRATUS] >= 0 && firstAt[Clouds.ALTOSTRATUS] >= 0
                && firstAt[Clouds.CIRROSTRATUS] >= 0 && firstAt[Clouds.CIRRUS] >= 0, "the shield's kinds missing: "
                + java.util.Arrays.toString(firstAt));
        helper.assertTrue(firstAt[Clouds.NIMBOSTRATUS] <= firstAt[Clouds.ALTOSTRATUS]
                && firstAt[Clouds.ALTOSTRATUS] <= firstAt[Clouds.CIRROSTRATUS]
                && firstAt[Clouds.CIRROSTRATUS] <= firstAt[Clouds.CIRRUS], "out of order: " + java.util.Arrays.toString(firstAt));
        // the cold front: behind and equatorward
        int cb = 0;
        for (double q = 0.3; q <= 1.2; q += 0.15) {
            double a = Math.toRadians(118.8);
            double x = low.x + q * low.radius * Math.cos(a);
            double z = low.z + q * low.radius * Math.sin(a);
            int c = t.at((int) Math.round(t.cellX(x)), (int) Math.round(t.cellZ(z)));
            cb += snap.sky()[c * Clouds.STRIDE + Clouds.LOW_KIND] == Clouds.CUMULONIMBUS ? 1 : 0;
        }
        helper.assertTrue(cb >= 2, "no cumulonimbus on the cold front: " + cb);
        WeatherSim winter = new WeatherSim(base.t, 98L);
        WeatherTests.calm(winter, 2 * (int) (DAY / s.stepTicks), 10 * DAY);
        count(winter.snapshot(), "a winter morning, no storms");
        helper.succeed();
    }

    private static void count(WeatherSim.Snapshot snap, String when) {
        int[][] n = new int[3][11];
        int land = 0;
        Terrain t = snap.t();
        for (int c = 0; c < t.nx * t.nz; c++) {
            if (t.water[c] > 0.5) {
                continue;
            }
            land++;
            int o = c * Clouds.STRIDE;
            n[0][snap.sky()[o + Clouds.LOW_KIND]]++;
            n[1][snap.sky()[o + Clouds.MID_KIND]]++;
            n[2][snap.sky()[o + Clouds.HIGH_KIND]]++;
        }
        StringBuilder b = new StringBuilder();
        for (int layer = 0; layer < 3; layer++) {
            b.append(layer == 0 ? " low:" : layer == 1 ? "; mid:" : "; high:");
            for (int k = 0; k < 11; k++) {
                if (n[layer][k] > 0) {
                    b.append(String.format(java.util.Locale.ROOT, " %s %.0f%%", Clouds.NAMES[k], 100.0 * n[layer][k] / land));
                }
            }
        }
        LotrPort.LOG.info("[weather] clouds over the land, {}:{}", when, b);
    }

    /** How bad it is: rain classes by rate, thunderstorms by thunder, hail only in a severe storm above freezing. */
    @GameTest(template = EMPTY, batch = "climate", timeoutTicks = 100)
    public static void severityHasItsClasses(GameTestHelper helper) {
        helper.assertTrue(com.porcupinestudios.ringbearer.api.weather.Severity.rain(0.1) == 0, "dry");
        helper.assertTrue(com.porcupinestudios.ringbearer.api.weather.Severity.rain(0.4) == 1, "drizzle");
        helper.assertTrue(com.porcupinestudios.ringbearer.api.weather.Severity.rain(2) == 3, "moderate");
        helper.assertTrue(com.porcupinestudios.ringbearer.api.weather.Severity.rain(12) == 5, "violent");
        helper.assertTrue(com.porcupinestudios.ringbearer.api.weather.Severity.storm(0.9) == 3
                && com.porcupinestudios.ringbearer.api.weather.Severity.hail(0.9, 18)
                && !com.porcupinestudios.ringbearer.api.weather.Severity.hail(0.9, -4)
                && !com.porcupinestudios.ringbearer.api.weather.Severity.hail(0.4, 18), "hail");
        String d = com.porcupinestudios.ringbearer.api.weather.Severity.describe(5, 0.85, 20, false);
        helper.assertTrue(d.equals("heavy rain, a severe thunderstorm with hail"), d);
        helper.assertTrue(com.porcupinestudios.ringbearer.api.weather.Severity.visibilityKm(4, false)
                < com.porcupinestudios.ringbearer.api.weather.Severity.visibilityKm(2, false), "visibility");
        helper.succeed();
    }

    /**
     * The forecast: an ensemble run ahead from now gives a line a period; a deep low coming in from the west brings rain
     * where it will pass, with a chance; the members agree in the first hours more than a day on.
     */
    @GameTest(template = EMPTY, batch = "climate_forecast", timeoutTicks = 72000)
    public static void forecastSeesTheLowComing(GameTestHelper helper) {
        WeatherSim base = WeatherTests.sim(helper);
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        WeatherSim sim = new WeatherSim(base.t, 4242L);
        long start = 120 * DAY + 6000;
        WeatherTests.calm(sim, (int) (DAY / s.stepTicks), start - DAY);
        double[] shire = place(sim.t, "shire");
        helper.assertTrue(shire != null, "no Shire");
        sim.add(new Storm(Storm.CYCLONE, shire[0] - 12000, shire[1] - 1500, 14000, 26, 0, 0, 1, 0, 0));
        reportDone = false;
        // waits on the job, not on ticks (see climateReport): this failed with "still running" when the forecast took
        // longer than the server's 72000 fast ticks
        CompletableFuture<Void> job = CompletableFuture.runAsync(() -> {
            try {
                long t0 = System.nanoTime();
                var r = com.porcupinestudios.ringbearer.api.weather.Forecast.make(sim, start, 2, 1);
                var lines = com.porcupinestudios.ringbearer.api.weather.Forecast.describe(r, shire[0], shire[1], start);
                LotrPort.LOG.info("[weather] forecast for the Shire ({} ms):{}", (System.nanoTime() - t0) / 1_000_000,
                        lines.stream().map(l -> "\n  " + l).reduce("", String::concat));
                int c = r.cell(shire[0], shire[1]);
                float most = 0;
                for (int p = 0; p < r.periods(); p++) {
                    most = Math.max(most, r.rainChance()[p][c]);
                }
                forecastOk = lines.size() == r.periods() && most > 0 && lines.get(0).contains(" C");
                forecastWhy = "lines " + lines.size() + ", rain chance at most " + most;
            } catch (Exception e) {
                forecastWhy = e.toString();
                LotrPort.LOG.error("[weather] forecast test", e);
            }
            reportDone = true;
        });
        helper.succeedWhen(() -> {
            job.join();
            helper.assertTrue(reportDone, "still running");
            helper.assertTrue(forecastOk, "forecast: " + forecastWhy);
        });
    }

    private static volatile boolean forecastOk;
    private static volatile String forecastWhy = "";
}
