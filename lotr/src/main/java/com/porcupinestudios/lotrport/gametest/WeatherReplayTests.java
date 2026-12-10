package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.weather.Storm;
import com.porcupinestudios.ringbearer.api.weather.WeatherRuns;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.WeatherState;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import java.util.Arrays;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Time travel and reloading (lotr/docs/weather.md): the weather is deterministic, so the weather of any past tick,
 * rebuilt from the small record of the run in force then ({@link WeatherRuns}) and the logged commands, is the very
 * weather that was played; a saved state goes on exactly as the live one does; and the shared clock gives the day time
 * of any tick across a time jump.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WeatherReplayTests {
    private static final String EMPTY = "empty";

    private WeatherReplayTests() {}

    /**
     * Played run by run past a run switch, with a storm put in and a reload in the middle of a spin-up: rebuilt from
     * the runs' records, the weather in the middle and at the end is the same, bit for bit. Also logs how far the
     * fresh run had drifted from the old one at the switch (what a player sees change then).
     */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 20000)
    public static void weatherReplaysExactlyFromItsRuns(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        long st = s.stepTicks;
        long run = Weathers.runTicks(s);
        // past every weather command already logged (a dev world keeps its log between runs), so the replays see only
        // this test's command
        long latest = level.getGameTime();
        for (var e : com.porcupinestudios.ringbearer.api.history.HistoryLog.get(level.getServer())
                .between(Long.MIN_VALUE, Long.MAX_VALUE, Weathers.COMMAND)) {
            latest = Math.max(latest, e.gameTime());
        }
        long t0 = (Math.floorDiv(latest, run) + 1) * run;
        WeatherSim live = WeatherTests.sim(helper);
        live.setTicks(t0);
        WeatherRuns runs = new WeatherRuns();
        runs.add(WeatherRuns.Start.first(t0));
        WeatherSim.Command cmd = new WeatherSim.Command(t0 + 3 * st + 7, "storm",
                new Storm(Storm.CYCLONE, 20000, -5000, 9000, 18, 0, 0, 1, 0, 0), 0, 0, 0);
        long mid = t0 + run - Weathers.spinup(s) / 2; // in the middle of the next run's spin-up
        live = Weathers.playForTest(level, live, runs, mid, List.of(cmd));
        WeatherSim.State atMid = live.state();
        WeatherSim old = Weathers.replay(level, live.t, live.seed(), runs.covering(t0 + run - st), t0 + run - st);
        long end = t0 + run + 5 * st; // past the switch; the reload in between rebuilds the spinning-up run
        live = Weathers.playForTest(level, live, runs, end, List.of());
        WeatherSim.State atEnd = live.state();
        helper.assertTrue(runs.size() >= 2, "no second run was started: " + runs.size());
        helper.assertTrue(runs.covering(end).start() > t0 || runs.covering(end).from() > t0,
                "the end isn't in the second run");
        same(helper, atMid, Weathers.replay(level, live.t, live.seed(), runs.covering(mid), mid).state());
        same(helper, atEnd, Weathers.replay(level, live.t, live.seed(), runs.covering(end), end).state());
        // the change at the switch: the old run's last step against the new run's, cell by cell
        Weathers.advance(old, level, t0 + run);
        WeatherSim fresh = Weathers.replay(level, live.t, live.seed(), runs.covering(t0 + run), t0 + run);
        double dv = meanDiff(old.state().vapour(), fresh.state().vapour());
        double dc = meanDiff(old.state().cloud(), fresh.state().cloud());
        double v = meanDiff(old.state().vapour(), new float[old.state().vapour().length]);
        LotrPort.LOG.info("[weather] run switch at +{} ticks: vapour moves {} (of a mean {}), cloud {}; {} runs, {} and"
                + " {} storms", run, dv, v, dc, runs.size(), old.storms().size(), fresh.storms().size());
        helper.assertTrue(old.storms().size() == fresh.storms().size(), "the storms didn't carry over: "
                + old.storms().size() + " " + fresh.storms().size());
        helper.succeed();
    }

    private static double meanDiff(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += Math.abs(a[i] - b[i]);
        }
        return a.length == 0 ? 0 : sum / a.length;
    }

    /** A state written as the save writes it and read back goes on exactly as the live model. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 8000)
    public static void savedWeatherGoesOnExactly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long st = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().stepTicks;
        long t0 = Math.floorDiv(level.getGameTime(), st) * st;
        WeatherSim a = WeatherTests.sim(helper);
        a.setTicks(t0);
        Weathers.advance(a, level, t0 + 12000);
        WeatherSim b = WeatherTests.sim(helper);
        b.restore(WeatherState.read(WeatherState.write(a.state())));
        Weathers.advance(a, level, t0 + 24000);
        Weathers.advance(b, level, t0 + 24000);
        same(helper, a.state(), b.state());
        helper.succeed();
    }

    /** The clock: across a day time jump, the ticks before keep their day time and the ticks after get the new one. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 200)
    public static void theClockRemembersTimeJumps(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel level = server.overworld(); // the clock is the overworld's
        WorldClock.sync(server);
        long g = level.getGameTime();
        long before = level.getDayTime();
        long earlier = WorldClock.dayTimeAt(server, g - 500);
        server.overworld().setDayTime(before + 50_000);
        WorldClock.sync(server);
        long after = WorldClock.dayTimeAt(server, g);
        long stillEarlier = WorldClock.dayTimeAt(server, g - 500);
        server.overworld().setDayTime(before); // put the date back for the other tests
        WorldClock.sync(server);
        helper.assertTrue(after == before + 50_000, "the jump isn't known: " + after + " for " + (before + 50_000)
                + " at " + g + ", anchors " + WorldClock.get(server).chronology().anchors());
        helper.assertTrue(stillEarlier == earlier, "the past moved: " + stillEarlier + " was " + earlier);
        helper.succeed();
    }

    private static void same(GameTestHelper helper, WeatherSim.State a, WeatherSim.State b) {
        helper.assertTrue(a.ticks() == b.ticks(), "clocks differ: " + a.ticks() + " " + b.ticks());
        helper.assertTrue(a.nextId() == b.nextId() && a.darkness() == b.darkness(), "counters differ");
        helper.assertTrue(Arrays.equals(a.vapour(), b.vapour()), "vapour differs");
        helper.assertTrue(Arrays.equals(a.cloud(), b.cloud()), "cloud differs");
        helper.assertTrue(Arrays.equals(a.lift(), b.lift()), "rising air differs");
        helper.assertTrue(Arrays.equals(a.ash(), b.ash()), "ash differs");
        helper.assertTrue(Arrays.equals(a.rain(), b.rain()), "rain differs");
        helper.assertTrue(a.storms().size() == b.storms().size(), "storm counts differ: " + a.storms().size() + " "
                + b.storms().size());
        for (int i = 0; i < a.storms().size(); i++) {
            Storm x = a.storms().get(i);
            Storm y = b.storms().get(i);
            helper.assertTrue(x.id == y.id && x.x == y.x && x.z == y.z && x.depth == y.depth && x.age == y.age
                    && x.radius == y.radius, "storm " + i + " differs");
        }
    }
}
