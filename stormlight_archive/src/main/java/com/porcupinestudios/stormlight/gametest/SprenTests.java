package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.ringbearer.api.navigation.FaceWalk;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.RadiantSprens;
import com.porcupinestudios.stormlight.entity.spren.SprenCompanions;
import com.porcupinestudios.stormlight.entity.spren.SprenGlide;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import com.porcupinestudios.stormlight.entity.spren.SprenTuning;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The intelligent spren's done-when (docs/plans/roshar-spren.md): nine kinds, each a person in Shadesmar and a small
 * thing in Roshar; nothing in Roshar hurts them; a companion follows its player between worlds and is never doubled; a
 * deadeye keeps to Shadesmar. The GameTest server has no Shadesmar (it loads no mod's dimensions), so here the form is
 * forced and the Nether is the other world; the realms themselves are in devscripts/spren_shots.txt.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SprenTests {
    private SprenTests() {
    }

    private static void floor(GameTestHelper helper) {
        for (int x = 0; x <= 8; x++) {
            for (int z = 0; z <= 8; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
    }

    @GameTest(template = "empty")
    public static void everyKindHasAFormInEachRealm(GameTestHelper helper) {
        floor(helper);
        Set<String> orders = new HashSet<>();
        for (SprenKind kind : SprenKind.values()) {
            RadiantSpren here = helper.spawn(RadiantSprens.type(kind), new BlockPos(4, 2, 4));
            helper.assertTrue(here.kind() == kind && here.getType().is(RadiantSprens.TAG), kind + " kind or tag");
            helper.assertTrue(!here.inPerson() && here.getBbHeight() < 1, kind + " in Roshar is " + here.getBbHeight() + " tall");
            here.setForm(RadiantSpren.Form.SHADESMAR);
            helper.assertTrue(here.inPerson() && here.getBbHeight() == 2, kind + " in Shadesmar is " + here.getBbHeight());
            helper.assertTrue(!SprenTuning.names(kind).isEmpty() && SprenTuning.talkLines(kind) > 0, kind + " has no names or words");
            orders.add(kind.order());
            here.discard();
        }
        helper.assertTrue(orders.size() == 9, "orders: " + orders);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nothingInRosharHurtsThem(GameTestHelper helper) {
        floor(helper);
        RadiantSpren spren = helper.spawn(RadiantSprens.type(SprenKind.CRYPTIC), new BlockPos(4, 2, 4));
        var hit = helper.getLevel().damageSources().generic();
        spren.hurt(hit, 5);
        helper.assertTrue(spren.getHealth() == spren.getMaxHealth(), "hurt in Roshar");
        spren.setForm(RadiantSpren.Form.SHADESMAR);
        spren.hurt(hit, 5);
        helper.assertTrue(spren.getHealth() == spren.getMaxHealth() - 5, "not hurt in Shadesmar: " + spren.getHealth());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aFlyingCompanionComesToItsPlayersSide(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var at = helper.absolutePos(new BlockPos(1, 2, 1)).getBottomCenter();
        player.moveTo(at.x, at.y, at.z);
        RadiantSpren spren = helper.spawn(RadiantSprens.type(SprenKind.HONORSPREN), new BlockPos(7, 2, 7));
        spren.setCompanion(player);
        helper.succeedWhen(() -> helper.assertTrue(spren.distanceTo(player) < 2.5 && !spren.onGround(),
                "still " + spren.distanceTo(player) + " away"));
    }

    /** Or a player could never look at it to speak to it. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aFlyingCompanionStaysWhenItsPlayerTurns(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var at = helper.absolutePos(new BlockPos(4, 2, 4)).getBottomCenter();
        player.moveTo(at.x, at.y, at.z);
        RadiantSpren spren = helper.spawn(RadiantSprens.type(SprenKind.HONORSPREN), new BlockPos(5, 3, 5));
        spren.setCompanion(player);
        helper.runAfterDelay(100, () -> {
            var before = spren.position();
            var to = player.position().subtract(before);
            double off = Math.toDegrees(Math.atan2(to.z, to.x)) - 90 - spren.getYRot();
            helper.assertTrue(Math.abs(net.minecraft.util.Mth.wrapDegrees(off)) < 20, "it faces " + off + " degrees off its player");
            player.setYRot(180);
            player.yBodyRot = 180;
            helper.runAfterDelay(40, () -> {
                helper.assertTrue(spren.position().distanceTo(before) < 0.5,
                        "it moved " + spren.position().distanceTo(before) + " when they turned");
                helper.succeed();
            });
        });
    }

    /** A Cryptic goes flat up a wall between it and its player, over the top and down to them, never off the blocks. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aCrypticGlidesOverAWallToItsPlayer(GameTestHelper helper) {
        floor(helper);
        for (int x = 0; x <= 8; x++) {
            for (int y = 2; y <= 2; y++) {
                helper.setBlock(new BlockPos(x, y, 4), Blocks.STONE);
            }
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var at = helper.absolutePos(new BlockPos(4, 2, 7)).getBottomCenter();
        player.moveTo(at.x, at.y, at.z);
        RadiantSpren spren = helper.spawn(RadiantSprens.type(SprenKind.CRYPTIC), new BlockPos(4, 2, 0));
        spren.setCompanion(player);
        Set<Direction> faces = new HashSet<>();
        var solid = SprenGlide.solid(helper.getLevel());
        helper.onEachTick(() -> {
            if (spren.tickCount > 2 && !spren.isRemoved()) {
                faces.add(spren.face());
                helper.assertTrue(FaceWalk.holds(solid, spren.position(), spren.face()), "off the blocks at " + spren.position());
                var box = spren.getBoundingBox();
                double thin = spren.face().getAxis().isVertical() ? box.getYsize() : box.getZsize();
                helper.assertTrue(thin < 0.2, "it stands out " + thin + " from its " + spren.face() + " face");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(spren.distanceTo(player) < 2.6, "still " + spren.distanceTo(player) + " away, on " + faces);
            helper.assertTrue(faces.containsAll(Set.of(Direction.UP, Direction.NORTH)), "it went only over " + faces);
        });
    }

    /** With nothing under it, it falls to the ground and lies there. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aCrypticInTheAirFalls(GameTestHelper helper) {
        floor(helper);
        RadiantSpren spren = helper.spawn(RadiantSprens.type(SprenKind.CRYPTIC), new BlockPos(4, 3, 4));
        double ground = helper.absolutePos(new BlockPos(4, 2, 4)).getY();
        helper.succeedWhen(() -> helper.assertTrue(Math.abs(spren.getY() - ground) < 0.01 && spren.face() == Direction.UP,
                "at " + (spren.getY() - ground) + " over the ground"));
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aCompanionCrossesRealmsAndIsNeverDoubled(GameTestHelper helper) {
        floor(helper);
        ServerLevel other = helper.getLevel().getServer().getLevel(Level.NETHER);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var at = helper.absolutePos(new BlockPos(4, 2, 4)).getBottomCenter();
        player.moveTo(at.x, at.y, at.z);
        RadiantSpren spren = helper.spawn(RadiantSprens.type(SprenKind.INKSPREN), new BlockPos(5, 2, 4));
        spren.setLook(1);
        spren.setCompanion(player);
        spren.setPrivateToCompanion(true);
        String name = spren.getName().getString();
        helper.assertTrue(!spren.shouldBeSaved(), "a companion is saved with its player, not the chunk");
        helper.assertTrue(!spren.hiddenFrom(player) && spren.hiddenFrom(helper.makeMockServerPlayerInLevel()),
                "private to its companion only");
        SprenCompanions.tick(player);
        helper.assertTrue(SprenCompanions.of(player).size() == 1, "doubled at home");
        player.teleportTo(other, 0.5, 120, 0.5, 0, 0);
        SprenCompanions.tick(player);
        SprenCompanions.tick(player);
        var there = SprenCompanions.of(player);
        helper.assertTrue(there.size() == 1 && there.get(0).level() == other && spren.isRemoved(),
                "after crossing: " + there.size());
        RadiantSpren crossed = there.get(0);
        helper.assertTrue(crossed.look() == 1 && crossed.isPrivateToCompanion()
                && crossed.getName().getString().equals(name), "it changed on the way");
        crossed.setCompanion(null);
        SprenCompanions.tick(player);
        helper.assertTrue(SprenCompanions.of(player).isEmpty(), "let go, but it came back");
        crossed.discard();
        helper.succeed();
    }

    /** Killed by a command or the void, and changed while it dies (a bond made just then): it is back, alive. */
    @GameTest(template = "empty")
    public static void aKilledCompanionComesBackWhole(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var at = helper.absolutePos(new BlockPos(4, 2, 4)).getBottomCenter();
        player.moveTo(at.x, at.y, at.z);
        RadiantSpren spren = helper.spawn(RadiantSprens.type(SprenKind.HONORSPREN), new BlockPos(5, 2, 4));
        spren.setCompanion(player);
        spren.kill();
        helper.assertTrue(spren.isDeadOrDying(), "not killed");
        spren.setPrivateToCompanion(true);
        spren.discard();
        SprenCompanions.tick(player);
        var back = SprenCompanions.of(player);
        helper.assertTrue(back.size() == 1 && back.get(0).getHealth() == back.get(0).getMaxHealth()
                && back.get(0).getUUID().equals(spren.getUUID()), "came back as " + back);
        back.get(0).setCompanion(null);
        back.get(0).discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aDeadeyeKeepsToShadesmar(GameTestHelper helper) {
        floor(helper);
        ServerLevel other = helper.getLevel().getServer().getLevel(Level.NETHER);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        RadiantSpren given = SprenCompanions.give(player, SprenKind.CULTIVATIONSPREN, true);
        SprenCompanions.tick(player);
        helper.assertTrue(SprenCompanions.of(player).isEmpty(), "a deadeye walks in Roshar");
        given.setForm(RadiantSpren.Form.SHADESMAR); // stands for Shadesmar
        player.teleportTo(other, 0.5, 120, 0.5, 0, 0);
        SprenCompanions.tick(player);
        var there = SprenCompanions.of(player);
        helper.assertTrue(there.size() == 1 && there.get(0).isDeadeye() && there.get(0).inPerson(), "no deadeye in Shadesmar");
        RadiantSpren dead = there.get(0);
        dead.hurt(other.damageSources().generic(), 5);
        helper.assertTrue(dead.getHealth() == dead.getMaxHealth(), "a deadeye was hurt");
        dead.setCompanion(null);
        dead.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theyRememberWhoTheyAre(GameTestHelper helper) {
        RadiantSpren a = helper.spawn(RadiantSprens.type(SprenKind.PEAKSPREN), new BlockPos(4, 2, 4));
        a.setLook(2);
        a.setForm(RadiantSpren.Form.SHADESMAR);
        a.setDeadeye(true);
        CompoundTag tag = new CompoundTag();
        a.addAdditionalSaveData(tag);
        RadiantSpren b = new RadiantSpren(RadiantSprens.type(SprenKind.PEAKSPREN), helper.getLevel());
        b.readAdditionalSaveData(tag);
        helper.assertTrue(b.isDeadeye() && b.inPerson() && b.getBbHeight() > 1.7f, "form or deadeye lost: " + tag);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theyLiveOnShadesmarsLand(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        var shore = biomes.get(StormlightArchive.id("shadesmar/obsidian_shore"));
        helper.assertTrue(shore != null, "no obsidian shore");
        var spawns = shore.getMobSettings().getMobs(MobCategory.AMBIENT).unwrap();
        for (SprenKind kind : SprenKind.values()) {
            helper.assertTrue(spawns.stream().anyMatch(s -> s.type == RadiantSprens.type(kind)), kind + " doesn't spawn");
        }
        helper.succeed();
    }
}
