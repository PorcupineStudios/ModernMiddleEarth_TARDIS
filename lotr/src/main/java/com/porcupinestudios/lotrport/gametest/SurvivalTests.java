package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.season.SnowCover;
import com.porcupinestudios.lotrport.survival.BodyTemperature;
import com.porcupinestudios.lotrport.survival.WindExposure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Body temperature, wind exposure and snow cover (lotr/docs/temperature.md, lotr/docs/seasons.md).
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurvivalTests {
    private static final String EMPTY = "empty";

    private SurvivalTests() {}

    /** The wind chill index: -19 C in an 18 m/s wind feels about -35.5 C; warm air has none. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void windChillFollowsTheIndex(GameTestHelper helper) {
        double wc = BodyTemperature.windChill(-19, 18);
        helper.assertTrue(Math.abs(wc - -35.5) < 0.6, "wind chill " + wc);
        helper.assertTrue(BodyTemperature.windChill(15, 20) == 15, "wind chill above 10 C");
        helper.assertTrue(BodyTemperature.windChill(-5, 0.5) == -5, "wind chill in still air");
        helper.succeed();
    }

    /** Fur keeps out the cold, plate makes the heat worse. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void armourInsulates(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        String[] pieces = {"helmet", "chestplate", "leggings", "boots"};
        String[] furs = {"fur_hat", "fur_tunic", "fur_leggings", "fur_boots"};
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) {
            p.setItemSlot(slots[i], new ItemStack(BuiltInRegistries.ITEM.get(LotrPort.id(furs[i]))));
        }
        double[] fur = BodyTemperature.insulation(p);
        for (int i = 0; i < 4; i++) {
            p.setItemSlot(slots[i], new ItemStack(BuiltInRegistries.ITEM.get(LotrPort.id("gondorian_" + pieces[i]))));
        }
        double[] plate = BodyTemperature.insulation(p);
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        LotrPort.LOG.info("[survival] insulation: fur {} cold {} heat, Gondorian plate {} cold {} heat", fur[0], fur[1],
                plate[0], plate[1]);
        helper.assertTrue(fur[0] > 8.5, "fur doesn't keep out the cold: " + fur[0]);
        helper.assertTrue(plate[1] < 0, "plate doesn't make the heat worse: " + plate[1]);
        helper.succeed();
    }

    /** A lit campfire warms those near it; an unlit one doesn't. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void campfiresWarm(GameTestHelper helper) {
        BlockPos fire = new BlockPos(8, 1, 8);
        helper.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        double lit = BodyTemperature.heatNear(helper.getLevel(), helper.absolutePos(fire.east(2)));
        helper.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        double out = BodyTemperature.heatNear(helper.getLevel(), helper.absolutePos(fire.east(2)));
        LotrPort.LOG.info("[survival] two blocks from a campfire: +{} C lit, +{} C out", lit, out);
        helper.assertTrue(lit > 8, "a lit campfire barely warms: " + lit);
        helper.assertTrue(out < 0.5, "an unlit campfire warms: " + out);
        helper.succeed();
    }

    /** In the open the wind reaches you; behind a wall upwind it doesn't. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void wallsShelterFromTheWind(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(8, 1, 8));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        float open = WindExposure.of(helper.getLevel(), p, 15, 0, 3, 6); // a west wind: upwind is -x
        for (int y = 1; y <= 3; y++) {
            for (int z = 5; z <= 11; z++) {
                helper.setBlock(new BlockPos(6, y, z), Blocks.STONE);
            }
        }
        float behind = WindExposure.of(helper.getLevel(), p, 15, 0, 3, 6);
        LotrPort.LOG.info("[survival] wind exposure: {} in the open, {} behind a wall", open, behind);
        helper.assertTrue(open > 0.9f, "the open isn't exposed: " + open);
        helper.assertTrue(behind < 0.4f, "a wall doesn't shelter: " + behind);
        helper.succeed();
    }

    /** Snow fills a layer block to a full block and goes on above it; a thaw takes it off over days. */
    @GameTest(template = EMPTY, batch = "survival", timeoutTicks = 100)
    public static void snowStacksAndThaws(GameTestHelper helper) {
        BlockPos floor = new BlockPos(4, 0, 4);
        helper.setBlock(floor, Blocks.DIRT);
        BlockPos top = helper.absolutePos(floor.above());
        int laid = SnowCover.lay(helper.getLevel(), top, 12, 24);
        var first = helper.getLevel().getBlockState(top);
        var second = helper.getLevel().getBlockState(top.above());
        helper.assertTrue(laid == 12, "laid " + laid);
        helper.assertTrue(first.is(Blocks.SNOW) && first.getValue(SnowLayerBlock.LAYERS) == 8, "no full block: " + first);
        helper.assertTrue(second.is(Blocks.SNOW) && second.getValue(SnowLayerBlock.LAYERS) == 4, "no layers above: " + second);
        helper.assertTrue(SnowCover.depth(helper.getLevel(), top.above()) == 12, "depth isn't 12");
        // the thaw: at +5.5 C, 5 layers a day spread over the random ticks of a day
        int melted = 0;
        int ticks = 0;
        for (int i = 0; i < 2000; i++) {
            melted += SnowCover.meltLayers(helper.getLevel(), 5.5, helper.getLevel().random);
            ticks++;
        }
        int speed = Math.max(1, helper.getLevel().getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING));
        double perDay = melted / (ticks / (24000.0 * speed / 4096));
        LotrPort.LOG.info("[survival] the thaw at 5.5 C: {} layers a day", Math.round(perDay * 10) / 10.0);
        helper.assertTrue(perDay > 3.5 && perDay < 6.5, "melt rate " + perDay);
        helper.succeed();
    }
}
