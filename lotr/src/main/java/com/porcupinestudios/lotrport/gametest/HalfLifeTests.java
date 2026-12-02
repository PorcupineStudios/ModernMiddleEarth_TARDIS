package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.halflife.HalfLife;
import com.porcupinestudios.lotrport.halflife.HalfLifeTier;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Half-life ores (docs/plans/half-life-ores.md): the four tiers load with the planned numbers, older Ages are worth
 * more at the start and fade faster, and a charge cell drains a block at its moment's worth, leaving depleted rock.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HalfLifeTests {
    private static final long HOUR = 72_000L;

    private HalfLifeTests() {}

    @GameTest(template = "empty")
    public static void theAgesFadeInTurn(GameTestHelper helper) {
        Map<Integer, HalfLifeTier> tiers = new TreeMap<>();
        HalfLife.tiers().forEach(t -> tiers.put(t.tier(), t));
        helper.assertTrue(tiers.keySet().equals(java.util.Set.of(1, 2, 3, 4)), "tiers loaded: " + tiers.keySet());
        HalfLifeTier moon = tiers.get(1);
        HalfLifeTier west = tiers.get(2);
        HalfLifeTier tree = tiers.get(3);
        helper.assertTrue(moon.fading().units(0) == 120 && moon.fading().units(10 * HOUR) == 66,
                "Ithilite at 0 h / 10 h: " + moon.fading().units(0) + " / " + moon.fading().units(10 * HOUR));
        helper.assertTrue(moon.fading().units(1000 * HOUR) == 12, "Ithilite never runs out");
        helper.assertTrue(tree.fading().units(HOUR) > west.fading().units(HOUR)
                && west.fading().units(HOUR) > moon.fading().units(HOUR), "the oldest Age is richest at hour 1");
        helper.assertTrue(tree.fading().units(20 * HOUR) < moon.fading().units(20 * HOUR)
                && west.fading().units(40 * HOUR) < moon.fading().units(40 * HOUR), "older Ages fade faster");
        helper.assertTrue(tiers.get(4).fading().units(0) == 0, "Song-stone is worth something in the present");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aCellDrainsAtTheMomentsWorth(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        BlockPos rel = new BlockPos(1, 1, 1);
        helper.setBlock(rel, HalfLife.ITHILITE.get());
        HalfLifeTier tier = HalfLife.tierOf(HalfLife.ITHILITE.get().defaultBlockState()).orElseThrow();
        long worth = HalfLife.worth(helper.getLevel().getServer(), tier, HalfLife.momentOf(player));
        helper.assertTrue(worth >= tier.fading().floor() && worth <= tier.fading().birth(), "worth " + worth);
        ItemStack cell = new ItemStack(HalfLife.CELL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, cell);
        helper.useBlock(rel, player);
        TimeCharge charge = TimeCharge.of(player.getMainHandItem());
        helper.assertTrue(charge.tier() == 1 && charge.energy() == worth && charge.capacity() == tier.cellCapacity(),
                "the cell holds " + charge + ", the block was worth " + worth);
        helper.assertBlockPresent(HalfLife.DEPLETED.get(), rel);
        helper.setBlock(rel, HalfLife.WESTERNESSE.get());
        helper.useBlock(rel, player);
        helper.assertBlockPresent(HalfLife.WESTERNESSE.get(), rel); // a Moonlight cell takes no Westlight
        helper.assertTrue(TimeCharge.of(player.getMainHandItem()).energy() == worth, "the cell changed");
        helper.succeed();
    }
}
