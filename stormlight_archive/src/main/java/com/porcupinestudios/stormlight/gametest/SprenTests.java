package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.spren.RadiantSpren;
import com.porcupinestudios.stormlight.entity.spren.RadiantSprens;
import com.porcupinestudios.stormlight.entity.spren.SprenCompanions;
import com.porcupinestudios.stormlight.entity.spren.SprenKind;
import com.porcupinestudios.stormlight.entity.spren.SprenTuning;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The intelligent spren's done-when (docs/plans/roshar-spren.md): nine kinds, each a person in Shadesmar and a small
 * thing in Roshar; nothing in Roshar hurts them; a companion follows its player between realms and is never doubled; a
 * deadeye keeps to Shadesmar.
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
        ServerLevel shadesmar = Realms.shadesmar(helper.getLevel().getServer());
        helper.assertTrue(shadesmar != null, "no Shadesmar");
        Set<String> orders = new HashSet<>();
        for (SprenKind kind : SprenKind.values()) {
            RadiantSpren here = helper.spawn(RadiantSprens.type(kind), new BlockPos(4, 2, 4));
            RadiantSpren there = new RadiantSpren(RadiantSprens.type(kind), shadesmar);
            helper.assertTrue(here.kind() == kind && here.getType().is(RadiantSprens.TAG), kind + " kind or tag");
            helper.assertTrue(!here.inPerson() && here.getBbHeight() < 1, kind + " in Roshar is " + here.getBbHeight() + " tall");
            helper.assertTrue(there.inPerson() && there.getBbHeight() > 1.7f, kind + " in Shadesmar is " + there.getBbHeight());
            here.setForm(RadiantSpren.Form.SHADESMAR);
            helper.assertTrue(here.inPerson() && here.getBbHeight() == there.getBbHeight(), kind + " told to stand up");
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

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aCompanionCrossesRealmsAndIsNeverDoubled(GameTestHelper helper) {
        floor(helper);
        ServerLevel shadesmar = Realms.shadesmar(helper.getLevel().getServer());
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
        player.teleportTo(shadesmar, 0.5, 120, 0.5, 0, 0);
        SprenCompanions.tick(player);
        SprenCompanions.tick(player);
        var there = SprenCompanions.of(player);
        helper.assertTrue(there.size() == 1 && there.get(0).level() == shadesmar && spren.isRemoved(),
                "after crossing: " + there.size());
        RadiantSpren crossed = there.get(0);
        helper.assertTrue(crossed.inPerson() && crossed.look() == 1 && crossed.isPrivateToCompanion()
                && crossed.getName().getString().equals(name), "it changed on the way");
        crossed.setCompanion(null);
        SprenCompanions.tick(player);
        helper.assertTrue(SprenCompanions.of(player).isEmpty(), "let go, but it came back");
        crossed.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aDeadeyeKeepsToShadesmar(GameTestHelper helper) {
        floor(helper);
        ServerLevel shadesmar = Realms.shadesmar(helper.getLevel().getServer());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        SprenCompanions.give(player, SprenKind.CULTIVATIONSPREN, true);
        SprenCompanions.tick(player);
        helper.assertTrue(SprenCompanions.of(player).isEmpty(), "a deadeye walks in Roshar");
        player.teleportTo(shadesmar, 0.5, 120, 0.5, 0, 0);
        SprenCompanions.tick(player);
        var there = SprenCompanions.of(player);
        helper.assertTrue(there.size() == 1 && there.get(0).isDeadeye() && there.get(0).inPerson(), "no deadeye in Shadesmar");
        RadiantSpren dead = there.get(0);
        dead.hurt(shadesmar.damageSources().generic(), 5);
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
