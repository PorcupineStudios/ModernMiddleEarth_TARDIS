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
}
