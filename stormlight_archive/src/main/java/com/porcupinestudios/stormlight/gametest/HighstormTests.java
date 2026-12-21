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

    /**
     * Shelter is about the east (docs/plans/highstorm-gameplay.md): open ground is fully exposed; a wall two blocks
     * high and five wide to the east is a lee (a lone pillar isn't: the wind wraps round it); the same wall to the west is no help; a roof with its east side open still lets the
     * storm in; under rock with no open sky within reach east, nothing comes.
     */
    @GameTest(template = "empty", skyAccess = true, batch = "shelter_east")
    public static void shelterIsAboutTheEast(GameTestHelper helper) {
        var level = helper.getLevel();
        ShelterTests.ground(helper); // clears what other tests left standing round the plot: it would shelter it
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos at = new BlockPos(3, 2, 3);
        player.moveTo(helper.absoluteVec(at.getCenter()).add(0, -0.5, 0));
        double open = Highstorms.exposure(level, player);
        helper.assertTrue(open > 0.99, "open ground isn't fully exposed: " + open);
        for (int dz = -2; dz <= 2; dz++) {
            helper.setBlock(at.east(2).south(dz), Blocks.STONE);
            helper.setBlock(at.above().east(2).south(dz), Blocks.STONE);
        }
        helper.assertTrue(!Highstorms.exposed(level, player), "a wall east of the player doesn't shelter: "
                + Highstorms.exposure(level, player));
        for (int dz = -2; dz <= 2; dz++) {
            helper.setBlock(at.east(2).south(dz), Blocks.AIR);
            helper.setBlock(at.above().east(2).south(dz), Blocks.AIR);
        }
        helper.setBlock(at.west(2), Blocks.STONE);
        helper.setBlock(at.above().west(2), Blocks.STONE);
        helper.assertTrue(Highstorms.exposure(level, player) > 0.99, "a wall on the lee side shelters");
        for (int dx = -2; dx <= 1; dx++) { // a roof, open to the east beyond it
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(at.offset(dx, 2, dz), Blocks.STONE);
            }
        }
        double roofed = Highstorms.exposure(level, player);
        helper.assertTrue(roofed > 0.7, "a roof open to the east keeps the storm off: " + roofed);
        for (int dx = -2; dx <= 6; dx++) { // a low cave: rock over everything within reach east
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(at.offset(dx, 2, dz), Blocks.STONE);
                helper.setBlock(at.offset(dx, 3, dz), Blocks.STONE);
                helper.setBlock(at.offset(dx, 4, dz), Blocks.STONE);
                helper.setBlock(at.offset(dx, 5, dz), Blocks.STONE);
                helper.setBlock(at.offset(dx, 6, dz), Blocks.STONE);
                helper.setBlock(at.offset(dx, 7, dz), Blocks.STONE);
            }
        }
        helper.assertTrue(Highstorms.exposure(level, player) == 0, "deep under rock the storm still comes: "
                + Highstorms.exposure(level, player));
        for (long t = 0; t < 400; t += 7) {
            double g = Highstorms.gust(t, 10, 20);
            helper.assertTrue(g >= Highstorms.settings().gustMin() - 1e-9 && g <= Highstorms.settings().gustMax() + 1e-9,
                    "a gust out of range: " + g);
        }
        helper.succeed();
    }

    /** Debris on the wind hits a creature in its way and hurts it; it is gone after. */
    @GameTest(template = "empty", skyAccess = true, timeoutTicks = 60)
    public static void debrisOnTheWindHurts(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos at = new BlockPos(1, 2, 2);
        var pig = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.PIG, at);
        float before = pig.getHealth();
        var debris = com.porcupinestudios.stormlight.entity.SAEntities.STORM_DEBRIS.get().create(level);
        var from = helper.absoluteVec(at.east(3).getCenter()).add(0, 0.6, 0);
        debris.moveTo(from.x, from.y, from.z, 0, 0);
        debris.setDeltaMovement(-1.4, 0, 0);
        debris.setDamage(2);
        level.addFreshEntity(debris);
        helper.succeedWhen(() -> {
            helper.assertTrue(pig.getHealth() < before, "the debris didn't hurt the pig");
            helper.assertTrue(debris.isRemoved(), "the debris is still flying");
        });
    }

    /**
     * Jellas, hinge trees, stumpweight and scalespray fold their leaves for a highstorm: shut in the lead-up and
     * while the storm is on, open a day before and a day after (block/StormFoldingLeavesBlock).
     */
    @GameTest(template = "empty")
    public static void leavesFoldForAHighstorm(GameTestHelper helper) {
        WeatherSettings s = settings(helper);
        WeatherMap map = RosharWeather.map();
        Highstorms.Settings h = Highstorms.settings();
        double a = StormWalls.arrival(s, map, SEED, 3, 0, 0);
        helper.assertTrue(!Double.isNaN(a), "wall 3 doesn't reach Kholinar");
        java.util.function.DoubleFunction<Boolean> folded = t ->
                com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.foldFor(StormWalls.at(s, map, SEED, 0, 0, t), h);
        helper.assertFalse(folded.apply(a - 24000), "leaves folded a day before the storm");
        helper.assertTrue(folded.apply(a - h.foldLeadTicks() / 2), "leaves still open just before the wall");
        helper.assertTrue(folded.apply(a + 200), "leaves open while the wall passes");
        helper.assertFalse(folded.apply(a + 24000), "leaves still folded a day after the storm");
        var leaves = com.porcupinestudios.stormlight.SAContent.JELLA_LEAVES_GOLD.get().defaultBlockState();
        helper.assertTrue(leaves.hasProperty(com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.FOLDED)
                && !leaves.getValue(com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.FOLDED), "jella leaves start open");
        helper.assertTrue(com.porcupinestudios.stormlight.SAContent.MARKEL_LEAVES.get().defaultBlockState()
                .hasProperty(com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.FOLDED), "markel leaves don't close for storms");
        helper.assertTrue(com.porcupinestudios.stormlight.SAContent.SNARLBRUSH.get().defaultBlockState()
                .hasProperty(com.porcupinestudios.stormlight.block.WettingPlantBlock.WET), "snarlbrush can't green when wet");
        BlockPos bush = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.getLevel().setBlock(bush.below(), Blocks.STONE.defaultBlockState(), 2);
        helper.getLevel().setBlock(bush, com.porcupinestudios.stormlight.SAContent.SNARLBRUSH.get().defaultBlockState(), 2);
        com.porcupinestudios.stormlight.block.WettingPlantBlock.wet(helper.getLevel(), bush, helper.getLevel().getBlockState(bush));
        helper.assertTrue(helper.getLevel().getBlockState(bush).getValue(com.porcupinestudios.stormlight.block.WettingPlantBlock.WET),
                "water didn't green the snarlbrush");
        helper.succeed();
    }

    /**
     * A hinge tree lies down whole to the west for a storm and stands again after (block/HingeFootBlock), and won't
     * swing into rock.
     */
    @GameTest(template = "empty")
    public static void hingeTreesLieDownForAStorm(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos foot = helper.absolutePos(new BlockPos(8, 2, 3));
        var log = com.porcupinestudios.stormlight.SAContent.HINGETREE_LOG.get();
        var leaf = com.porcupinestudios.stormlight.SAContent.HINGETREE_FRONDS.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT, true);
        for (int z = -3; z <= 3; z++) {
            for (int i = 0; i <= 9; i++) {
                level.setBlock(foot.offset(-i, -1, z), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        level.setBlock(foot, com.porcupinestudios.stormlight.SAContent.HINGETREE_FOOT.get().defaultBlockState(), 2);
        com.porcupinestudios.stormlight.world.HingeTreeShape.of(foot, net.minecraft.core.Direction.UP, 4, log.defaultBlockState(), leaf)
                .forEach((p, st) -> level.setBlock(p, st, 2));
        helper.assertTrue(com.porcupinestudios.stormlight.block.HingeFootBlock.swing(level, foot,
                net.minecraft.core.Direction.UP, net.minecraft.core.Direction.WEST, true), "the tree didn't lie down");
        for (int i = 1; i <= 4; i++) {
            helper.assertTrue(level.getBlockState(foot.west(i)).is(log), "no trunk lying west at " + i);
            helper.assertFalse(level.getBlockState(foot.above(i)).is(log), "trunk still standing at " + i);
        }
        helper.assertTrue(level.getBlockState(foot.west(5)).is(leaf.getBlock())
                && level.getBlockState(foot.west(5)).getValue(com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.FOLDED),
                "no folded crown at the trunk's end");
        helper.assertTrue(com.porcupinestudios.stormlight.block.HingeFootBlock.swing(level, foot,
                net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.UP, false), "the tree didn't stand again");
        helper.assertTrue(level.getBlockState(foot.above(4)).is(log) && !level.getBlockState(foot.west(2)).is(log), "the tree isn't standing");
        level.setBlock(foot.west(3), Blocks.STONE.defaultBlockState(), 2);
        helper.assertFalse(com.porcupinestudios.stormlight.block.HingeFootBlock.swing(level, foot,
                net.minecraft.core.Direction.UP, net.minecraft.core.Direction.WEST, true), "the tree swung into rock");
        helper.succeed();
    }

    /** Scalespray draws its crown into the trunk for a storm, shrinking to half height, and grows back after. */
    @GameTest(template = "empty")
    public static void scalesprayShrinksForAStorm(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos foot = helper.absolutePos(new BlockPos(4, 2, 4));
        var log = com.porcupinestudios.stormlight.SAContent.SCALESPRAY_LOG.get();
        var frond = com.porcupinestudios.stormlight.SAContent.SCALESPRAY_FRONDS.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT, true);
        // the test's ceiling of barriers sits low: clear the air the tree needs
        for (BlockPos p : BlockPos.betweenClosed(foot.offset(-3, 0, -3), foot.offset(3, 10, 3))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        }
        for (int i = 0; i < 8; i++) {
            level.setBlock(foot.above(i), log.defaultBlockState(), 2);
        }
        BlockPos top = foot.above(7);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(top.offset(dx, 0, dz), frond, 2);
                }
            }
        }
        level.setBlock(top.offset(2, -1, 0), com.porcupinestudios.stormlight.SAContent.SCALESPRAY_FRUIT.get().defaultBlockState(), 2);
        int k = com.porcupinestudios.stormlight.block.ScalesprayLogBlock.draw(level, foot);
        helper.assertTrue(k == 4, "drew in " + k + " logs, not half of 8");
        helper.assertTrue(level.getBlockState(foot.above(3)).is(log) && !level.getBlockState(foot.above(4)).is(log), "trunk isn't half height");
        helper.assertTrue(level.getBlockState(top.offset(1, -4, 0)).is(frond.getBlock())
                && level.getBlockState(top.offset(1, -4, 0)).getValue(com.porcupinestudios.stormlight.block.StormFoldingLeavesBlock.FOLDED),
                "the crown didn't come down folded: " + level.getBlockState(top.offset(1, -4, 0)));
        helper.assertTrue(level.getBlockState(top.offset(2, -5, 0)).is(com.porcupinestudios.stormlight.SAContent.SCALESPRAY_FRUIT.get()),
                "the fruit didn't come down with the crown");
        helper.assertTrue(com.porcupinestudios.stormlight.block.ScalesprayLogBlock.open(level, foot, k), "the tree didn't open");
        helper.assertTrue(level.getBlockState(top).is(log) && level.getBlockState(top.east()).is(frond.getBlock()), "the tree isn't whole again");
        helper.succeed();
    }
}
