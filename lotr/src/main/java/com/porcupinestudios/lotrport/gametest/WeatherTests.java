package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.Storm;
import com.porcupinestudios.ringbearer.api.weather.Terrain;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import java.util.Arrays;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Done-when for the weather model's first slice (docs/plans/weather.md): air goes round the Misty Mountains rather
 * than over, the mountains cast a rain shadow, storms drift east with the westerlies and deepen over the sea, fill
 * over land and faster over mountains, rain falls under a storm and not far from it, and a step is cheap. Each test
 * runs its own model on the real map (the terrain grid is built once). Own batch: they keep the server busy.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WeatherTests {
    private static final String EMPTY = "empty";
    private static final long NOON = 6000;
    private static WeatherSim base;

    private WeatherTests() {}

    /** A fresh model on the shared terrain grid. */
    static WeatherSim sim(GameTestHelper helper) {
        synchronized (WeatherTests.class) {
            if (base == null) {
                long start = System.nanoTime();
                base = Weathers.build(helper.getLevel(), com.porcupinestudios.lotrport.weather.MiddleEarthWeather.map(),
                        com.porcupinestudios.lotrport.weather.MiddleEarthWeather.SETTINGS, 12345L);
                LotrPort.LOG.info("[weather] test grid {} x {} built in {} ms", base.t.nx, base.t.nz,
                        (System.nanoTime() - start) / 1_000_000);
            }
        }
        return new WeatherSim(base.t, 12345L);
    }

    /** Steps with no storms (each new one taken away), for the shape of the climate alone. */
    static void calm(WeatherSim sim, int steps, long day) {
        int every = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().stepTicks;
        for (int k = 0; k < steps; k++) {
            sim.step(day + (long) k * every);
            sim.removeNear(0, 0, 1e9);
        }
    }

    /**
     * Blocked flow: the westerlies can't climb the Misty Mountains at a low Froude number, so on the windward side
     * the low air piles up and slows before the range, as before real ranges (within about a Rossby radius): at
     * Rivendell's latitude the eastward wind 4-10 km west of the crest is under 3/4 of what it is 30-40 km west.
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 4000)
    public static void airIsBlockedBeforeTheMistyMountains(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        calm(sim, 1, NOON);
        Terrain t = sim.t;
        double nearU = 0;
        double nearV = 0;
        double farU = 0;
        double farV = 0;
        int rows = 0;
        for (int z = -24000; z <= 24000; z += t.cell) {
            int j = (int) Math.round(t.cellZ(z));
            int crest = -1;
            float top = 0;
            for (int x = 40000; x <= 95000; x += t.cell) {
                int i = (int) Math.round(t.cellX(x));
                if (t.highest[j * t.nx + i] > top) {
                    top = t.highest[j * t.nx + i];
                    crest = i;
                }
            }
            if (crest < 0 || top < 1500) {
                continue;
            }
            int n0 = Math.max(1, 4000 / t.cell);
            int n1 = Math.max(n0, 10000 / t.cell);
            int f0 = 30000 / t.cell;
            int f1 = 40000 / t.cell;
            for (int d = n0; d <= n1; d++) {
                nearU += sim.surfaceU()[j * t.nx + crest - d] / (n1 - n0 + 1.0);
                nearV += Math.abs(sim.surfaceV()[j * t.nx + crest - d]) / (n1 - n0 + 1.0);
            }
            for (int d = f0; d <= f1; d++) {
                farU += sim.surfaceU()[j * t.nx + crest - d] / (f1 - f0 + 1.0);
                farV += Math.abs(sim.surfaceV()[j * t.nx + crest - d]) / (f1 - f0 + 1.0);
            }
            rows++;
        }
        double nearTurn = Math.toDegrees(Math.atan2(nearV, nearU));
        double farTurn = Math.toDegrees(Math.atan2(farV, farU));
        LotrPort.LOG.info("[weather] {} rows: eastward wind {} m/s near the Misty Mountains' west face (turned {} deg), {} "
                + "m/s far upwind (turned {} deg)", rows, Math.round(nearU / rows * 10) / 10.0, Math.round(nearTurn),
                Math.round(farU / rows * 10) / 10.0, Math.round(farTurn));
        helper.assertTrue(rows > 10, "the Misty Mountains weren't found: " + rows + " rows");
        helper.assertTrue(farU > 0, "no westerly over Eriador");
        helper.assertTrue(nearU < 0.75 * farU, "the westerly isn't slowed before the range: " + nearU + " against "
                + farU);
        helper.succeed();
    }

    /**
     * The Misty Mountains' rain shadow: at Rivendell's latitude, over two calm days, the windward (west) slopes and
     * foothills (8-40 km before the crest) get half as much rain again as the Anduin vale (20-50 km past it) or more.
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 6000)
    public static void mistyMountainsCastARainShadow(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        calm(sim, 480, NOON);
        Terrain t = sim.t;
        double windward = 0;
        double lee = 0;
        int rows = 0;
        for (int z = -24000; z <= 24000; z += t.cell) {
            int j = (int) Math.round(t.cellZ(z));
            int crest = -1;
            float top = 0;
            for (int x = 40000; x <= 95000; x += t.cell) {
                int i = (int) Math.round(t.cellX(x));
                if (t.highest[j * t.nx + i] > top) {
                    top = t.highest[j * t.nx + i];
                    crest = i;
                }
            }
            if (crest < 0 || top < 1500) {
                continue;
            }
            double w = 0;
            double l = 0;
            for (int d = 8000 / t.cell; d <= 40000 / t.cell; d++) { // the western slopes and foothills
                w += sim.rainTotal[j * t.nx + crest - d];
            }
            for (int d = 20000 / t.cell; d <= 52000 / t.cell; d++) { // the Anduin vale, past the eastern ridges
                l += sim.rainTotal[j * t.nx + crest + d];
            }
            windward += w;
            lee += l;
            rows++;
        }
        LotrPort.LOG.info("[weather] Misty Mountains, {} rows: windward {} mm, lee {} mm over two days", rows,
                Math.round(windward / Math.max(1, rows) / (32000 / t.cell + 1)),
                Math.round(lee / Math.max(1, rows) / (32000 / t.cell + 1)));
        helper.assertTrue(rows > 10, "the Misty Mountains weren't found: " + rows + " rows");
        helper.assertTrue(windward > 1.5 * lee, "no rain shadow: windward " + windward + ", lee " + lee);
        helper.succeed();
    }

    /** A low off the coast drifts east with the westerlies and deepens over the sea. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 4000)
    public static void stormsDriftEastAndDeepenAtSea(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        Terrain t = sim.t;
        double sx = Double.NaN;
        double sz = 20000;
        for (int x = -60000; x > -100000; x -= 2000) {
            if (t.sample(t.water, x, sz) > 0.95 && t.sample(t.water, x - 15000, sz) > 0.95) {
                sx = x - 15000;
                break;
            }
        }
        helper.assertTrue(!Double.isNaN(sx), "no open sea west of Middle-earth at z " + sz);
        calm(sim, 1, NOON);
        Storm st = sim.add(new Storm(Storm.CYCLONE, sx, sz, 9000, 12, 0, 0, 1, 0, 0));
        int every = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().stepTicks;
        for (int k = 0; k < 60; k++) { // six game hours
            sim.step(NOON + (long) k * every);
        }
        LotrPort.LOG.info("[weather] a low from {},{} at 12 hPa: after six hours at {},{} at {} hPa", (int) sx, (int) sz,
                (int) st.x, (int) st.z, Math.round(st.depth * 10) / 10.0);
        helper.assertTrue(sim.storms().contains(st), "the low died at sea");
        helper.assertTrue(st.x - sx > 5000, "the low didn't move east: " + (st.x - sx));
        helper.assertTrue(st.depth > 12, "the low didn't deepen over the sea: " + st.depth);
        helper.succeed();
    }

    /** Lows fill over land, and faster over the Misty Mountains than over Eriador's plains. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 4000)
    public static void mountainsFillStorms(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        calm(sim, 1, NOON);
        Terrain t = sim.t;
        int best = -1;
        for (int x = 40000; x <= 95000; x += t.cell) { // the Misty Mountains' crest at Rivendell's latitude
            int c = t.at((int) Math.round(t.cellX(x)), (int) Math.round(t.cellZ(-6000)));
            if (best < 0 || t.relief[c] > t.relief[best]) {
                best = c;
            }
        }
        Storm plains = sim.add(new Storm(Storm.CYCLONE, 0, 0, 9000, 20, 0, 0, 1, 0, 0));
        Storm mountains = sim.add(new Storm(Storm.CYCLONE, t.blockX(best % t.nx), t.blockZ(best / t.nx), 9000, 20, 0, 0,
                1, 0, 0));
        double hp = sim.t.sample(sim.t.relief, plains.x, plains.z);
        double hm = sim.t.sample(sim.t.relief, mountains.x, mountains.z);
        int every = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().stepTicks;
        for (int k = 0; k < 40; k++) {
            sim.step(NOON + (long) k * every);
        }
        LotrPort.LOG.info("[weather] lows of 20 hPa after four hours: over Eriador (relief {} m) {} hPa, over the Misty "
                + "Mountains (relief {} m) {} hPa", (int) hp, Math.round(plains.depth * 10) / 10.0, (int) hm,
                Math.round(mountains.depth * 10) / 10.0);
        helper.assertTrue(hm > 1000, "the mountain low isn't over mountains: relief " + hm);
        helper.assertTrue(plains.depth < 20, "the low over land didn't fill: " + plains.depth);
        helper.assertTrue(mountains.depth < plains.depth - 0.5, "mountains didn't fill the low faster: "
                + mountains.depth + " against " + plains.depth);
        helper.succeed();
    }

    /** Rain falls under a deep low and not three of its widths away; the local reading agrees. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 4000)
    public static void rainFallsUnderTheStorm(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        calm(sim, 120, NOON); // moisten the air
        Storm st = sim.add(new Storm(Storm.CYCLONE, -5000, 10000, 9000, 25, 0, 0, 1, 0, 0));
        int every = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().stepTicks;
        for (int k = 0; k < 20; k++) {
            sim.step(NOON + (long) k * every);
            sim.storms().removeIf(s -> s != st);
        }
        WeatherSim.Snapshot snap = sim.snapshot();
        Terrain t = sim.t;
        float most = 0;
        for (double dx = -st.radius; dx <= st.radius; dx += 1000) {
            for (double dz = -st.radius; dz <= st.radius; dz += 1000) {
                most = Math.max(most, t.sample(snap.rain(), st.x + dx, st.z + dz));
            }
        }
        float far = t.sample(snap.rain(), st.x, st.z - 3.5 * st.radius);
        LocalWeather under = LocalWeather.at(snap, st.x, 70, st.z, 62, 0);
        LotrPort.LOG.info("[weather] a 25 hPa low: heaviest rain {} mm/h, {} mm/h at its middle, {} mm/h 3.5 widths "
                + "north; wind at its middle {} m/s", most, under.rain(), far,
                Math.round(Math.hypot(under.windU(), under.windV())));
        helper.assertTrue(most > 1, "no rain under the low: " + most);
        helper.assertTrue(far < com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().rainThreshold, "rain far from the low: " + far);
        helper.succeed();
    }

    /**
     * The wind hooks for sails and windmills (the shared API's Providers.wind): any level has a wind (here the
     * default, the test world not being Middle-earth), it grows with height over the ground (log profile: a 30 m
     * mast catches more than a 2 m sail) and its gusts stay within its gustiness.
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 200)
    public static void windHooksForSails(GameTestHelper helper) {
        var wind = com.porcupinestudios.ringbearer.api.provider.Providers.wind(helper.getLevel(), 0, 64, 0);
        double low = wind.atHeight(2).speed();
        double mast = wind.atHeight(30).speed();
        LotrPort.LOG.info("[weather] default wind {} m/s from {} deg: {} at 2 m, {} at 30 m", wind.speed(),
                Math.round(wind.fromDegrees()), low, mast);
        helper.assertTrue(wind.speed() > 0, "no wind");
        helper.assertTrue(mast > low, "the wind doesn't grow with height: " + low + " and " + mast);
        for (long t = 0; t < 2000; t += 37) {
            double g = wind.gust(t, 10, 20);
            helper.assertTrue(g >= 1 - wind.gustiness() - 1e-9 && g <= 1 + wind.gustiness() + 1e-9, "gust " + g);
        }
        helper.succeed();
    }

    /**
     * What the client gets for the sky and the map: a storm 5000 blocks off is in sight, one whose fronts stay over
     * {@code sight_km} away is not; the wind map is the grid at every other cell with every storm.
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 2000)
    public static void stormsInSightAndTheWindMap(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        Storm a = sim.add(new Storm(Storm.CYCLONE, 5000, 0, 9000, 18, 0, 0, 1, 0, 0));
        Storm b = sim.add(new Storm(Storm.CYCLONE, 60000, 0, 9000, 18, 0, 0, 1, 0, 0));
        sim.step(NOON); // (it may also start a thunderstorm somewhere: only these two are checked)
        var near = Weathers.stormsInSight(sim.snapshot(), 0, 0);
        var map = Weathers.windMap(sim.snapshot(), 2);
        LotrPort.LOG.info("[weather] {} storms in sight of 0,0 of {}; wind map {} x {}, {} bytes of wind", near.size(),
                sim.snapshot().storms().size(), map.nx(), map.nz(), map.u().length * 4);
        helper.assertTrue(near.stream().anyMatch(v -> v.id() == a.id), "the near low isn't in sight");
        helper.assertTrue(near.stream().noneMatch(v -> v.id() == b.id), "the far low is in sight");
        helper.assertTrue(map.nx() == (sim.t.nx + 1) / 2 && map.nz() == (sim.t.nz + 1) / 2, "wind map size");
        helper.assertTrue(map.storms().stream().filter(v -> v.id() == a.id || v.id() == b.id).count() == 2,
                "the wind map lacks a low");
        int c = sim.t.at(40, 60);
        helper.assertTrue(Math.abs(map.u()[30 * map.nx() + 20] / 100f - sim.snapshot().u()[c]) < 0.02,
                "the wind map's wind doesn't match the model's");
        helper.succeed();
    }

    /** Orodruin's ash drifts downwind: after a day of westerlies there is far more ash east of it than west. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 6000)
    public static void ashDriftsDownwindOfOrodruin(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        Terrain t = sim.t;
        helper.assertTrue(!t.volcanoes.isEmpty(), "no volcano on the map");
        double[] v = t.volcanoes.get(0);
        calm(sim, 240, NOON);
        double east = 0;
        double west = 0;
        for (int d = 20000; d <= 80000; d += t.cell) {
            for (int dz = -20000; dz <= 20000; dz += t.cell) {
                east += t.sample(sim.ash(), v[0] + d, v[1] + dz);
                west += t.sample(sim.ash(), v[0] - d, v[1] + dz);
            }
        }
        LotrPort.LOG.info("[weather] Orodruin's ash after a day: {} east, {} west", Math.round(east * 100) / 100.0,
                Math.round(west * 100) / 100.0);
        helper.assertTrue(east > 0.5, "no ash downwind: " + east);
        helper.assertTrue(east > 3 * west, "the ash doesn't drift east: " + east + " against " + west);
        helper.succeed();
    }

    /**
     * The Darkness out of Mordor: with it sent out, a day later the ash lies thick west of Orodruin (over Ithilien and
     * Gondor), against the westerlies, many times what lies there without it; and it lifts when it ends.
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 8000)
    public static void theDarknessComesOutOfMordor(GameTestHelper helper) {
        WeatherSim plain = sim(helper);
        WeatherSim dark = sim(helper);
        Terrain t = plain.t;
        double[] v = t.volcanoes.get(0);
        dark.darkness(1.5);
        calm(plain, 240, NOON);
        calm(dark, 240, NOON);
        double without = 0;
        double with = 0;
        for (int d = 10000; d <= 50000; d += t.cell) {
            for (int dz = -15000; dz <= 15000; dz += t.cell) {
                without += t.sample(plain.ash(), v[0] - d, v[1] + dz);
                with += t.sample(dark.ash(), v[0] - d, v[1] + dz);
            }
        }
        LotrPort.LOG.info("[weather] ash west of Orodruin after a day: {} in the Darkness, {} without",
                Math.round(with * 100) / 100.0, Math.round(without * 100) / 100.0);
        helper.assertTrue(with > 10, "the Darkness brings little ash west: " + with);
        helper.assertTrue(with > 10 * without + 1, "no more ash west in the Darkness: " + with + " against " + without);
        helper.assertTrue(dark.darkness() > 0, "the Darkness ended early");
        // under it the sun is hidden west of Mordor (orcs and trolls go by day), and not without it
        double wx = v[0] - 25000;
        helper.assertTrue(Weathers.sunHidden(dark.snapshot(), wx, v[1]), "the sun isn't hidden in the Darkness");
        helper.assertTrue(!Weathers.sunHidden(plain.snapshot(), wx, v[1]), "the sun is hidden without the Darkness");
        calm(dark, 240, NOON); // half a day past its end, and the rest
        helper.assertTrue(dark.darkness() == 0, "the Darkness never ends");
        helper.succeed();
    }

    /**
     * The far north is a cold desert, as polar lands are (cold air holds little water): over four calm days
     * Forodwaith gets less snow than Eriador gets rain, and its sky is clear some of the time (for the northern
     * lights). It got 75 mm to Eriador's 20 and was clear 2% of the time while the northern sea had the biome map's
     * temperate ocean temperature (Terrain: seas now take the nearby land's).
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 8000)
    public static void theFarNorthIsDry(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        Terrain t = sim.t;
        int steps = 4 * 24000 / com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().stepTicks;
        int clearNorth = 0;
        for (int k = 0; k < steps; k++) {
            calm(sim, 1, NOON + (long) k * com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().stepTicks);
            clearNorth += t.sample(sim.snapshot().cloud(), 55616, -90304) < 0.2 ? 1 : 0;
        }
        double north = 0;
        double eriador = 0;
        int n = 0;
        for (int dx = -8000; dx <= 8000; dx += t.cell) {
            for (int dz = -8000; dz <= 8000; dz += t.cell) {
                north += t.sample(sim.rainTotal, 55616 + dx, -90304 + dz);
                eriador += t.sample(sim.rainTotal, 30000 + dx, -2000 + dz);
                n++;
            }
        }
        north /= n;
        eriador /= n;
        LotrPort.LOG.info("[weather] four days: Forodwaith {} mm, Eriador {} mm; Forodwaith clear {} of {} steps",
                Math.round(north), Math.round(eriador), clearNorth, steps);
        helper.assertTrue(north < eriador, "the far north is wetter than Eriador: " + north + " against " + eriador);
        helper.assertTrue(clearNorth > steps / 5, "the far north is never clear: " + clearNorth + " of " + steps);
        helper.succeed();
    }

    /** Fog gathers in low ground on still, clear, humid nights, and there is none over land at noon. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 6000)
    public static void fogGathersOnStillNights(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        calm(sim, 120, NOON);
        calm(sim, 20, 21000); // the small hours
        int night = 0;
        for (float f : sim.fog()) {
            night += f > 0.5f ? 1 : 0;
        }
        calm(sim, 20, NOON);
        int noon = 0;
        float[] fog = sim.fog();
        for (int c = 0; c < fog.length; c++) { // over land (sea fog may lie at any hour)
            noon += fog[c] > 0.1f && sim.t.water[c] < 0.5f ? 1 : 0;
        }
        LotrPort.LOG.info("[weather] fog: {} cells thick before dawn, {} at noon", night, noon);
        helper.assertTrue(night > 20, "no fog before dawn: " + night);
        helper.assertTrue(noon == 0, "fog at noon: " + noon);
        helper.succeed();
    }

    /** The seasons follow the calendar's year (Shire Reckoning, from Yule). */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 200)
    public static void seasonsFollowTheCalendar(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        for (long day = 0; day < 800; day += 37) {
            long time = day * 24000;
            double want = -Math.cos(2 * Math.PI * com.porcupinestudios.lotrport.progress.Calendar.yearFraction(time));
            helper.assertTrue(!s.calendarSeasons || Math.abs(WeatherSim.summer(time, s) - want) < 1e-9,
                    "the season on day " + day + " isn't the calendar's");
        }
        helper.succeed();
    }

    /** One step costs little (median of ten, wind solve aside). */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 4000)
    public static void aStepIsCheap(GameTestHelper helper) {
        WeatherSim sim = sim(helper);
        calm(sim, 1, NOON);
        long[] times = new long[10];
        for (int k = 0; k < 10; k++) {
            long start = System.nanoTime();
            sim.step(NOON + 100 + k * 100L);
            times[k] = System.nanoTime() - start;
        }
        Arrays.sort(times);
        double ms = times[5] / 1e6;
        LotrPort.LOG.info("[weather] a step of {} x {} cells: {} ms", sim.t.nx, sim.t.nz, Math.round(ms * 10) / 10.0);
        helper.assertTrue(ms < 250, "a weather step takes " + ms + " ms");
        helper.succeed();
    }
}
