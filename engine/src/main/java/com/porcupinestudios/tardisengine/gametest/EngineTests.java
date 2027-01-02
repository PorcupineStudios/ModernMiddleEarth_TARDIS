package com.porcupinestudios.tardisengine.gametest;

import com.porcupinestudios.tardisengine.EngineData;
import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.TardisEngine;
import com.porcupinestudios.tardisengine.block.EnginePipe;
import com.porcupinestudios.tardisengine.block.HatchBlockEntity;
import com.porcupinestudios.tardisengine.block.Parts;
import com.porcupinestudios.tardisengine.block.SensorBlockEntity;
import com.porcupinestudios.tardisengine.sim.Node;
import com.porcupinestudios.tardisengine.world.EngineCommand;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import com.porcupinestudios.tardisengine.world.FirstEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The rules the guide states, and the guide's first engine from empty tanks to lit lamps. */
@GameTestHolder(TardisEngine.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EngineTests {
    private EngineTests() {
    }

    private static EngineWorld engine(GameTestHelper h) {
        return EngineWorld.get(h.getLevel());
    }

    private static Node node(GameTestHelper h, BlockPos p) {
        return engine(h).nodeAt(h.absolutePos(p), null);
    }

    private static void load(GameTestHelper h, BlockPos hatch, Item item, int times) {
        for (int i = 0; i < times; i++) {
            String problem = engine(h).load(h.absolutePos(hatch), EngineData.loadOf(new ItemStack(item)));
            h.assertTrue(problem == null, item + " number " + (i + 1) + " refused: " + problem);
        }
    }

    private static void log(GameTestHelper h, String when) {
        System.out.println("[engine] " + when + "\n hot " + EngineCommand.describe(node(h, FirstEngine.HOT)) + "\n bath "
                + EngineCommand.describe(node(h, FirstEngine.BATH)) + "\n store " + EngineCommand.describe(node(h, FirstEngine.STORE)));
    }

    /** Uses an item on a face as a player does. */
    private static void use(GameTestHelper h, Player p, ItemStack stack, BlockPos pos, Direction face) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos w = h.absolutePos(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(w).relative(face, 0.5), face, w, false);
        BlockState s = h.getLevel().getBlockState(w);
        if (stack.getItem() instanceof BlockItem) {
            stack.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
        } else if (stack.isEmpty()) {
            s.useWithoutItem(h.getLevel(), p, hit);
        } else {
            s.useItemOn(stack, h.getLevel(), p, InteractionHand.MAIN_HAND, hit);
        }
    }

    private static ItemStack of(Block b) {
        return new ItemStack(b);
    }

    private static void tank(GameTestHelper h, BlockPos a, BlockPos b, Block wall) {
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            boolean inside = p.getX() > a.getX() && p.getX() < b.getX() && p.getY() > a.getY() && p.getY() < b.getY() && p.getZ() > a.getZ()
                    && p.getZ() < b.getZ();
            h.setBlock(p.immutable(), inside ? Blocks.AIR : wall);
        }
    }

    @GameTest(template = "arena", batch = "engine_first", timeoutTicks = 8000)
    public static void theGuidesEngineRuns(GameTestHelper h) {
        FirstEngine.build(h.getLevel(), h.absolutePos(BlockPos.ZERO));
        load(h, FirstEngine.BATH_HATCH, Items.WATER_BUCKET, 6);
        load(h, FirstEngine.BATH_HATCH, Items.ICE, 12);
        load(h, FirstEngine.STORE_HATCH, Items.ICE, 3);
        load(h, FirstEngine.HOT_HATCH, EngineRegistry.RAW_CELL.get(), 2);
        int[] opened = {0};
        h.onEachTick(() -> {
            long t = h.getTick();
            if (t == 400 || t == 6000) {
                log(h, "tick " + t);
            }
            Node hot = node(h, FirstEngine.HOT);
            if (opened[0] == 0 && hot.fluids.containsKey("artron_plasma") && !hot.fluids.containsKey("raw_artron")) {
                opened[0] = (int) t;
                log(h, "plasma at " + t);
                h.assertTrue(h.getBlockState(new BlockPos(1, 2, 2)).getValue(Parts.GLOW) >= 2, "the hot tank glows");
                h.assertTrue(h.getBlockEntity(FirstEngine.HEAT_SENSOR) instanceof SensorBlockEntity s && s.reading > 850 && s.signal >= 8,
                        "the sensor reads the heat");
                h.assertBlockProperty(new BlockPos(6, 3, 2), EnginePipe.COLLAR, true);
                use(h, h.makeMockPlayer(GameType.SURVIVAL), ItemStack.EMPTY, FirstEngine.VALVE, Direction.UP);
            }
            if (opened[0] > 0 && t == opened[0] + 900) {
                log(h, "frozen");
                Node.Amount a = node(h, FirstEngine.STORE).fluids.get("artron");
                h.assertTrue(a != null && a.total() > 0.9, "most of the batch reached the store");
                h.assertTrue(a.mark > 0.5 && a.mark < 0.98, "a decent grade, got " + a.mark);
                h.assertBlockProperty(FirstEngine.VALVE, Parts.BROKEN, false);
                use(h, h.makeMockPlayer(GameType.SURVIVAL), ItemStack.EMPTY, FirstEngine.TAP, Direction.SOUTH);
            }
            if (opened[0] > 0 && t == opened[0] + 960) {
                h.assertTrue(h.getBlockState(new BlockPos(13, 0, 5)).getValue(BlockStateProperties.LEVEL) > 5, "the lamps burn");
                h.assertBlockProperty(new BlockPos(13, 1, 5), Parts.BROKEN, false);
                h.succeed();
            }
        });
    }

    @GameTest(template = "arena", batch = "engine_rules")
    public static void aPipeJoinsOnlyWhatItIsPlacedAgainst(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Block pipe = EngineRegistry.PIPE.get();
        h.setBlock(1, 1, 1, EngineRegistry.TANK_WALL.get());
        use(h, p, of(pipe), new BlockPos(1, 1, 1), Direction.EAST);
        h.assertBlockProperty(new BlockPos(2, 1, 1), Parts.side(Direction.WEST), true);
        use(h, p, of(pipe), new BlockPos(2, 1, 1), Direction.EAST);
        h.assertBlockProperty(new BlockPos(2, 1, 1), Parts.side(Direction.EAST), true);
        // a second run right beside the first stays apart
        h.setBlock(1, 1, 2, EngineRegistry.TANK_WALL.get());
        use(h, p, of(pipe), new BlockPos(1, 1, 2), Direction.EAST);
        h.assertBlockProperty(new BlockPos(2, 1, 2), Parts.side(Direction.NORTH), false);
        h.assertBlockProperty(new BlockPos(2, 1, 1), Parts.side(Direction.SOUTH), false);
        // until someone joins them by hand
        p.setShiftKeyDown(true);
        use(h, p, ItemStack.EMPTY, new BlockPos(2, 1, 1), Direction.SOUTH);
        h.assertBlockProperty(new BlockPos(2, 1, 1), Parts.side(Direction.SOUTH), true);
        h.assertBlockProperty(new BlockPos(2, 1, 2), Parts.side(Direction.NORTH), true);
        use(h, p, ItemStack.EMPTY, new BlockPos(2, 1, 2), Direction.NORTH);
        h.assertBlockProperty(new BlockPos(2, 1, 1), Parts.side(Direction.SOUTH), false);
        p.setShiftKeyDown(false);
        // a hatch takes no pipe, a conduit takes no tank, and a pump only joins front and back
        h.setBlock(5, 1, 1, EngineRegistry.HATCH.get());
        use(h, p, of(pipe), new BlockPos(5, 1, 1), Direction.EAST);
        h.assertBlockProperty(new BlockPos(6, 1, 1), Parts.side(Direction.WEST), false);
        use(h, p, of(EngineRegistry.CONDUIT.get()), new BlockPos(1, 1, 1), Direction.UP);
        h.assertBlockProperty(new BlockPos(1, 2, 1), Parts.side(Direction.DOWN), false);
        use(h, p, of(EngineRegistry.PUMP.get()), new BlockPos(3, 1, 1), Direction.EAST);
        h.assertBlockProperty(new BlockPos(4, 1, 1), EnginePipe.FACING, Direction.EAST);
        h.assertBlockProperty(new BlockPos(4, 1, 1), Parts.side(Direction.WEST), true);
        use(h, p, of(pipe), new BlockPos(4, 1, 1), Direction.UP);
        h.assertBlockProperty(new BlockPos(4, 2, 1), Parts.side(Direction.DOWN), false);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "engine_rules")
    public static void onlyAClosedTankHolds(GameTestHelper h) {
        // an odd shape: an L, three blocks inside
        for (BlockPos p : BlockPos.betweenClosed(1, 1, 1, 4, 3, 4)) {
            h.setBlock(p.immutable(), EngineRegistry.TANK_WALL.get());
        }
        for (BlockPos p : new BlockPos[] {new BlockPos(2, 2, 2), new BlockPos(3, 2, 2), new BlockPos(2, 2, 3)}) {
            h.setBlock(p, Blocks.AIR);
        }
        h.setBlock(2, 3, 2, EngineRegistry.HATCH.get());
        load(h, new BlockPos(2, 3, 2), Items.WATER_BUCKET, 2);
        Node n = node(h, new BlockPos(2, 2, 2));
        h.assertTrue(n.volume == 12 && Math.abs(n.liquid() - 8) < 1.0e-6, "three blocks hold 12 buckets, and 8 are in: " + EngineCommand.describe(n));
        // swapping a wall for a pipe keeps it closed
        h.setBlock(1, 2, 2, EngineRegistry.PIPE.get());
        h.assertTrue(node(h, new BlockPos(2, 2, 2)) == n && n.liquid() > 7.9, "a pipe can sit in the wall");
        h.setBlock(4, 2, 2, Blocks.AIR);
        h.assertTrue(engine(h).tankAt(h.absolutePos(new BlockPos(2, 1, 2)), Direction.UP) == null, "a hole means no tank");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "engine_rules", timeoutTicks = 400)
    public static void openingATankInUseRupturesIt(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        tank(h, new BlockPos(1, 1, 1), new BlockPos(3, 3, 3), EngineRegistry.TANK_WALL.get());
        BlockPos hatch = new BlockPos(2, 3, 2);
        h.setBlock(hatch, EngineRegistry.HATCH.get());
        use(h, p, ItemStack.EMPTY, hatch, Direction.UP);
        h.assertBlockProperty(hatch, BlockStateProperties.OPEN, true);
        use(h, p, ItemStack.EMPTY, hatch, Direction.UP);
        engine(h).sim().add(node(h, new BlockPos(2, 2, 2)), "water", 2, 0, 20, 0);
        use(h, p, ItemStack.EMPTY, hatch, Direction.UP);
        h.assertBlockProperty(hatch, Parts.BROKEN, true);
        h.assertBlockProperty(hatch, BlockStateProperties.OPEN, false);
        h.runAfterDelay(200, () -> {
            h.assertTrue(node(h, new BlockPos(2, 2, 2)).total() < 1.9, "it leaks");
            use(h, p, new ItemStack(Items.IRON_INGOT), hatch, Direction.UP);
            h.assertBlockProperty(hatch, Parts.BROKEN, false);
            h.assertTrue(node(h, new BlockPos(2, 2, 2)).leak == 0, "iron mends it");
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "engine_rules", timeoutTicks = 400)
    public static void theSamePressureBreaksTheSameWall(GameTestHelper h) {
        for (int i = 0; i < 2; i++) {
            BlockPos at = new BlockPos(1 + i * 6, 1, 1);
            tank(h, at, at.offset(2, 2, 2), EngineRegistry.THICK_TANK_WALL.get());
            h.setBlock(at.offset(0, 1, 1), EngineRegistry.TANK_WALL.get());
            Node n = node(h, at.offset(1, 1, 1));
            engine(h).sim().add(n, "water", 0, 6, 400, 0);
        }
        h.runAfterDelay(5, () -> {
            for (int i = 0; i < 2; i++) {
                BlockPos at = new BlockPos(1 + i * 6, 1, 1);
                h.assertBlockProperty(at.offset(0, 1, 1), Parts.BROKEN, true);
                h.assertBlockProperty(at.offset(1, 2, 1), Parts.BROKEN, false);
            }
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "engine_rules", timeoutTicks = 600)
    public static void aPumpLiftsAndAValveHolds(GameTestHelper h) {
        tank(h, new BlockPos(1, 1, 1), new BlockPos(3, 3, 3), EngineRegistry.TANK_WALL.get());
        tank(h, new BlockPos(1, 7, 1), new BlockPos(3, 9, 3), EngineRegistry.TANK_WALL.get());
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        use(h, p, of(EngineRegistry.PUMP.get()), new BlockPos(3, 2, 2), Direction.EAST);
        use(h, p, of(EngineRegistry.PIPE.get()), new BlockPos(4, 2, 2), Direction.EAST);
        for (int y = 2; y < 8; y++) {
            use(h, p, of(EngineRegistry.PIPE.get()), new BlockPos(5, y, 2), Direction.UP);
        }
        use(h, p, of(EngineRegistry.VALVE.get()), new BlockPos(5, 8, 2), Direction.WEST);
        p.setShiftKeyDown(true);
        use(h, p, ItemStack.EMPTY, new BlockPos(4, 8, 2), Direction.WEST);
        p.setShiftKeyDown(false);
        h.assertBlockProperty(new BlockPos(4, 8, 2), Parts.side(Direction.WEST), true);
        engine(h).sim().add(node(h, new BlockPos(2, 2, 2)), "water", 3.5, 0, 20, 0);
        h.setBlock(4, 1, 2, Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(200, () -> {
            h.assertTrue(node(h, new BlockPos(2, 8, 2)).total() < 0.01, "the valve is shut");
            h.setBlock(4, 9, 2, Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(500, () -> {
            Node top = node(h, new BlockPos(2, 8, 2));
            h.assertTrue(top.total() > 0.3, "the pump lifts water six blocks through an open valve: " + EngineCommand.describe(top)
                    + " below " + EngineCommand.describe(node(h, new BlockPos(2, 2, 2))));
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "engine_rules", timeoutTicks = 200)
    public static void oneConduitLineBurnsWhereThreeHold(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        for (int i = 0; i < 2; i++) {
            BlockPos at = new BlockPos(1, 1 + i * 6, 1);
            tank(h, at, at.offset(2, 2, 2), EngineRegistry.TANK_WALL.get());
            engine(h).sim().add(node(h, at.offset(1, 1, 1)), "artron", 3.9, 0, -5, 0.9);
            node(h, at.offset(1, 1, 1)).temperature = -5;
            BlockPos tap = at.offset(3, 1, 1);
            use(h, p, of(EngineRegistry.TAP.get()), at.offset(2, 1, 1), Direction.EAST);
            for (Direction d : i == 0 ? new Direction[] {Direction.EAST} : new Direction[] {Direction.EAST, Direction.NORTH, Direction.SOUTH}) {
                h.setBlock(tap.relative(d).above(), EngineRegistry.LAMP.get());
                h.setBlock(tap.relative(d).below(), EngineRegistry.LAMP.get());
                h.setBlock(tap.relative(d), EngineRegistry.CONDUIT.get());
            }
            use(h, p, ItemStack.EMPTY, tap, Direction.EAST);
        }
        h.runAfterDelay(40, () -> {
            h.assertBlockProperty(new BlockPos(5, 2, 2), Parts.BROKEN, true);
            h.assertBlockProperty(new BlockPos(5, 8, 2), Parts.BROKEN, false);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "engine_rules", timeoutTicks = 200)
    public static void gunkIsScrapedThroughTheHatch(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        tank(h, new BlockPos(1, 1, 1), new BlockPos(3, 3, 3), EngineRegistry.TANK_WALL.get());
        BlockPos hatch = new BlockPos(2, 3, 2);
        h.setBlock(hatch, EngineRegistry.HATCH.get());
        Node n = node(h, new BlockPos(2, 2, 2));
        n.crust = 1;
        use(h, p, new ItemStack(Items.IRON_SHOVEL), new BlockPos(2, 1, 2), Direction.UP);
        h.assertTrue(n.crust == 1, "not through a closed hatch");
        use(h, p, ItemStack.EMPTY, hatch, Direction.UP);
        use(h, p, new ItemStack(Items.IRON_SHOVEL), new BlockPos(2, 1, 2), Direction.UP);
        h.assertTrue(n.crust < 0.9, "one stroke takes some off");
        // what is in an engine survives a save
        CompoundTag saved = engine(h).save(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(saved.getList("tanks", 10).stream().anyMatch(t -> Math.abs(((CompoundTag) t).getDouble("crust") - n.crust) < 1.0e-9), "saved");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "engine_rules")
    public static void hoppersFeedAHatchAndTakeTheEmpties(GameTestHelper h) {
        tank(h, new BlockPos(1, 1, 1), new BlockPos(3, 3, 3), EngineRegistry.TANK_WALL.get());
        h.setBlock(3, 2, 2, EngineRegistry.HATCH.get());
        HatchBlockEntity hatch = h.getBlockEntity(new BlockPos(3, 2, 2));
        ItemStack left = hatch.insertItem(0, new ItemStack(EngineRegistry.RAW_CELL.get(), 2), false);
        left = hatch.insertItem(0, left, false);
        h.assertTrue(left.isEmpty(), "both cells went in");
        h.assertTrue(Math.abs(node(h, new BlockPos(2, 2, 2)).total() - 2) < 0.01, "two buckets of raw Artron");
        h.assertTrue(hatch.insertItem(0, new ItemStack(Items.WATER_BUCKET), false).is(Items.WATER_BUCKET), "the empties must go first");
        h.assertTrue(hatch.extractItem(0, 64, false).isEmpty(), "what went in stays in");
        h.assertTrue(hatch.extractItem(1, 64, false).is(EngineRegistry.EMPTY_CELL.get()), "two empty cells");
        h.assertTrue(hatch.empties.isEmpty(), "and they are gone from the hatch");
        h.succeed();
    }
}
