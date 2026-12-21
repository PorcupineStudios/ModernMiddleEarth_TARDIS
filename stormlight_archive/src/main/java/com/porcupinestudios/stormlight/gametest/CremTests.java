package com.porcupinestudios.stormlight.gametest;

import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.crem.Crem;
import com.porcupinestudios.stormlight.weather.crem.CremCoat;
import com.porcupinestudios.stormlight.weather.shelter.StormShelter;
import it.unimi.dsi.fastutil.ints.Int2ShortMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Crem in a real world (docs/plans/crem.md): it lies in the lee and not in the wind, locks what it crusts, comes off
 * with a chisel, and builds banks that stop. Each test has its own batch, as the shelter tests do and why.
 */
@GameTestHolder(StormlightArchive.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CremTests {
    private CremTests() {}

    private static int level(GameTestHelper helper, BlockPos at) {
        return Crem.level(helper.getLevel(), helper.absolutePos(at));
    }

    private static boolean coats(GameTestHelper helper, BlockPos at, Direction face) {
        BlockPos pos = helper.absolutePos(at);
        CremCoat coat = Crem.coat(helper.getLevel().getChunkAt(pos));
        return coat != null && CremCoat.coats(coat.blocks.get(CremCoat.key(pos)), face);
    }

    private static void storms(GameTestHelper helper, int n) {
        ServerLevel level = helper.getLevel();
        int done = Crem.storms(level, helper.absolutePos(new BlockPos(8, 0, 8)), 1, n);
        helper.assertTrue(done == 9, "only " + done + " of 9 chunks took the storm");
    }

    /** A wall 6 high at x 12, on natural stone (banks grow) or paving (they don't). */
    private static int wall(GameTestHelper helper, Block floor) {
        int g = ShelterTests.ground(helper);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                helper.setBlock(new BlockPos(x, g - 1, z), floor);
            }
            for (int y = 0; y < 6; y++) {
                helper.setBlock(new BlockPos(12, g + y, z), Blocks.STONE_BRICKS);
            }
        }
        StormShelter.flush(helper.getLevel());
        return g;
    }

    /** Takes the wall and the banks away again (some lie past the plot): left standing, they shelter later tests' plots. */
    private static void done(GameTestHelper helper, int g) {
        Crem.clear(helper.getLevel(), helper.absolutePos(new BlockPos(8, 0, 8)), 1);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = g; y < g + 7; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        ShelterTests.clearAround(helper, g);
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true, batch = "crem_lee")
    public static void cremLiesInTheLee(GameTestHelper helper) {
        int g = wall(helper, Blocks.STONE_BRICKS);
        storms(helper, 1);
        helper.assertTrue(level(helper, new BlockPos(10, g - 1, 8)) > 0, "no crem behind the wall");
        helper.assertTrue(level(helper, new BlockPos(14, g - 1, 8)) == 0, "crem on the windward ground");
        BlockPos top = new BlockPos(12, g + 5, 8);
        helper.assertTrue(coats(helper, top, Direction.WEST), "the wall's lee face is clean");
        helper.assertFalse(coats(helper, top, Direction.EAST), "crem on the wall's windward face");
        helper.assertFalse(coats(helper, top, Direction.UP), "crem on the wall's scoured top");
        storms(helper, 16);
        helper.assertTrue(helper.getBlockState(new BlockPos(10, g, 8)).isAir(), "a bank grew on paving");
        helper.setBlock(new BlockPos(10, g - 1, 8), Blocks.GRANITE);
        helper.assertTrue(level(helper, new BlockPos(10, g - 1, 8)) == 0, "a new block kept the old one's crem");
        done(helper, g);
    }

    @GameTest(template = "empty", skyAccess = true, batch = "crem_lock")
    public static void cremLocksAChestUntilScraped(GameTestHelper helper) {
        int g = wall(helper, Blocks.STONE_BRICKS);
        BlockPos chest = new BlockPos(10, g, 8);
        helper.setBlock(chest, Blocks.CHEST);
        StormShelter.flush(helper.getLevel());
        BlockPos at = helper.absolutePos(chest);
        ServerLevel level = helper.getLevel();
        storms(helper, 1);
        helper.assertFalse(Crem.locked(level, at, level.getBlockState(at)), "a dusting locked the chest");
        storms(helper, 6);
        helper.assertTrue(Crem.locked(level, at, level.getBlockState(at)), "crusted " + Crem.level(level, at)
                + " and still opens");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockHitResult hit = new BlockHitResult(at.getCenter(), Direction.UP, at, false);
        helper.assertTrue(CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit).isCanceled(),
                "the click went through");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SAContent.CREM_CHISEL.get()));
        int scrapes = 0;
        while (Crem.level(level, at) > 0 && scrapes++ < 5) {
            CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit);
        }
        helper.assertTrue(Crem.level(level, at) == 0, "five scrapes didn't clean it");
        helper.assertTrue(player.getMainHandItem().getDamageValue() == scrapes, "the chisel didn't wear");
        helper.assertFalse(CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, at, hit).isCanceled(),
                "a clean chest is still locked");
        done(helper, g);
    }

    /** Banks grow with the storms, end where the arithmetic says, and are the same laid at once or storm by storm. */
    @GameTest(template = "empty", skyAccess = true, batch = "crem_bank")
    public static void banksGrowAndStop(GameTestHelper helper) {
        int g = wall(helper, Blocks.STONE);
        for (int i = 0; i < Crem.settings().settleStorms(); i++) {
            storms(helper, 1);
        }
        int[] slow = heights(helper, g);
        CremCoat a = Crem.coat(helper.getLevel().getChunkAt(helper.absolutePos(new BlockPos(8, g, 8))));
        var coated = a.blocks.clone();
        helper.assertTrue(slow[8 * 12 + 11] == Crem.settings().bankMax(), "the bank at the wall is " + slow[8 * 12 + 11]);
        helper.assertTrue(slow[8 * 12 + 4] < slow[8 * 12 + 11], "the bank doesn't fall away");
        storms(helper, 50);
        helper.assertTrue(java.util.Arrays.equals(slow, heights(helper, g)), "the bank kept growing");
        Crem.clear(helper.getLevel(), helper.absolutePos(new BlockPos(8, g, 8)), 1);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 12; x++) {
                for (int y = 0; y < 5; y++) {
                    if (helper.getBlockState(new BlockPos(x, g + y, z)).is(SAContent.CREM_STONE.get())) {
                        helper.setBlock(new BlockPos(x, g + y, z), Blocks.AIR);
                    }
                }
            }
        }
        storms(helper, Crem.settings().settleStorms());
        helper.assertTrue(java.util.Arrays.equals(slow, heights(helper, g)), "caught up at once, the banks differ");
        helper.assertTrue(coated.equals(a.blocks), "caught up at once, the soft crem differs: " + differences(coated, a.blocks));
        done(helper, g);
    }

    private static String differences(Int2ShortMap a, Int2ShortMap b) {
        StringBuilder out = new StringBuilder(a.size() + " and " + b.size() + " blocks");
        var keys = new IntOpenHashSet(a.keySet());
        keys.addAll(b.keySet());
        int n = 0;
        for (int key : keys) {
            short va = a.get(key);
            short vb = b.get(key);
            if (va != vb && n++ < 8) {
                out.append(String.format("; %d,%d,%d: level %d faces %d, %d faces %d", key & 15, CremCoat.keyY(key),
                        key >> 4 & 15, CremCoat.level(va), CremCoat.faces(va), CremCoat.level(vb), CremCoat.faces(vb)));
            }
        }
        return out.append("; ").append(n).append(" differ").toString();
    }

    private static int[] heights(GameTestHelper helper, int g) {
        int[] out = new int[16 * 12];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 12; x++) {
                int h = 0;
                while (helper.getBlockState(new BlockPos(x, g + h, z)).is(SAContent.CREM_STONE.get())) {
                    h++;
                }
                out[z * 12 + x] = h;
            }
        }
        return out;
    }
}
