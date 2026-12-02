package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.player.RaceClimate;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game bug reports of 2026-12-02: withered moss and fallen leaves only lie on solid ground (issue #151,
 * {@code content/ShapedBlock}, tag {@code lotr_port:needs_ground}); LOTR's grasses and Mordor plants drop themselves
 * only to shears or silk touch (issue #165, {@code converter/plant_drops.py}); races' own frost stands down while
 * body temperature is on (issue #164, {@code player/RaceClimate}).
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GroundCoverTests {
    private GroundCoverTests() {}

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(LotrPort.id(id));
    }

    @GameTest(template = "empty")
    public static void witheredMossNeedsSolidGround(GameTestHelper helper) {
        Block moss = block("withered_moss");
        Block rock = block("mordor_rock");
        BlockState state = moss.defaultBlockState();
        BlockPos ground = new BlockPos(1, 2, 1);
        BlockPos on = ground.above();
        helper.setBlock(ground, rock);
        helper.assertTrue(state.canSurvive(helper.getLevel(), helper.absolutePos(on)), "moss won't lie on Mordor rock");
        helper.setBlock(on, moss);
        helper.assertFalse(state.canSurvive(helper.getLevel(), helper.absolutePos(on.above())),
                "moss stacks on moss");
        helper.setBlock(new BlockPos(3, 2, 1), block("mordor_scrub"));
        helper.assertFalse(state.canSurvive(helper.getLevel(), helper.absolutePos(new BlockPos(3, 3, 1))),
                "moss lies on a plant");
        helper.assertFalse(state.canSurvive(helper.getLevel(), helper.absolutePos(new BlockPos(5, 3, 5))),
                "moss floats in the air");
        helper.assertTrue(block("fallen_oak_leaves").defaultBlockState()
                .canSurvive(helper.getLevel(), helper.absolutePos(on)), "fallen leaves won't lie on rock");
        // the ground goes: the moss goes with it
        helper.getLevel().destroyBlock(helper.absolutePos(ground), false);
        helper.assertBlockNotPresent(moss, on);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void grassDropsItselfOnlyWhenCut(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ItemStack silk = new ItemStack(Items.DIAMOND_PICKAXE);
        silk.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        for (String id : List.of("short_grass", "arid_grass", "nettles", "withered_moss", "mordor_scrub",
                "fallen_oak_leaves")) {
            Block b = block(id);
            for (int n = 0; n < 50; n++) {
                for (ItemStack s : Block.getDrops(b.defaultBlockState(), helper.getLevel(), pos, null, null,
                        ItemStack.EMPTY)) {
                    helper.assertFalse(s.is(b.asItem()), id + " drops itself to a bare hand");
                }
            }
            for (ItemStack tool : List.of(new ItemStack(Items.SHEARS), silk)) {
                List<ItemStack> cut = Block.getDrops(b.defaultBlockState(), helper.getLevel(), pos, null, null, tool);
                helper.assertTrue(cut.size() == 1 && cut.get(0).is(b.asItem()),
                        id + " doesn't drop itself to " + tool.getItem());
            }
        }
        boolean seed = false;
        for (int n = 0; n < 200 && !seed; n++) {
            seed = Block.getDrops(block("short_grass").defaultBlockState(), helper.getLevel(), pos, null, null,
                    ItemStack.EMPTY).stream().anyMatch(s -> s.is(Items.WHEAT_SEEDS));
        }
        helper.assertTrue(seed, "short grass gave no seeds in 200 breaks");
        // flowers still drop themselves
        Block flower = block("simbelmyn");
        helper.assertTrue(Block.getDrops(flower.defaultBlockState(), helper.getLevel(), pos, null, null,
                ItemStack.EMPTY).stream().anyMatch(s -> s.is(flower.asItem())), "a flower stopped dropping");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void racesDontFreezeOverBodyTemperature(GameTestHelper helper) {
        helper.assertTrue(LotrConfig.TEMPERATURE.get(), "body temperature is off by default");
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setData(LotrRegistries.RACE, "lotr_port:hobbit");
        RaceClimate.check(player);
        helper.assertTrue(RaceClimate.feel(player) == RaceClimate.Feel.COMFORTABLE,
                "the race's own frost runs beside body temperature");
        helper.succeed();
    }
}
