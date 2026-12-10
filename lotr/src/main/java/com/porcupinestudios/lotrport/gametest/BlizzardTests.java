package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.weather.WeatherNet;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.Storm;
import com.porcupinestudios.ringbearer.api.weather.Terrain;
import com.porcupinestudios.ringbearer.api.weather.TerrainWind;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Wind near the ground from the map's heights, blizzards, and the climate behind the seasons' colours
 * (lotr/docs/weather.md, lotr/docs/seasons.md).
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlizzardTests {
    private static final String EMPTY = "empty";

    private BlizzardTests() {}

    /** Crests speed the wind up, hollows shelter it, a gap funnels wind along it and blocks wind across it. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 100)
    public static void groundShapesTheWind(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        double crest = speed(TerrainWind.apply(new TerrainWind.Ground(400, 1, 0, 0), 10, 0, s));
        double hollow = speed(TerrainWind.apply(new TerrainWind.Ground(-400, 1, 0, 0), 10, 0, s));
        TerrainWind.Ground gap = new TerrainWind.Ground(0, 1, 0, 800); // a gap running east-west, walls 800 m
        double along = speed(TerrainWind.apply(gap, 10, 0, s));
        double across = speed(TerrainWind.apply(gap, 0, 10, s));
        LotrPort.LOG.info("[weather] a 10 m/s wind: {} on a crest, {} in a hollow, {} along a gap, {} across it",
                r(crest), r(hollow), r(along), r(across));
        helper.assertTrue(crest > 12, "no speed-up on a crest: " + crest);
        helper.assertTrue(hollow < 9, "no shelter in a hollow: " + hollow);
        helper.assertTrue(along > 14, "a gap doesn't funnel the wind: " + along);
        helper.assertTrue(across < 5, "a gap doesn't block a cross wind: " + across);
        helper.succeed();
    }

    /** Snow in a gale is a blizzard; deep cold blows snow off the ground; calm or warm air has none. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 100)
    public static void blizzardsNeedSnowAndWind(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        helper.assertTrue(LocalWeather.blizzard(-5, 1.5, 22, 1, s) > 0.8, "no blizzard in snow and a gale");
        helper.assertTrue(LocalWeather.blizzard(-5, 1.5, 4, 1, s) == 0, "a blizzard in still air");
        helper.assertTrue(LocalWeather.blizzard(6, 1.5, 22, 1, s) == 0, "a blizzard in warm rain");
        helper.assertTrue(LocalWeather.blizzard(-15, 0, 22, 1, s) > 0.3, "no blowing snow in deep cold and a gale");
        helper.assertTrue(LocalWeather.blizzard(-5, 1, 12, 1.6, s) > LocalWeather.blizzard(-5, 1, 12, 1, s),
                "the mountains' boost does nothing");
        helper.succeed();
    }

    /**
     * A winter low over the Misty Mountains: on the highest peak of the northern ranges, standing in the free wind
     * over the range, its snow is a blizzard.
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 6000)
    public static void lowsBringBlizzardsToTheMistyMountains(GameTestHelper helper) {
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        double sea = MiddleEarthMap.get().seaLevel();
        WeatherSim sim = WeatherTests.sim(helper);
        Terrain t = sim.t;
        int peak = 0;
        for (int c = 0; c < t.highest.length; c++) {
            boolean north = t.z0 + (c / t.nx + 0.5) * t.cell < -10000;
            peak = north && t.highest[c] > t.highest[peak] ? c : peak;
        }
        double px = t.x0 + (peak % t.nx + 0.5) * t.cell;
        double pz = t.z0 + (peak / t.nx + 0.5) * t.cell;
        double py = sea + t.highest[peak] / s.verticalScale;
        WeatherTests.calm(sim, 120, 6000); // midwinter
        sim.add(new Storm(Storm.CYCLONE, px - 4000, pz + 3000, 10000, 26, 0, 0, 1, 0, 0));
        float most = 0;
        double wind = 0;
        for (int k = 0; k < 60; k++) {
            sim.step(12 * 24000 + 6000 + (long) k * s.stepTicks);
            LocalWeather w = LocalWeather.at(sim.snapshot(), px, py, pz, sea, 0, 1.6);
            if (w.blizzard() > most) {
                most = w.blizzard();
                wind = Math.hypot(w.windU(), w.windV());
            }
        }
        LotrPort.LOG.info("[weather] a winter low over the Misty Mountains: blizzard {} on the peak ({} m at {} {}), wind {} m/s",
                r(most), Math.round(t.highest[peak]), Math.round(px), Math.round(pz), r(wind));
        helper.assertTrue(most > 0.5, "no blizzard on the peak: " + most);
        helper.succeed();
    }

    /** The climate behind the colours: the far north's winter colder than the Shire's, Harad drier than the Shire. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 200)
    public static void theClimateMapKnowsColdAndDry(GameTestHelper helper) {
        WeatherSim sim = WeatherTests.sim(helper);
        WeatherNet.Climate c = Weathers.climate(sim.t, 2);
        float[] shire = c.at(704, -320);
        float[] north = c.at(55616, -90304);
        float[] harad = c.at(165440, 98112);
        LotrPort.LOG.info("[season] climate (winter C, summer C, humidity): Shire {} {} {}, far north {} {} {}, Harad {} {} {}",
                shire[0], shire[1], r(shire[2]), north[0], north[1], r(north[2]), harad[0], harad[1], r(harad[2]));
        helper.assertTrue(north[0] < shire[0] - 3, "the far north's winter isn't colder");
        helper.assertTrue(harad[2] < shire[2], "Harad isn't drier than the Shire");
        helper.succeed();
    }

    private static double speed(double[] w) {
        return Math.hypot(w[0], w[1]);
    }

    private static double r(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
