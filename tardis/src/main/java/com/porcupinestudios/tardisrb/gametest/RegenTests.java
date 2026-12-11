package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Regenerator;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The Regenerator (Kayla 2026-12-10, docs/regenerator.md): it rebuilds what is missing, keeps the players' own blocks,
 * stops at a player's block where a room's block belongs and names it, and a forced run replaces it, deleting what it
 * held. Built high above the test, clear of the other room tests.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RegenTests {
    private RegenTests() {}

    private static com.porcupinestudios.tardisrb.progression.InteriorVersion original() {
        return Interiors.version("original").orElseThrow();
    }

    /** A TARDIS with its console room built at {@code origin}, energy to pay, and the wall block it lost. */
    private static TardisRecord interior(GameTestHelper helper, BlockPos origin, String name) {
        MinecraftServer server = helper.getLevel().getServer();
        StructureTemplate room = server.getStructureManager().get(TardisContent.tuning().interior().room())
                .orElseThrow();
        Interiors.build(helper.getLevel(), origin, room);
        TardisRecord t = TardisManager.get(server).create(server, name, Optional.empty());
        t.applyRepair(TardisRB.id("power_1"), TardisContent.repair(TardisRB.id("power_1")).orElseThrow());
        FlightReady.energy(t);
        return t;
    }

    /** The first wall panel of the room (a built block the test can knock out). */
    private static BlockPos wall(ServerLevel level, BlockPos origin) {
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-16, -8, -16), origin.offset(16, 12, 16))) {
            BlockState s = level.getBlockState(p);
            if (s.is(TardisBlocks.WALL_PANEL.get()) && level.getBlockState(p.north()).isAir()) {
                return p.immutable();
            }
        }
        throw new IllegalStateException("no wall panel in the console room");
    }

    @GameTest(template = "platform", timeoutTicks = 400)
    public static void regeneratingRebuildsWhatIsMissingAndKeepsPlayerBlocks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 200, 0));
        TardisRecord t = interior(helper, origin, "Regen test");
        BlockPos wall = wall(level, origin);
        BlockState was = level.getBlockState(wall);
        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        BlockPos mine = origin.offset(TardisContent.tuning().interior().spawn()).above();
        level.setBlockAndUpdate(mine, Blocks.OAK_PLANKS.defaultBlockState());

        Regenerator.Report r = Regenerator.runNow(level, origin, t, Regenerator.Mode.REGENERATE, original());
        helper.assertTrue(r.applied(), "not applied: " + r.problem().map(c -> c.getString()).orElse(""));
        helper.assertTrue(r.blockers().isEmpty(), "blocked by " + r.blockers());
        helper.assertTrue(level.getBlockState(wall) == was, "the wall wasn't rebuilt: " + level.getBlockState(wall));
        helper.assertTrue(level.getBlockState(mine).is(Blocks.OAK_PLANKS), "the player's planks were removed");
        Regenerator.Report again = Regenerator.runNow(level, origin, t, Regenerator.Mode.SCAN, original());
        helper.assertTrue(again.changes() == 0, "a second check still finds " + again.changes() + " changes");
        helper.succeed();
    }

    /** Kayla 2026-12-10: "make commands and OPs override ALL requirements": a command's run costs nothing. */
    @GameTest(template = "platform", timeoutTicks = 400)
    public static void aCommandRegeneratesWithNoEnergy(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 200, -128));
        TardisRecord t = interior(helper, origin, "Regen command test");
        var energy = TardisContent.tuning().interior().regenerator().energy();
        t.useEnergy(energy, t.energy(energy));
        BlockPos wall = wall(level, origin);
        level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        Regenerator.Report poor = Regenerator.runNow(level, origin, t, Regenerator.Mode.REGENERATE, original());
        helper.assertTrue(!poor.applied(), "ran with no energy");
        Regenerator.Report r = com.porcupinestudios.tardisrb.progression.Overrides.asCommand(
                () -> Regenerator.runNow(level, origin, t, Regenerator.Mode.REGENERATE, original()));
        helper.assertTrue(r.applied(), "a command was refused: " + r.problem().map(c -> c.getString()).orElse(""));
        helper.assertTrue(!com.porcupinestudios.tardisrb.progression.Overrides.inCommand(), "still in a command");
        helper.succeed();
    }

    @GameTest(template = "platform", timeoutTicks = 400)
    public static void aPlayerBlockInTheWayStopsItUntilForced(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 240, 0));
        TardisRecord t = interior(helper, origin, "Regen force test");
        BlockPos wall = wall(level, origin);
        BlockState was = level.getBlockState(wall);
        level.setBlockAndUpdate(wall, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(wall)).setItem(0, new ItemStack(Items.DIAMOND, 5));

        Regenerator.Report blocked = Regenerator.runNow(level, origin, t, Regenerator.Mode.REGENERATE, original());
        helper.assertFalse(blocked.applied(), "regenerated over a player's chest");
        helper.assertTrue(blocked.blockers().contains(wall), "the chest isn't named: " + blocked.blockers());
        helper.assertTrue(level.getBlockState(wall).is(Blocks.CHEST), "the chest went without forcing");

        Regenerator.Report forced = Regenerator.runNow(level, origin, t, Regenerator.Mode.FORCE, original());
        helper.assertTrue(forced.applied(), "force: " + forced.problem().map(c -> c.getString()).orElse(""));
        helper.assertTrue(level.getBlockState(wall) == was, "force didn't rebuild the wall");
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(wall).inflate(4)).isEmpty(),
                "the chest's diamonds dropped instead of being deleted");
        helper.succeed();
    }

    /**
     * Kayla: "select between each version (original, broken, create)". Original -> Create builds the boiler, then
     * Create -> Broken leaves the heart cradle and not one of the Create room's own blocks behind.
     */
    @GameTest(template = "platform", timeoutTicks = 600)
    public static void regeneratingIntoAnotherVersionSwapsTheConsoleRoom(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 160, 64));
        TardisRecord t = interior(helper, origin, "Regen version test");
        t.setEnergy(com.porcupinestudios.tardisrb.progression.Energy.ARTRON, 100_000);
        Regenerator.Report create = Regenerator.runNow(level, origin, t, Regenerator.Mode.REGENERATE,
                Interiors.version("create").orElseThrow());
        helper.assertTrue(create.applied(), "into Create: " + create.problem().map(c -> c.getString()).orElse("")
                + " blockers " + create.blockers());
        helper.assertTrue(level.getBlockState(origin.offset(0, -5, 0)).is(TardisBlocks.ENGINE.get()),
                "no boiler after regenerating into Create");
        helper.assertTrue(Interiors.version(t).map(v -> v.id()).orElse("").equals("create"), "version not saved");
        t.setEnergy(com.porcupinestudios.tardisrb.progression.Energy.ARTRON, 100_000);
        Regenerator.Report broken = Regenerator.runNow(level, origin, t, Regenerator.Mode.REGENERATE,
                Interiors.version("broken").orElseThrow());
        helper.assertTrue(broken.applied(), "into Broken: " + broken.problem().map(c -> c.getString()).orElse("")
                + " blockers " + broken.blockers());
        helper.assertTrue(level.getBlockState(origin.offset(0, -5, 0)).is(TardisBlocks.HEART_CRADLE.get()),
                "no heart cradle after regenerating into Broken");
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-16, -8, -16), origin.offset(16, 18, 16))) {
            String ns = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(p)
                    .getBlock()).getNamespace();
            helper.assertFalse(ns.equals("create"), "a Create block was left at " + p.subtract(origin));
        }
        helper.succeed();
    }
}
