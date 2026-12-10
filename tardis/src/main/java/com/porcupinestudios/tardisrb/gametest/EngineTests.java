package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.engine.Engine;
import com.porcupinestudios.tardisrb.engine.EngineBlockEntity;
import com.porcupinestudios.tardisrb.engine.EngineFluids;
import com.porcupinestudios.tardisrb.engine.EnginePortBlock;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import com.porcupinestudios.tardisrb.interior.Interiors;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The TARDIS engine and its ports (docs/plans/engine-room-and-rooms.md). */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EngineTests {
    private EngineTests() {}

    /**
     * Phase 1 done-when: the Create room builds with the engine under the console (firebox on the pit floor, drum
     * above it) and its five ports, one of each kind, and each port finds the engine. Built 80 blocks above the test.
     */
    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theCreateRoomHasTheEngineAndFivePortsThatFindIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        StructureTemplate room = level.getServer().getStructureManager()
                .get(TardisRB.id("interior/console_room_create")).orElseThrow();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 80, 0));
        Interiors.build(level, origin, room);
        helper.assertTrue(level.getBlockState(origin).is(TardisBlocks.CONSOLE.get()),
                "the room's console isn't on the origin (its corner comes from the template's console)");
        BlockPos engine = origin.offset(0, -5, 0);
        helper.assertTrue(level.getBlockState(engine).is(TardisBlocks.ENGINE.get()), "no firebox on the pit floor");
        helper.assertTrue(level.getBlockState(origin.offset(0, -3, 0)).is(TardisBlocks.ENGINE_TOP.get()),
                "no drum over the firebox");
        List<EnginePortBlock.Kind> kinds = new ArrayList<>();
        BlockPos corner = origin.offset(Interiors.offset(room));
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(room.getSize()).offset(-1, -1, -1))) {
            if (level.getBlockState(p).getBlock() instanceof com.porcupinestudios.tardisrb.engine.EnginePort port) {
                kinds.add(port.kind());
                Optional<BlockPos> found = Engine.find(level, p);
                helper.assertTrue(found.isPresent() && found.get().equals(engine),
                        port.kind() + " port at " + p.subtract(origin) + " finds " + found);
            }
        }
        for (EnginePortBlock.Kind k : EnginePortBlock.Kind.values()) {
            helper.assertTrue(kinds.stream().filter(k::equals).count() == 1, "ports: " + kinds);
        }
        helper.succeed();
    }

    /** Builds a firebox with a fuel hatch, water inlet and steam outlet beside it, fuelled and watered. */
    private static EngineBlockEntity fired(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos fire = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(fire, TardisBlocks.ENGINE.get().defaultBlockState());
        BlockPos hatch = helper.absolutePos(new BlockPos(3, 2, 1));
        BlockPos inlet = helper.absolutePos(new BlockPos(1, 2, 3));
        level.setBlockAndUpdate(hatch, TardisBlocks.FUEL_HATCH.get().defaultBlockState());
        level.setBlockAndUpdate(inlet, TardisBlocks.WATER_INLET.get().defaultBlockState());
        IItemHandler items = level.getCapability(Capabilities.ItemHandler.BLOCK, hatch, null);
        helper.assertTrue(items != null, "the fuel hatch takes nothing");
        helper.assertTrue(!items.insertItem(0, new ItemStack(Items.DIRT), true).isEmpty(), "dirt went in as fuel");
        helper.assertTrue(items.insertItem(0, new ItemStack(Items.COAL, 16), false).isEmpty(), "coal didn't go in");
        IFluidHandler water = level.getCapability(Capabilities.FluidHandler.BLOCK, inlet, null);
        helper.assertTrue(water != null && water.fill(new FluidStack(Fluids.WATER, 8000),
                IFluidHandler.FluidAction.EXECUTE) == 8000, "the water inlet didn't take a drum of water");
        helper.assertTrue(water.fill(new FluidStack(Fluids.LAVA, 100), IFluidHandler.FluidAction.EXECUTE) == 0,
                "lava went in as water");
        return (EngineBlockEntity) level.getBlockEntity(fire);
    }

    /** Phase 2 done-when, part 1: fuel and water make steam, and the steam charges the TARDIS. */
    @GameTest(template = "platform", timeoutTicks = 800)
    public static void fuelAndWaterMakeSteamThatChargesTheTardis(GameTestHelper helper) {
        EngineBlockEntity engine = fired(helper);
        var server = helper.getLevel().getServer();
        TardisRecord t = TardisManager.get(server).create(server, "Engine test", Optional.empty());
        engine.link(t);
        long before = t.charge();
        helper.runAfterDelay(600, () -> {
            helper.assertTrue(engine.heat() > TardisContent.tuning().engine().boilHeat(), "heat " + engine.heat());
            helper.assertTrue(engine.water() < 8000, "no water boiled");
            helper.assertTrue(t.charge() > before, "charge " + before + " -> " + t.charge());
            helper.succeed();
        });
    }

    /** Phase 2 done-when, part 2: steam the TARDIS doesn't take can be drawn from the steam outlet. */
    @GameTest(template = "platform", timeoutTicks = 800)
    public static void steamCanBeDrawnFromTheSteamOutlet(GameTestHelper helper) {
        EngineBlockEntity engine = fired(helper);
        ServerLevel level = helper.getLevel();
        BlockPos outlet = helper.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(outlet, TardisBlocks.STEAM_OUTLET.get().defaultBlockState());
        helper.runAfterDelay(600, () -> {
            IFluidHandler steam = level.getCapability(Capabilities.FluidHandler.BLOCK, outlet, null);
            helper.assertTrue(steam != null, "the steam outlet gives nothing");
            helper.assertTrue(steam.fill(new FluidStack(Fluids.WATER, 100), IFluidHandler.FluidAction.EXECUTE) == 0,
                    "the steam outlet took water");
            FluidStack out = steam.drain(1000, IFluidHandler.FluidAction.EXECUTE);
            helper.assertTrue(!out.isEmpty() && out.getFluid().isSame(EngineFluids.STEAM.get())
                    && out.getFluid().is(FluidTags.create(ResourceLocation.fromNamespaceAndPath("c", "steam"))),
                    "drew " + out.getAmount() + " of " + out.getFluid() + ", engine has " + engine.steam());
            helper.succeed();
        });
    }

    /** Phase 3 done-when, part 1: rotation fed into the drive input charges the TARDIS. */
    @GameTest(template = "platform", timeoutTicks = 400)
    public static void theDriveInputChargesTheTardisByRotation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var server = level.getServer();
        BlockPos fire = helper.absolutePos(new BlockPos(2, 2, 4));
        level.setBlockAndUpdate(fire, TardisBlocks.ENGINE.get().defaultBlockState());
        TardisRecord t = TardisManager.get(server).create(server, "Drive test", Optional.empty());
        ((EngineBlockEntity) level.getBlockEntity(fire)).link(t);
        BlockPos input = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(input, TardisBlocks.DRIVE_INPUT.get().defaultBlockState()
                .setValue(com.simibubi.create.content.kinetics.base.HorizontalKineticBlock.HORIZONTAL_FACING,
                        net.minecraft.core.Direction.WEST));
        level.setBlockAndUpdate(helper.absolutePos(new BlockPos(1, 2, 2)), net.minecraft.core.registries.BuiltInRegistries
                .BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", "creative_motor")).defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING,
                        net.minecraft.core.Direction.EAST));
        long before = t.charge();
        helper.runAfterDelay(300, () -> {
            var be = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) level.getBlockEntity(input);
            helper.assertTrue(be.getSpeed() != 0, "the drive input isn't turning");
            helper.assertTrue(t.charge() > before, "charge " + before + " -> " + t.charge());
            helper.succeed();
        });
    }

    /** Phase 3 done-when, part 2: the drive output turns from the engine's steam. */
    @GameTest(template = "platform", timeoutTicks = 800)
    public static void theDriveOutputTurnsOnSteam(GameTestHelper helper) {
        EngineBlockEntity engine = fired(helper);
        ServerLevel level = helper.getLevel();
        BlockPos output = helper.absolutePos(new BlockPos(3, 2, 3));
        helper.runAfterDelay(450, () -> level.setBlockAndUpdate(output, TardisBlocks.DRIVE_OUTPUT.get()
                .defaultBlockState()));
        helper.runAfterDelay(520, () -> {
            var be = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) level.getBlockEntity(output);
            helper.assertTrue(be != null && be.getSpeed() != 0, "the drive output isn't turning; engine steam "
                    + engine.steam());
            helper.succeed();
        });
    }
}
