package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.StormWalls;
import com.porcupinestudios.ringbearer.api.weather.WeatherMap;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.Highstorms;
import com.porcupinestudios.stormlight.weather.RosharWeather;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Phase 3's done-when (docs/plans/stormlight-archive.md): a highstorm crosses Roshar from east to west, on Roshar's
 * schedule, and charges spheres left out under the open sky (not those under rock); a wall to the east shelters.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HighstormTests {
    private static final long SEED = 12345L;

    private HighstormTests() {}

    /** The storm walls' settings are Roshar's and they reach from the Origin past Shinovar. */
    private static WeatherSettings settings(GameTestHelper helper) {
        WeatherSettings s = RosharWeather.settings();
        helper.assertTrue(s.stormWalls != null, "Roshar's weather settings have no storm_walls");
        return s;
    }

    /**
     * A highstorm crosses Roshar east to west: its wall reaches the Storm Barrens, then Kholinar, then Shinovar, each
     * after the distance at the wall's speed; while it passes Kholinar the wind there blows hard from the east, with
     * heavy rain and thunder, and Shinovar (sheltered, far behind) has nothing yet; a day later Kholinar is clear.
     */
    @GameTest(template = "empty")
    public static void aHighstormCrossesRosharEastToWest(GameTestHelper helper) {
        WeatherSettings s = settings(helper);
        WeatherMap map = RosharWeather.map();
        StormWalls.Settings w = s.stormWalls;
        double v = w.blocksPerTick(s);
        long k = 7;
        double barrens = StormWalls.arrival(s, map, SEED, k, 15000, 0);
        double kholinar = StormWalls.arrival(s, map, SEED, k, 0, 0);
        double shinovar = StormWalls.arrival(s, map, SEED, k, -62000, 0);
        helper.assertTrue(barrens < kholinar && kholinar < shinovar, "the wall doesn't come from the east: " + barrens
                + ", " + kholinar + ", " + shinovar);
        double slack = 2 * w.bendBlocks() / v;
        helper.assertTrue(Math.abs(kholinar - barrens - 15000 / v) < slack, "Storm Barrens to Kholinar took "
                + (kholinar - barrens) + " ticks, not about " + 15000 / v);
        helper.assertTrue(Math.abs(shinovar - kholinar - 62000 / v) < slack, "Kholinar to Shinovar took "
                + (shinovar - kholinar) + " ticks, not about " + 62000 / v);
        // while the wall passes Kholinar
        double t = kholinar + 60;
        List<StormWalls.Passage> here = StormWalls.at(s, map, SEED, 0, 0, t);
        helper.assertTrue(!here.isEmpty() && here.get(0).intensity() > 0.7, "no storm at Kholinar as the wall passes: "
                + here);
        LocalWeather calm = new LocalWeather(0, 0, 2, 0, 0.2f, 22, 0, 0, 0, 0);
        LocalWeather storm = StormWalls.apply(w, here.get(0), calm);
        helper.assertTrue(storm.windU() < -30 && storm.rain() > 20 && storm.thunder() > 0.5 && storm.raining(s),
                "the wall at Kholinar isn't a storm from the east: " + storm);
        helper.assertTrue(StormWalls.at(s, map, SEED, -62000, 0, t).stream().allMatch(p -> p.intensity() == 0),
                "Shinovar has the storm while it passes Kholinar");
        helper.assertTrue(w.shelterOf("shinovar") < 0.3, "Shinovar isn't sheltered");
        // just ahead of the wall the next one is seen coming
        List<StormWalls.Passage> west = StormWalls.at(s, map, SEED, -1000, 0, t);
        helper.assertTrue(west.stream().anyMatch(p -> p.intensity() == 0 && p.distance() > 0 && p.distance() < 1500),
                "a place 1000 blocks west doesn't see the wall coming: " + west);
        // a day after, Kholinar is clear of this one
        helper.assertTrue(StormWalls.at(s, map, SEED, 0, 0, kholinar + 24000).stream()
                .noneMatch(p -> p.index() == k), "the storm hasn't passed Kholinar after a day");
        helper.succeed();
    }

    /** Highstorms come every few days (period_days, give or take jitter_days), never two at once at a place. */
    @GameTest(template = "empty")
    public static void highstormsComeEveryFewDays(GameTestHelper helper) {
        WeatherSettings s = settings(helper);
        WeatherMap map = RosharWeather.map();
        StormWalls.Settings w = s.stormWalls;
        double period = w.periodDays() * 24000;
        double last = Double.NaN;
        double sum = 0;
        int gaps = 0;
        for (long k = 0; k < 40; k++) {
            double a = StormWalls.arrival(s, map, SEED, k, 0, 0);
            if (!Double.isNaN(last)) {
                double gap = a - last;
                helper.assertTrue(gap > period - 2 * w.jitterDays() * 24000 - 1, "two highstorms " + gap + " ticks apart");
                sum += gap;
                gaps++;
            }
            last = a;
        }
        helper.assertTrue(Math.abs(sum / gaps - period) < 0.1 * period, "highstorms every " + sum / gaps
                + " ticks on average, not " + period);
        double[] next = StormWalls.next(s, map, SEED, 0, 0, 100000);
        helper.assertTrue(next != null && next[1] > 100000 && next[1] - 100000 < period + 2 * w.jitterDays() * 24000,
                "the next highstorm after tick 100000: " + java.util.Arrays.toString(next));
        helper.succeed();
    }

    /**
     * The storm charges spheres left out: as a highstorm's wall passes Kholinar (Roshar's schedule), a sphere lying
     * under the open sky is infused and glows for sphere_hold_days; one under a roof stays dun; before the wall
     * comes, nothing charges. A wall sent by a command (an op's highstorm) comes the same way, from where it was sent.
     */
    @GameTest(template = "empty", skyAccess = true)
    public static void aHighstormChargesSpheresLeftOut(GameTestHelper helper) {
        WeatherSettings s = settings(helper);
        WeatherMap map = RosharWeather.map();
        ServerLevel level = helper.getLevel();
        double kholinar = StormWalls.arrival(s, map, SEED, 9, 0, 0);
        StormWalls.Passage before = first(StormWalls.at(s, map, SEED, 0, 0, kholinar - 200));
        StormWalls.Passage during = first(StormWalls.at(s, map, SEED, 0, 0, kholinar + 200));
        helper.assertTrue(during != null && during.intensity() > 0.5, "no storm at Kholinar after the wall: " + during);
        BlockPos open = new BlockPos(1, 2, 1);
        BlockPos roofed = new BlockPos(3, 2, 1);
        helper.setBlock(roofed.above(2), Blocks.STONE);
        ItemEntity out = sphere(helper, open);
        ItemEntity under = sphere(helper, roofed);
        long now = level.getGameTime();
        helper.assertTrue(!Highstorms.charge(level, out, before) && !Highstorms.infused(out.getItem(), now),
                "a sphere charged before the wall came: " + before);
        helper.assertTrue(Highstorms.charge(level, out, during) && Highstorms.infused(out.getItem(), now),
                "the sphere left out wasn't charged");
        helper.assertTrue(Math.abs(Highstorms.charge(out.getItem(), now) - 1) < 1e-3, "not a full charge");
        long fades = now + Math.round(Highstorms.settings().sphereHoldDays() * 24000);
        helper.assertTrue(Highstorms.infused(out.getItem(), fades - 1) && !Highstorms.infused(out.getItem(), fades + 1),
                "the Stormlight doesn't run out after sphere_hold_days");
        helper.assertTrue(!Highstorms.charge(level, under, during) && !Highstorms.infused(under.getItem(), now),
                "a sphere under a roof was charged");
        // an op's highstorm, sent 400 blocks east of a place at tick 1000: there 400 / speed ticks later
        var sent = List.of(new StormWalls.Forced(1000, 400));
        double v = s.stormWalls.blocksPerTick(s);
        double t = 1000 + 400 / v + 300; // the front bends little this near where it was sent
        StormWalls.Passage op = StormWalls.at(s, map, SEED, 0, 0, t, sent).stream()
                .filter(p -> p.index() == StormWalls.FORCED_INDEX).findFirst().orElse(null);
        helper.assertTrue(op != null && op.intensity() > 0.5, "the highstorm sent didn't come: " + op);
        helper.assertTrue(StormWalls.at(s, map, SEED, 0, 0, 999, sent).stream()
                .noneMatch(p -> p.index() == StormWalls.FORCED_INDEX), "a highstorm sent at 1000 is seen at 999");
        helper.succeed();
    }

    private static StormWalls.Passage first(List<StormWalls.Passage> all) {
        return all.stream().filter(p -> p.intensity() > 0).findFirst().orElse(null);
    }

    private static ItemEntity sphere(GameTestHelper helper, BlockPos at) {
        var c = helper.absoluteVec(at.getCenter());
        return new ItemEntity(helper.getLevel(), c.x, c.y - 0.4, c.z, new ItemStack(Highstorms.SPHERE.get()));
    }

    /** A player out on open ground is in the storm; a block to the east at head height is a lee to shelter in. */
    @GameTest(template = "empty", skyAccess = true)
    public static void aWallToTheEastShelters(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos at = new BlockPos(1, 2, 1);
        player.moveTo(helper.absoluteVec(at.getCenter()).add(0, -0.5, 0));
        helper.assertTrue(Highstorms.exposed(helper.getLevel(), player), "a player on open ground isn't exposed");
        helper.setBlock(at.above().east(2), Blocks.STONE);
        helper.assertTrue(!Highstorms.exposed(helper.getLevel(), player), "a stone east of the player doesn't shelter");
        helper.setBlock(at.above().east(2), Blocks.AIR);
        helper.setBlock(at.above().west(2), Blocks.STONE);
        helper.assertTrue(Highstorms.exposed(helper.getLevel(), player), "a stone on the lee side shelters");
        helper.succeed();
    }
}
