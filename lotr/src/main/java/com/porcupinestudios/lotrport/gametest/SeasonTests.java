package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.season.Seasons;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.Terrain;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.ringbearer.api.provider.Season;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Done-when for the seasons' first slice (docs/plans/seasons.md): the season follows the Shire Reckoning (winter at
 * Yule, summer at the Lithe), and the weather model's temperature, which decides snow and ice in Middle-earth, gives
 * a frozen far north in midwinter that thaws by midsummer, temperate lands with no snow in summer, and peaks that
 * keep their snow.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeasonTests {
    private static final String EMPTY = "empty";
    private static final long DAY = 24000;

    private SeasonTests() {}

    /** The season's kind, thirds and blend weights; Yule is midwinter and the Lithe midsummer. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 100)
    public static void seasonsFollowTheShireYear(GameTestHelper helper) {
        helper.assertTrue(new Season(0).kind() == Season.Kind.WINTER, "year 0 isn't winter");
        helper.assertTrue(new Season(0.25).kind() == Season.Kind.SPRING, "0.25 isn't spring");
        helper.assertTrue(new Season(0.5).kind() == Season.Kind.SUMMER, "0.5 isn't summer");
        helper.assertTrue(new Season(0.75).kind() == Season.Kind.AUTUMN, "0.75 isn't autumn");
        helper.assertTrue(new Season(0.95).kind() == Season.Kind.WINTER, "0.95 isn't winter");
        helper.assertTrue(new Season(0.13).third() == 0 && new Season(0.25).third() == 1
                && new Season(0.36).third() == 2, "the thirds of spring are wrong");
        for (double y = 0; y < 1; y += 0.01) {
            double sum = 0;
            for (double w : new Season(y).weights()) {
                helper.assertTrue(w >= 0, "a negative weight at " + y);
                sum += w;
            }
            helper.assertTrue(Math.abs(sum - 1) < 1e-6, "weights don't add up to 1 at " + y);
        }
        helper.assertTrue(Seasons.of(6000).kind() == Season.Kind.WINTER, "the first day (after Yule) isn't winter");
        helper.assertTrue(Seasons.of(182 * DAY + 6000).kind() == Season.Kind.SUMMER, "the Lithe isn't summer");
        helper.assertTrue(Seasons.of(91 * DAY).kind() == Season.Kind.SPRING, "Astron isn't spring");
        helper.succeed();
    }

    /**
     * Winter in the Shire: over ten midwinter days with the storms coming and going as they do, it snows there on
     * several days (snow that falls and settles, by the model's temperature and precipitation).
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 20000)
    public static void theShireHasSnowyWinters(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        double sea = MiddleEarthMap.get().seaLevel();
        WeatherSim sim = WeatherTests.sim(helper);
        int perDay = (int) (DAY / s.stepTicks);
        long start = 360 * DAY; // ten days on from the middle of Foreyule
        double snowMm = 0;
        double rainMm = 0;
        java.util.Set<Integer> snowDays = new java.util.HashSet<>();
        double coldest = 99;
        for (int k = 0; k < 10 * perDay; k++) {
            sim.step(start + (long) k * s.stepTicks);
            var snap = sim.snapshot();
            double r = snap.t().sample(snap.rain(), 704, -320);
            double t = LocalWeather.temperature(snap, 704, sea + 8, -320, sea);
            coldest = Math.min(coldest, t);
            double mm = r * s.stepTicks * s.secondsPerTick / 3600;
            if (r > 0.05 && t < Seasons.num("snow_below", 0.5)) {
                snowMm += mm;
                snowDays.add(k / perDay);
            } else {
                rainMm += mm;
            }
        }
        LotrPort.LOG.info("[season] Shire, ten midwinter days: {} mm as snow on {} days, {} mm as rain, coldest {} C, {} storms",
                Math.round(snowMm * 10) / 10.0, snowDays.size(), Math.round(rainMm * 10) / 10.0,
                Math.round(coldest * 10) / 10.0, sim.storms().size());
        helper.assertTrue(snowDays.size() >= 3, "it snowed in the Shire on " + snowDays.size() + " of ten midwinter days");
        helper.succeed();
    }

    /** Rain or snow: snow below freezing at any rate, light snow a little above it, heavier falls there rain. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 100)
    public static void lightSnowFallsAboveFreezing(GameTestHelper helper) {
        helper.assertTrue(Seasons.snows(-1, 6), "heavy fall below freezing isn't snow");
        helper.assertTrue(Seasons.snows(1.5, 0.4), "light fall at 1.5 C isn't snow");
        helper.assertTrue(!Seasons.snows(1.5, 3), "heavy fall at 1.5 C is snow");
        helper.assertTrue(!Seasons.snows(3.5, 0.2), "a drizzle at 3.5 C is snow");
        helper.succeed();
    }

    /**
     * Snow and ice by the season, from the model's temperature: the far north is below freezing all of a midwinter
     * day and above the thaw at a midsummer noon; Eriador doesn't reach snow at any hour of a midsummer day; the
     * highest peak of the northern ranges stays below the snow line at a midsummer noon.
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 8000)
    public static void snowAndIceFollowTheSeasons(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        double sea = MiddleEarthMap.get().seaLevel();
        WeatherSim winter = WeatherTests.sim(helper);
        WeatherSim summer = WeatherTests.sim(helper);
        Terrain t = winter.t;
        int perDay = (int) (DAY / s.stepTicks);
        WeatherTests.calm(winter, perDay, 0);
        WeatherTests.calm(summer, perDay, 181 * DAY);
        double northWinterMax = -99;
        double eriadorSummerMin = 99;
        double northSummerNoon = 0;
        int peak = 0;
        for (int c = 0; c < t.highest.length; c++) { // the northern ranges (Misty, Grey, Angmar): hot Harad's peaks
            boolean north = t.z0 + (c / t.nx + 0.5) * t.cell < -10000; // carry their height in their biome's warmth
            peak = north && t.highest[c] > t.highest[peak] ? c : peak;
        }
        double px = t.x0 + (peak % t.nx + 0.5) * t.cell;
        double pz = t.z0 + (peak / t.nx + 0.5) * t.cell;
        double peakY = sea + t.highest[peak] / s.verticalScale;
        double peakNoon = 0;
        for (int k = 0; k < perDay; k++) {
            long hour = (long) k * s.stepTicks;
            WeatherTests.calm(winter, 1, DAY + hour);
            WeatherTests.calm(summer, 1, 182 * DAY + hour);
            double nw = LocalWeather.temperature(winter.snapshot(), 55616, sea + 5, -90304, sea);
            double es = LocalWeather.temperature(summer.snapshot(), 30000, sea + 10, -2000, sea);
            northWinterMax = Math.max(northWinterMax, nw);
            eriadorSummerMin = Math.min(eriadorSummerMin, es);
            if (hour == 6000 / s.stepTicks * s.stepTicks) {
                northSummerNoon = LocalWeather.temperature(summer.snapshot(), 55616, sea + 5, -90304, sea);
                peakNoon = LocalWeather.temperature(summer.snapshot(), px, peakY, pz, sea);
            }
        }
        LotrPort.LOG.info("[season] far north: warmest midwinter {} C, midsummer noon {} C; Eriador's coldest midsummer"
                + " {} C; the highest peak ({} m) at a midsummer noon {} C", Math.round(northWinterMax * 10) / 10.0,
                Math.round(northSummerNoon * 10) / 10.0, Math.round(eriadorSummerMin * 10) / 10.0,
                Math.round(t.highest[peak]), Math.round(peakNoon * 10) / 10.0);
        helper.assertTrue(northWinterMax < Seasons.num("freeze_below", -2),
                "the far north thaws in midwinter: " + northWinterMax);
        helper.assertTrue(northSummerNoon > Seasons.num("snow_melt_above", 2),
                "the far north never thaws in summer: " + northSummerNoon);
        helper.assertTrue(eriadorSummerMin > Seasons.num("snow_below", 0.5),
                "Eriador could snow in midsummer: " + eriadorSummerMin);
        helper.assertTrue(peakNoon < Seasons.num("snow_below", 0.5), "the highest peak thaws in summer: " + peakNoon);
        helper.succeed();
    }
}
