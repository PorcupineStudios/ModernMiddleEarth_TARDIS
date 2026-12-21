package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.fauna.Fauna;
import com.porcupinestudios.stormlight.entity.fauna.ScentTrails;
import com.porcupinestudios.stormlight.entity.fauna.Whitespine;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Whitespines' done-when (docs/plans/roshar-fauna.md, Whitespines): a den spawns as one pack under one leader; the
 * pack's daring rises with its size against an armed, armoured player (flee, stalk, harass, assault); scent carries
 * further downwind; a blow on one brings the whole pack; they keep together roaming and lie up in a ring at the den
 * with one on watch; a penned one goes dormant in its shell and water wakes it; tusks break off in wounds and come
 * out when the wound ends.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WhitespineTests {
    private WhitespineTests() {}

    private static void floor(GameTestHelper helper, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    /** A den of {@code n} (as a natural group spawn hands them out: one den, one leader), each at scale 1. */
    private static List<Whitespine> den(GameTestHelper helper, int n, BlockPos at, boolean steady) {
        List<Whitespine> out = new ArrayList<>();
        Whitespine.DenGroup group = null;
        for (int i = 0; i < n; i++) {
            BlockPos p = at.offset((i % 3) * 3 - 3, 0, (i / 3) * 3);
            Whitespine w = helper.spawn(Fauna.WHITESPINE.get(), p);
            var data = w.finalizeSpawn(helper.getLevel(), helper.getLevel().getCurrentDifficultyAt(w.blockPosition()),
                    MobSpawnType.SPAWN_EGG, group);
            group = (Whitespine.DenGroup) data;
            w.getAttribute(Attributes.SCALE).setBaseValue(1.0);
            w.setHealth(w.getMaxHealth());
            if (steady) {
                // the reckoning without the world's moods (night, hunger, the den, a storm) in it
                for (String k : new String[] {"night_boldness", "den_boldness", "storm_boldness"}) {
                    w.tune(k, 1);
                }
                w.tune("hunger_boldness", 0);
            }
            out.add(w);
        }
        return out;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aDenSpawnsAsOnePackUnderOneLeader(GameTestHelper helper) {
        floor(helper, 0, 0, 12, 12);
        List<Whitespine> den = den(helper, 3, new BlockPos(6, 2, 4), false);
        helper.succeedWhen(() -> {
            Whitespine l = den.get(0).leader();
            helper.assertTrue(l != null, "no leader");
            for (Whitespine w : den) {
                helper.assertTrue(w.leader() == l, "two leaders in one den");
                helper.assertTrue(w.den() != null && w.den().equals(l.den()), "two dens in one pack");
            }
            helper.assertTrue(l.pack().size() == 3, "pack of " + l.pack().size());
            helper.assertTrue(den.get(0).getMaxHealth() == 50f, "whitespine health " + den.get(0).getMaxHealth());
        });
    }

    /**
     * Against one player in iron (armour 15, a sword's 6 attack): one whitespine only stalks, two or three harass,
     * four or more attack outright; against the same player unarmed one alone already harasses; the lowest band flees.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aBiggerPackDaresMore(GameTestHelper helper) {
        floor(helper, 0, 0, 14, 14);
        Player armed = helper.makeMockPlayer(GameType.SURVIVAL);
        armed.getAttribute(Attributes.ARMOR).setBaseValue(15);
        armed.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6);
        armed.moveTo(helper.absoluteVec(new Vec3(7, 2, 40)));
        Player bare = helper.makeMockPlayer(GameType.SURVIVAL);
        bare.moveTo(helper.absoluteVec(new Vec3(7, 2, 40)));
        List<Whitespine> den = den(helper, 5, new BlockPos(7, 2, 3), true);
        Whitespine.Mood[] want = {Whitespine.Mood.STALK, Whitespine.Mood.HARASS, Whitespine.Mood.HARASS,
                Whitespine.Mood.ASSAULT, Whitespine.Mood.ASSAULT};
        helper.runAfterDelay(2, () -> {
            Whitespine l = den.get(0);
            double last = 0;
            // the others step out of the fight one by one: the rally only counts those within reach
            for (int n = 5; n >= 1; n--) {
                double r = l.ratioAgainst(armed);
                helper.assertTrue(l.moodFor(r) == want[n - 1],
                        n + " whitespines against an armed player: " + l.moodFor(r) + " (ratio " + r + ")");
                helper.assertTrue(last == 0 || r < last, "a smaller pack should dare less");
                last = r;
                if (n > 1) {
                    den.get(n - 1).discard();
                }
            }
            helper.assertTrue(l.moodFor(0.2) == Whitespine.Mood.FLEE, "the flee band");
            helper.assertTrue(l.moodFor(l.ratioAgainst(bare)) == Whitespine.Mood.HARASS,
                    "one alone against an unarmed player: " + l.moodFor(l.ratioAgainst(bare)));
            helper.succeed();
        });
    }

    /** The wind carries a scent: smelt further downwind of the mark than upwind, as far as the range in still air. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void scentCarriesDownwind(GameTestHelper helper) {
        double still = ScentTrails.reach(24, 0.8, 8, 0, 0, 10, 0);
        double down = ScentTrails.reach(24, 0.8, 8, 8, 0, 10, 0);   // wind blowing east, the sniffer east of the mark
        double up = ScentTrails.reach(24, 0.8, 8, 8, 0, -10, 0);
        double side = ScentTrails.reach(24, 0.8, 8, 8, 0, 0, 10);
        helper.assertTrue(still == 24, "still air " + still);
        helper.assertTrue(down > 40 && up < 8, "downwind " + down + ", upwind " + up);
        helper.assertTrue(Math.abs(side - 24) < 1e-6, "across the wind " + side);
        helper.succeed();
    }

    /** A blow on one brings the whole den down on whoever struck it. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void hittingOneBringsThePack(GameTestHelper helper) {
        floor(helper, 0, 0, 14, 14);
        List<Whitespine> den = den(helper, 3, new BlockPos(7, 2, 4), false);
        Player p = helper.makeMockPlayer(GameType.SURVIVAL);
        p.moveTo(helper.absoluteVec(new Vec3(7, 2, 12)));
        helper.runAfterDelay(2, () -> den.get(2).hurt(p.damageSources().playerAttack(p), 2f));
        helper.succeedWhen(() -> {
            for (Whitespine w : den) {
                helper.assertTrue(w.getTarget() == p, "a packmate didn't turn on the attacker");
            }
            helper.assertTrue(den.get(0).mood() != Whitespine.Mood.CALM, "the pack stayed calm");
        });
    }

    /**
     * Roaming round the den (the leader waypoint to waypoint, the rest in a column behind, waiting for stragglers),
     * the pack never strays apart: no two more than 14 blocks apart in 30 seconds, and the leader does get about.
     */
    @GameTest(template = "chasm", timeoutTicks = 700)
    public static void thePackKeepsTogetherRoaming(GameTestHelper helper) {
        floor(helper, 0, 0, 21, 35);
        List<Whitespine> den = den(helper, 4, new BlockPos(11, 2, 16), false);
        for (Whitespine w : den) {
            w.tune("roam_radius", 8);
            w.tune("roam_pause", 20);
            w.tune("rest_at_night", 0);
            w.tune("pen_ticks", 1e9);
        }
        Vec3 start = den.get(0).position();
        double[] worst = {0};
        double[] went = {0};
        helper.onEachTick(() -> {
            for (Whitespine a : den) {
                for (Whitespine b : den) {
                    worst[0] = Math.max(worst[0], a.distanceTo(b));
                }
            }
            went[0] = Math.max(went[0], den.get(0).position().distanceTo(start));
        });
        helper.runAtTickTime(600, () -> {
            helper.assertTrue(worst[0] < 14, "the pack spread " + worst[0] + " blocks apart");
            helper.assertTrue(went[0] > 3, "the leader never roamed (" + went[0] + ")");
            helper.succeed();
        });
    }

    /** Resting, they lie in a ring round the den, all but the one on watch. */
    @GameTest(template = "chasm", timeoutTicks = 500)
    public static void theyLieUpInARingAtTheDen(GameTestHelper helper) {
        floor(helper, 0, 0, 21, 35);
        List<Whitespine> den = den(helper, 3, new BlockPos(11, 2, 8), false);
        for (Whitespine w : den) {
            w.tune("rest_always", 1);
            w.tune("pen_ticks", 1e9);
        }
        // they wandered off from the den: here, 10 blocks south of it
        for (int i = 0; i < den.size(); i++) {
            den.get(i).moveTo(helper.absoluteVec(new Vec3(8 + i * 3, 2, 20)));
        }
        helper.succeedWhen(() -> {
            Vec3 c = Vec3.atBottomCenterOf(den.get(0).den());
            int down = 0;
            for (Whitespine w : den) {
                helper.assertTrue(w.position().distanceTo(c) < 6.5, "one isn't at the den: " + w.position().distanceTo(c));
                if (w.rig().seated()) {
                    down++;
                }
            }
            StringBuilder why = new StringBuilder();
            for (Whitespine w : den) {
                why.append(String.format(" [spot %.2f, watch %s, goals %s]", Math.sqrt(w.distanceToSqr(w.denSpot(4.0))),
                        w.onWatch(), w.goalsRunning()));
            }
            helper.assertTrue(down == den.size() - 1, down + " lying down (one should watch)" + why);
        });
    }

    /** Penned in, it goes dormant (its crystal shell, armour); water on it washes the shell off and wakes it. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aPennedWhitespineGoesDormantAndWaterWakesIt(GameTestHelper helper) {
        floor(helper, 0, 0, 12, 12);
        for (int x = 2; x <= 10; x++) {
            for (int z = 2; z <= 10; z++) {
                if (x == 2 || x == 10 || z == 2 || z == 10) {
                    for (int y = 2; y <= 3; y++) {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                    }
                }
            }
        }
        Whitespine w = den(helper, 1, new BlockPos(9, 2, 6), false).get(0);
        w.moveTo(helper.absoluteVec(new Vec3(6.5, 2, 6.5)));
        w.tune("pen_ticks", 100);
        w.tune("rest_at_night", 0);
        double armour = w.getAttributeValue(Attributes.ARMOR);
        boolean[] slept = {false};
        long[] when = {0};
        BlockPos[] where = {null};
        helper.onEachTick(() -> {
            if (!slept[0] && w.dormant()) {
                slept[0] = true;
                when[0] = helper.getTick();
                helper.assertTrue(w.getAttributeValue(Attributes.ARMOR) > armour, "no shell's armour");
                helper.assertTrue(w.isNoAi() && MobVariants.get(w).frozen() && w.rig().frozen(),
                        "the crystal shell didn't freeze it");
                BlockPos at = w.blockPosition();
                where[0] = at;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        helper.getLevel().setBlockAndUpdate(at.offset(dx, 0, dz), Blocks.WATER.defaultBlockState());
                    }
                }
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(slept[0], "it never went dormant");
            helper.assertTrue(!w.dormant(), "water didn't wake it (dormant at tick " + when[0] + ", in water "
                    + w.isInWater() + ", block " + helper.getLevel().getBlockState(w.blockPosition()) + ", water put at " + where[0] + ", it's at "
                    + w.blockPosition() + ")");
            helper.assertTrue(w.getAttributeValue(Attributes.ARMOR) == armour, "the shell's armour stayed");
            helper.assertTrue(!w.isNoAi() && !w.rig().frozen(), "still frozen after waking");
        });
    }

    /** Calm, it stands upright on its hind legs; with prey close it drops onto all six to charge. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void itWalksUprightAndDropsToSixToCharge(GameTestHelper helper) {
        floor(helper, 0, 0, 12, 12);
        Whitespine w = den(helper, 1, new BlockPos(6, 2, 6), false).get(0);
        w.tune("rest_at_night", 0);
        helper.runAtTickTime(30, () -> {
            helper.assertTrue(Whitespine.UPRIGHT.equals(w.rig().stance()), "not upright when calm: " + w.rig().stance());
            helper.assertTrue(!w.wantsAllSix(), "calm, yet it wants all six");
            Sheep sheep = helper.spawnWithNoFreeWill(EntityType.SHEEP, new BlockPos(9, 2, 6));
            w.setTarget(sheep);
        });
        helper.runAtTickTime(40, () -> {
            helper.assertTrue(w.onAllSix(), "it didn't drop onto all six with prey close");
            helper.succeed();
        });
    }

    /** The crystal variant holds any mob still: no AI, no movement, until it is cleared. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void theCrystalVariantFreezesAnyMob(GameTestHelper helper) {
        floor(helper, 0, 0, 6, 6);
        Cow cow = helper.spawn(EntityType.COW, new BlockPos(3, 2, 3));
        helper.runAtTickTime(5, () -> {
            helper.assertTrue(MobVariants.apply(cow, Whitespine.CRYSTAL, 7), "crystal didn't apply to a cow");
            helper.assertTrue(cow.isNoAi() && MobVariants.get(cow).frozen(), "the cow isn't frozen");
        });
        Vec3[] at = {null};
        helper.runAtTickTime(10, () -> at[0] = cow.position());
        helper.runAtTickTime(50, () -> {
            helper.assertTrue(cow.position().distanceTo(at[0]) < 0.01, "a frozen cow moved");
            MobVariants.clear(cow);
            helper.assertTrue(!cow.isNoAi() && !MobVariants.get(cow).frozen(), "clearing didn't free it");
            helper.succeed();
        });
    }

    /** A tusk breaks off in a wound (and the wound deepens with a second); when it ends, both tusks drop out. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void tusksBreakOffInTheWound(GameTestHelper helper) {
        floor(helper, 0, 0, 10, 10);
        Whitespine w = den(helper, 1, new BlockPos(3, 2, 3), false).get(0);
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(7, 2, 7));
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(w.tusks() == 4, "tusks " + w.tusks());
            w.breakTusk(pig);
            helper.assertTrue(w.tusks() == 3, "a tusk didn't break off: " + w.tusks());
            helper.assertTrue(pig.hasEffect(Fauna.TUSK_WOUND), "no wound");
            w.breakTusk(pig);
            helper.assertTrue(w.tusks() == 2 && pig.getEffect(Fauna.TUSK_WOUND).getAmplifier() == 1,
                    "the second tusk didn't deepen the wound");
            pig.removeEffect(Fauna.TUSK_WOUND);
            AABB near = new AABB(pig.blockPosition()).inflate(2);
            int tusks = helper.getLevel().getEntitiesOfClass(ItemEntity.class, near,
                    i -> i.getItem().is(Fauna.WHITESPINE_TUSK.get())).stream().mapToInt(i -> i.getItem().getCount()).sum();
            helper.assertTrue(tusks == 2, "tusks out of the wound: " + tusks);
            helper.succeed();
        });
    }
}
