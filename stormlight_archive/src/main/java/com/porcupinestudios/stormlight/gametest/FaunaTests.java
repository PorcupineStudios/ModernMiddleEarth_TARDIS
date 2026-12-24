package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.ringbearer.api.rig.RigPart;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.fauna.Axehound;
import com.porcupinestudios.stormlight.entity.fauna.Chasmfiend;
import com.porcupinestudios.stormlight.entity.fauna.Fauna;
import com.porcupinestudios.stormlight.entity.fauna.Skyeel;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The fauna pass's done-when (docs/plans/roshar-fauna.md): axehounds form packs under the biggest; a chasmfiend in a
 * chasm braces its legs on the walls, topples when its legs are cut, and leaves a gemheart by its size; a skyeel
 * resting in a hollow refills its gas pouches.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FaunaTests {
    private FaunaTests() {}

    private static void floor(GameTestHelper helper, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    /**
     * Axehounds: stats from creature/axehound.json, meat but not wheat as food; three wild ones near each other make
     * one pack, led by the biggest.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void wildAxehoundsFormAPackUnderTheBiggest(GameTestHelper helper) {
        floor(helper, 0, 0, 8, 8);
        Axehound a = helper.spawn(Fauna.AXEHOUND.get(), new BlockPos(2, 2, 2));
        Axehound b = helper.spawn(Fauna.AXEHOUND.get(), new BlockPos(5, 2, 2));
        Axehound c = helper.spawn(Fauna.AXEHOUND.get(), new BlockPos(3, 2, 5));
        a.getAttribute(Attributes.SCALE).setBaseValue(1.0);
        b.getAttribute(Attributes.SCALE).setBaseValue(1.3);
        c.getAttribute(Attributes.SCALE).setBaseValue(1.1);
        helper.assertTrue(a.getMaxHealth() == 22f, "axehound health " + a.getMaxHealth());
        helper.assertTrue(a.isFood(new ItemStack(Items.BEEF)), "axehounds eat raw meat");
        helper.assertTrue(!a.isFood(new ItemStack(Items.WHEAT)), "axehounds don't eat wheat");
        helper.succeedWhen(() -> {
            for (Axehound h : List.of(a, b, c)) {
                helper.assertTrue(h.leader() == b, "the biggest should lead, not " + h.leader());
            }
            helper.assertTrue(b.pack().size() == 3, "pack of " + b.pack().size());
        });
    }

    /** A young chasmfiend walking a narrow chasm puts its legs up on the walls either side. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aChasmfiendBracesOnTheChasmWalls(GameTestHelper helper) {
        int half = 3;
        int cx = 8;
        for (int z = -6; z <= 22; z++) {
            for (int x = cx - half - 1; x <= cx + half + 1; x++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
            for (int y = 2; y <= 10; y++) {
                helper.setBlock(new BlockPos(cx - half - 1, y, z), Blocks.STONE);
                helper.setBlock(new BlockPos(cx + half + 1, y, z), Blocks.STONE);
            }
        }
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(cx, 2, 8));
        f.setSize(0.5);
        f.setNoAi(true);
        helper.succeedWhen(() -> helper.assertTrue(f.rig().rigState().braced() >= 4,
                "legs up on the walls: " + f.rig().rigState().braced()));
    }

    /**
     * Chasmfiends come in size classes (young, grown, elder, ancient: fauna/chasmfiend.json), the biggest well past the
     * old cap; one from an egg gets a size from the table; and its collision box is its core, so even an ancient fits
     * the narrowest chasm (8 blocks) while its legs and parts span far wider.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void chasmfiendsComeInManySizes(GameTestHelper helper) {
        floor(helper, -4, -4, 20, 20);
        var rnd = net.minecraft.util.RandomSource.create(7);
        int young = 0;
        int elder = 0;
        int ancient = 0;
        for (int i = 0; i < 2000; i++) {
            double s = Chasmfiend.rollSize(rnd);
            helper.assertTrue(s >= 0.45 && s <= 2.6, "size in the table: " + s);
            young += s < 0.75 ? 1 : 0;
            elder += s >= 1.3 && s <= 1.7 ? 1 : 0;
            ancient += s >= 2.0 ? 1 : 0;
        }
        helper.assertTrue(young > 400 && elder > 150 && ancient > 40 && ancient < 200,
                "young " + young + ", elder " + elder + ", ancient " + ancient);
        Chasmfiend egg = Fauna.CHASMFIEND.get().spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 4)),
                net.minecraft.world.entity.MobSpawnType.SPAWN_EGG);
        helper.assertTrue(egg != null && egg.getScale() >= 0.45 && egg.getScale() <= 2.6 && egg.getScale() != 1,
                "an egg's chasmfiend gets a size: " + (egg == null ? "none" : egg.getScale()));
        egg.setNoAi(true);
        Chasmfiend ancientOne = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(14, 2, 14));
        ancientOne.setNoAi(true);
        ancientOne.setSize(2.5);
        helper.assertTrue(ancientOne.getBbWidth() < 7, "an ancient's core fits a narrow chasm: " + ancientOne.getBbWidth());
        // health grows with its area, up to Minecraft's limit for max health (1024)
        helper.assertTrue(ancientOne.getMaxHealth() >= 1000, "an ancient's health grows: " + ancientOne.getMaxHealth());
        helper.runAfterDelay(5, () -> {
            float span = 0;
            for (PartEntity<?> p : ancientOne.rig().parts()) {
                if (p instanceof RigPart r && r.active()) {
                    span = (float) Math.max(span, Math.abs(r.getX() - ancientOne.getX()) + r.getBbWidth() / 2);
                    span = (float) Math.max(span, Math.abs(r.getZ() - ancientOne.getZ()) + r.getBbWidth() / 2);
                }
            }
            helper.assertTrue(span * 2 > ancientOne.getBbWidth() * 1.5, "its parts span past its core: " + span);
            helper.succeed();
        });
    }

    /*
     * Climbing tests use the "chasm" template (22 x 28 x 36, empty): the runner roofs every test with barriers at its
     * template's height, and "empty" is only 4 high, so a chasmfiend there hit the roof as soon as it rose.
     */

    /**
     * A chasmfiend smells bait 24 blocks off, so one test's fiend set out for another's. The bait tests run in batches of
     * their own, and first take away what earlier batches left lying near.
     */
    private static void clearOtherBait(GameTestHelper helper) {
        AABB near = new AABB(helper.absolutePos(new BlockPos(8, 2, 12))).inflate(64);
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, near).forEach(ItemEntity::discard);
    }

    /**
     * A chasm floor blocked by a rockfall too high to climb straight over (five blocks, for a young one that
     * climbs 2.5): a chasmfiend going for bait beyond it crawls along the
     * chasm wall sideways (rolled, its legs on the rock), over the rockfall, and back down to the floor past it.
     */
    @GameTest(template = "chasm", timeoutTicks = 900, batch = "chasmfiend_rockfall")
    public static void aChasmfiendCrawlsAlongTheWallPastARockfall(GameTestHelper helper) {
        clearOtherBait(helper);
        int cx = 8;
        int half = 4;
        for (int z = -2; z <= 28; z++) {
            for (int x = cx - half - 1; x <= cx + half + 1; x++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
            for (int y = 2; y <= 12; y++) {
                helper.setBlock(new BlockPos(cx - half - 1, y, z), Blocks.STONE);
                helper.setBlock(new BlockPos(cx + half + 1, y, z), Blocks.STONE);
            }
        }
        for (int z = 12; z <= 13; z++) { // the rockfall: wall to wall, five blocks high
            for (int x = cx - half; x <= cx + half; x++) {
                for (int y = 2; y <= 6; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(cx, 2, 3));
        f.setSize(0.5);
        BlockPos baitAt = new BlockPos(cx, 2, 24);
        ItemEntity bait = new ItemEntity(helper.getLevel(), helper.absolutePos(baitAt).getX() + 0.5,
                helper.absolutePos(baitAt).getY(), helper.absolutePos(baitAt).getZ() + 0.5, new ItemStack(Items.BEEF, 16));
        bait.setNeverPickUp();
        bait.setUnlimitedLifetime();
        helper.getLevel().addFreshEntity(bait);
        boolean[] crawled = new boolean[1];
        helper.onEachTick(() -> crawled[0] |= f.life() == Chasmfiend.Life.CRAWL);
        helper.succeedWhen(() -> {
            double z = f.getZ() - helper.absolutePos(BlockPos.ZERO).getZ();
            helper.assertTrue(crawled[0], "it never crawled (at z " + z + ", " + f.life() + "; " + f.crawlDebug() + ")");
            helper.assertTrue(z > 15 && f.life() == Chasmfiend.Life.PROWL && f.onGround(),
                    "past the rockfall and down: z " + z + ", " + f.life() + "; " + f.crawlDebug());
        });
    }

    /**
     * A wall across the chasm floor lower than it can climb over (two blocks, for a young one that steps 2.5): it goes
     * straight over, walking, without crawling along the chasm wall.
     */
    @GameTest(template = "chasm", timeoutTicks = 600, batch = "chasmfiend_low_wall")
    public static void aChasmfiendClimbsStraightOverALowWall(GameTestHelper helper) {
        clearOtherBait(helper);
        int cx = 8;
        int half = 4;
        for (int z = -2; z <= 28; z++) {
            for (int x = cx - half - 1; x <= cx + half + 1; x++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
            for (int y = 2; y <= 12; y++) {
                helper.setBlock(new BlockPos(cx - half - 1, y, z), Blocks.STONE);
                helper.setBlock(new BlockPos(cx + half + 1, y, z), Blocks.STONE);
            }
        }
        for (int z = 12; z <= 13; z++) { // the bump: wall to wall, two blocks high
            for (int x = cx - half; x <= cx + half; x++) {
                for (int y = 2; y <= 3; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(cx, 2, 8));
        f.setSize(0.5);
        // near, so it isn't drawn to a neighbouring test's items, but far enough past the bump that its jaws don't
        // reach the bait (and it stops to feed) while it is still on top of the bump: its neck curls forward over the
        // bump's far side now, so at 18 its jaws were already at the bait with its body at z 12
        BlockPos baitAt = new BlockPos(cx, 2, 24);
        ItemEntity bait = new ItemEntity(helper.getLevel(), helper.absolutePos(baitAt).getX() + 0.5,
                helper.absolutePos(baitAt).getY(), helper.absolutePos(baitAt).getZ() + 0.5, new ItemStack(Items.BEEF, 16));
        bait.setNeverPickUp();
        bait.setUnlimitedLifetime();
        helper.getLevel().addFreshEntity(bait);
        boolean[] crawled = new boolean[1];
        helper.onEachTick(() -> crawled[0] |= f.life() == Chasmfiend.Life.CRAWL);
        helper.succeedWhen(() -> {
            double z = f.getZ() - helper.absolutePos(BlockPos.ZERO).getZ();
            helper.assertFalse(crawled[0], "it crawled along the wall instead of climbing over a two-block bump (z " + z + "; " + f.crawlDebug() + ")");
            helper.assertTrue(z > 15 && f.onGround(), "over the bump: z " + z + ", " + f.life() + ", jaws " + f.jaws()
                    + " (" + String.format("%.1f", f.jaws().distanceTo(bait.position())) + " from the bait), path done "
                    + f.getNavigation().isDone() + ", " + f.crawlDebug());
        });
    }

    /**
     * Prey up on a plateau ten blocks over a closed chasm floor, where no walking path reaches: the chasmfiend works out
     * a route that climbs (the api's {@code RoutePlanner}), goes up the face head first and over the top to it.
     */
    @GameTest(template = "chasm", timeoutTicks = 1600)
    public static void aChasmfiendRoutesUpACliffToItsPrey(GameTestHelper helper) {
        int top = 11;
        for (int x = -1; x <= 17; x++) {
            for (int z = -2; z <= 30; z++) {
                boolean rim = x == -1 || x == 17 || z == -2 || z == 30;
                boolean plateau = z >= 14;
                int h = rim ? top + 4 : plateau ? top : 1;
                for (int y = 1; y <= h; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(8, 2, 4));
        f.setSize(0.5);
        var prey = helper.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(8, top + 1, 24));
        prey.setNoAi(true);
        prey.setInvulnerable(true);
        boolean[] climbed = new boolean[1];
        helper.onEachTick(() -> {
            if (f.getTarget() != prey) {
                f.setTarget(prey);
            }
            climbed[0] |= f.life() == Chasmfiend.Life.CLIMB_UP;
        });
        helper.succeedWhen(() -> {
            double y = f.getY() - helper.absolutePos(BlockPos.ZERO).getY();
            double z = f.getZ() - helper.absolutePos(BlockPos.ZERO).getZ();
            helper.assertTrue(climbed[0], "it never climbed (y " + y + ", z " + z + "; " + f.routeDebug() + "; " + f.crawlDebug() + ")");
            helper.assertTrue(y > top && z > 15 && f.life() == Chasmfiend.Life.PROWL,
                    "up on the plateau: y " + y + ", z " + z + "; " + f.routeDebug());
        });
    }

    /**
     * Every chasmfiend goes for bait, whatever its entity id: a mob checks whether its goals can start only on ticks
     * where its tick count plus its id is even, and the feeding goal once never started for one with an odd id. A batch
     * of its own, so its bait draws no other test's chasmfiend.
     */
    @GameTest(template = "chasm", timeoutTicks = 400, batch = "chasmfiend_ids")
    public static void chasmfiendsFeedWhateverTheirId(GameTestHelper helper) {
        floor(helper, 0, 0, 20, 34);
        Chasmfiend a = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(10, 2, 4));
        Chasmfiend made = Fauna.CHASMFIEND.get().create(helper.getLevel());
        if ((a.getId() + made.getId()) % 2 == 0) { // one even id and one odd: use up an id, then make it anew
            new ItemEntity(helper.getLevel(), 0, 0, 0, ItemStack.EMPTY);
            made = Fauna.CHASMFIEND.get().create(helper.getLevel());
        }
        Chasmfiend b = made;
        helper.assertTrue((a.getId() + b.getId()) % 2 != 0, "ids " + a.getId() + " and " + b.getId());
        b.moveTo(helper.absolutePos(new BlockPos(10, 2, 30)).getBottomCenter());
        helper.getLevel().addFreshEntity(b);
        a.setSize(0.5);
        b.setSize(0.5);
        Vec3 at = helper.absolutePos(new BlockPos(10, 2, 17)).getBottomCenter();
        ItemEntity bait = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, new ItemStack(Items.BEEF, 16));
        bait.setNeverPickUp();
        bait.setUnlimitedLifetime();
        helper.getLevel().addFreshEntity(bait);
        boolean[] fed = new boolean[2];
        helper.onEachTick(() -> {
            fed[0] |= "feed".equals(a.rig().action());
            fed[1] |= "feed".equals(b.rig().action());
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(fed[0], "id " + a.getId() + " never fed: " + a.crawlDebug());
            helper.assertTrue(fed[1], "id " + b.getId() + " never fed: " + b.crawlDebug());
            bait.discard();
        });
    }

    /**
     * Cutting a chasmfiend's legs topples it; a grown one drops a great gemheart, a young one a large one.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aChasmfiendToppledByItsLegsDropsItsGemheart(GameTestHelper helper) {
        floor(helper, -4, -4, 20, 20);
        Chasmfiend grown = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(4, 2, 4));
        grown.setSize(1.0);
        grown.setNoAi(true);
        Chasmfiend young = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(14, 2, 14));
        young.setSize(0.5);
        young.setNoAi(true);
        helper.assertTrue(grown.grownUp() && !young.grownUp(), "size sets grown-up");
        helper.runAfterDelay(5, () -> {
            RigPart leg = null;
            for (PartEntity<?> p : grown.rig().parts()) {
                if (p instanceof RigPart r && r.active() && r.partName().startsWith("legs_")) {
                    leg = r;
                    break;
                }
            }
            helper.assertTrue(leg != null, "no leg part");
            var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            for (int i = 0; i < 6 && !grown.toppled(); i++) {
                grown.invulnerableTime = 0;
                leg.hurt(helper.getLevel().damageSources().playerAttack(player), 20f);
            }
            helper.assertTrue(grown.toppled(), "legs cut for " + grown.legDamage() + " didn't topple it");
            grown.kill();
            young.kill();
        });
        helper.runAfterDelay(30, () -> helper.succeedWhen(() -> {
            AABB all = new AABB(helper.absolutePos(new BlockPos(-6, 0, -6)).getCenter(),
                    helper.absolutePos(new BlockPos(24, 12, 24)).getCenter());
            List<ItemEntity> items = helper.getLevel().getEntitiesOfClass(ItemEntity.class, all);
            boolean great = items.stream().anyMatch(i -> i.getItem().is(Fauna.GREAT_GEMHEART.get()));
            boolean large = items.stream().anyMatch(i -> i.getItem().is(Fauna.LARGE_GEMHEART.get()));
            helper.assertTrue(great && large, "gemhearts: great " + great + ", large " + large);
        }));
    }

    /** A skyeel with empty pouches, curled in a hollow, fills them again over time. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aSkyeelInAHollowRefillsItsPouches(GameTestHelper helper) {
        floor(helper, 0, 0, 4, 4);
        BlockPos at = new BlockPos(2, 2, 2);
        helper.setBlock(at.north(), Blocks.STONE);
        helper.setBlock(at.south(), Blocks.STONE);
        helper.setBlock(at.west(), Blocks.STONE);
        helper.setBlock(at.above(), Blocks.STONE);
        Skyeel eel = helper.spawn(Fauna.SKYEEL.get(), at);
        CompoundTag tag = new CompoundTag();
        eel.addAdditionalSaveData(tag);
        tag.putFloat("Gas", 0f);
        tag.putString("Mode", "NEST");
        eel.readAdditionalSaveData(tag);
        helper.assertTrue(!eel.aloft() && eel.gas() < 0.01f, "it should start grounded and empty");
        helper.succeedWhen(() -> helper.assertTrue(eel.gas() > 0.03f && eel.mode() == Skyeel.Mode.NEST,
                "gas " + eel.gas() + ", " + eel.mode()));
    }

    /** The part of a chasmfiend by name (its box must be active). */
    private static RigPart part(Chasmfiend f, String name) {
        for (PartEntity<?> p : f.rig().parts()) {
            if (p instanceof RigPart r && r.active() && name.equals(r.partName())) {
                return r;
            }
        }
        return null;
    }

    /**
     * Each limb has its own health: a leg cut through comes off (no box, its stump tucked, the rest walk on) and slows
     * it; a great claw cut off can't hold anyone.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aChasmfiendLosesLimbsCutThrough(GameTestHelper helper) {
        floor(helper, -4, -4, 20, 20);
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(8, 2, 8));
        f.setNoAi(true);
        f.setSize(1.0);
        double speed = f.getAttributeValue(Attributes.MOVEMENT_SPEED);
        helper.runAfterDelay(5, () -> {
            RigPart leg = part(f, "legs_2_left");
            helper.assertTrue(leg != null, "the leg has a box");
            for (int i = 0; i < 4 && !f.limbLost("legs_2_left"); i++) {
                f.invulnerableTime = 0;
                leg.hurt(helper.getLevel().damageSources().generic(), f.getMaxHealth() * 0.05f);
            }
            helper.assertTrue(f.limbLost("legs_2_left"), "the leg came off");
            helper.assertTrue(f.isAlive(), "it lives on without it");
            helper.assertTrue(f.getAttributeValue(Attributes.MOVEMENT_SPEED) < speed, "it is slower");
            RigPart claw = part(f, "claw_left");
            for (int i = 0; i < 6 && !f.limbLost("claw_left"); i++) {
                f.invulnerableTime = 0;
                claw.hurt(helper.getLevel().damageSources().generic(), f.getMaxHealth() * 0.05f);
            }
            helper.assertTrue(f.limbLost("claw_left"), "the claw came off");
            var player = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            player.moveTo(f.position().add(3, 0, 0));
            helper.assertFalse(f.seize(player, "left"), "a lost claw holds no one");
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(part(f, "legs_2_left") == null, "the lost leg's box is gone");
                helper.assertTrue(f.rig().rigState().legLost(2), "the rig's leg no longer walks");
                helper.succeed();
            });
        });
    }

    /**
     * Its claw seizes a player and holds them: they can't step off, and their own blows on the claw barely loosen it;
     * another's blows on that claw free them. No single blow of its kills a player outright.
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void aChasmfiendsGripTakesATeamToBreak(GameTestHelper helper) {
        floor(helper, -4, -4, 20, 20);
        Chasmfiend f = helper.spawn(Fauna.CHASMFIEND.get(), new BlockPos(8, 2, 8));
        f.setNoAi(true);
        f.setSize(1.0);
        var held = helper.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        held.moveTo(f.position().add(3, 0, 0));
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(f.seize(held, "right"), "the claw closes on them");
            helper.assertTrue(held.getVehicle() == f && f.held() == held, "held in its claw");
            held.stopRiding();
            helper.assertTrue(held.getVehicle() == f, "they can't step off");
            RigPart claw = part(f, "claw_right");
            f.invulnerableTime = 0;
            claw.hurt(helper.getLevel().damageSources().playerAttack(held), f.getMaxHealth() * 0.02f);
            helper.assertTrue(held.getVehicle() == f, "their own blow doesn't free them");
            f.invulnerableTime = 0;
            claw.hurt(helper.getLevel().damageSources().generic(), f.getMaxHealth() * 0.08f);
            helper.assertTrue(held.getVehicle() == null && f.held() == null, "another's blows on the claw free them");
            helper.assertTrue(!f.limbLost("claw_right"), "freed before the claw came off");
            float most = Chasmfiend.cappedHit(held, 1000);
            helper.assertTrue(most < held.getMaxHealth(), "no one blow kills a player outright: " + most);
            helper.succeed();
        });
    }
}
