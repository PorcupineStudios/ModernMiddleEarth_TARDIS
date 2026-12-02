package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.weather.Clock;
import com.porcupinestudios.lotrport.weather.Storm;
import com.porcupinestudios.lotrport.weather.WeatherHistory;
import com.porcupinestudios.lotrport.weather.WeatherSettings;
import com.porcupinestudios.lotrport.weather.WeatherSim;
import com.porcupinestudios.lotrport.weather.WeatherState;
import com.porcupinestudios.lotrport.weather.Weathers;
import java.util.Arrays;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Time travel and reloading (docs/plans/seasons.md, lotr/docs/weather.md): the weather is deterministic, so a
 * replay from a keyframe with the same commands gives the very same state as the model that was played, a saved
 * state goes on exactly as the live one does, and the clock gives the day time of any tick across a time jump.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WeatherReplayTests {
    private static final String EMPTY = "empty";

    private WeatherReplayTests() {}

    /** Five days played with a storm put in; rebuilt from the last keyframe: the same, bit for bit. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 20000)
    public static void weatherReplaysExactlyFromAKeyframe(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        WeatherSettings s = WeatherSettings.get();
        long st = s.stepTicks;
        long t0 = Math.floorDiv(level.getGameTime(), st) * st;
        WeatherSim live = WeatherTests.sim(helper);
        live.setTicks(t0);
        WeatherHistory hist = new WeatherHistory();
        live.quantize();
        hist.add(live.state(), s);
        WeatherSim.Command cmd = new WeatherSim.Command(t0 + 30000 + 7, "storm",
                new Storm(Storm.CYCLONE, 20000, -5000, 9000, 18, 0, 0, 1, 0, 0), 0, 0, 0);
        live.queue(cmd);
        long end = t0 + 5 * 24000; // keyframes fall every keyframe_days of game time
        Weathers.advance(live, level, end, hist);
        WeatherSim.State played = live.state();
        // the last keyframe before the end, and the command if it came after it
        WeatherSim.State key = hist.before(end - st);
        helper.assertTrue(key != null && key.ticks() > t0, "no keyframe after the start: " + hist.size());
        WeatherSim again = WeatherTests.sim(helper);
        again.restore(key);
        if (cmd.gameTime() > key.ticks()) {
            again.queue(cmd);
        }
        Weathers.advance(again, level, end, null);
        WeatherSim.State replayed = again.state();
        LotrPort.LOG.info("[weather] replay from the keyframe at +{} ticks over {} keyframes: {} and {} storms",
                key.ticks() - t0, hist.size(), played.storms().size(), replayed.storms().size());
        same(helper, played, replayed);
        helper.succeed();
    }

    /** A state written as the save writes it and read back goes on exactly as the live model. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 8000)
    public static void savedWeatherGoesOnExactly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long st = WeatherSettings.get().stepTicks;
        long t0 = Math.floorDiv(level.getGameTime(), st) * st;
        WeatherSim a = WeatherTests.sim(helper);
        a.setTicks(t0);
        Weathers.advance(a, level, t0 + 12000, null);
        WeatherSim b = WeatherTests.sim(helper);
        b.restore(WeatherState.read(WeatherState.write(a.state(), false)));
        Weathers.advance(a, level, t0 + 24000, null);
        Weathers.advance(b, level, t0 + 24000, null);
        same(helper, a.state(), b.state());
        helper.succeed();
    }

    /** The clock: across a day time jump, the ticks before keep their day time and the ticks after get the new one. */
    @GameTest(template = EMPTY, batch = "weather", timeoutTicks = 200)
    public static void theClockRemembersTimeJumps(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerLevel level = server.overworld(); // the clock is the overworld's
        Clock.sync(server);
        long g = level.getGameTime();
        long before = level.getDayTime();
        long earlier = Clock.dayTimeAt(server, g - 500);
        server.overworld().setDayTime(before + 50_000);
        Clock.sync(server);
        long after = Clock.dayTimeAt(server, g);
        long stillEarlier = Clock.dayTimeAt(server, g - 500);
        server.overworld().setDayTime(before); // put the date back for the other tests
        Clock.sync(server);
        helper.assertTrue(after == before + 50_000, "the jump isn't known: " + after + " for " + (before + 50_000)
                + " at " + g + ", marks " + Clock.describe());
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
