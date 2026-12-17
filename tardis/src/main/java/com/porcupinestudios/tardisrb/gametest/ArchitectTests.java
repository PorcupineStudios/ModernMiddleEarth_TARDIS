package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.core.TardisRecord.Cell;
import com.porcupinestudios.tardisrb.core.TardisRecord.GridSpot;
import com.porcupinestudios.tardisrb.interior.Architect;
import com.porcupinestudios.tardisrb.interior.Grid;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Rooms;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The TARDIS Architect (docs/plans/tardis-architect.md): rooms rearranged on the grid keep what is in them, corridors
 * join them with doorways and the service duct, and a layout that overlaps or leaves a room unjoined is refused.
 * Built high above the test, clear of the other room tests.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ArchitectTests {
    private static final ResourceLocation LIBRARY = TardisRB.id("library");

    private ArchitectTests() {}

    private record Setup(TardisRecord tardis, BlockPos origin, ServerPlayer player) {}

    private static Setup setup(GameTestHelper helper, String name, int y) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RepairLoopTests.crew(helper, name);
        TardisRecord t = TardisManager.get(server).create(server, name, Optional.of(player.getUUID()));
        BlockPos origin = helper.absolutePos(new BlockPos(0, y, 0));
        Interiors.build(level, origin, server.getStructureManager().get(TardisContent.tuning().interior().room())
                .orElseThrow());
        t.passMilestone(TardisRB.id("restored_core"));
        for (String repair : new String[] {"rooms_1", "rooms_2", "power_1", "power_2", "power_3"}) {
            t.applyRepair(TardisRB.id(repair), TardisContent.repair(TardisRB.id(repair)).orElseThrow());
        }
        t.addCharge(1000);
        FlightReady.energy(t);
        RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(LIBRARY).orElseThrow().cost()));
        var added = Rooms.add(level, origin, t, LIBRARY, Optional.of(player));
        helper.assertTrue(added.done(), "library: " + added.problem().map(c -> c.getString()).orElse(""));
        helper.assertTrue(t.rooms().get(0).grid().isPresent(), "the library isn't on the grid");
        return new Setup(t, origin, player);
    }

    private static Grid.Port port(Architect.Scene s, Direction facing) {
        return s.ports().stream().filter(p -> p.facing() == facing).findFirst().orElseThrow();
    }

    /**
     * A room moved to another hallway, and turned, takes a chest and the diamond in it along; its old place is
     * empty, and its new doorway opens onto the hallway.
     */
    @GameTest(template = "platform")
    public static void aMovedRoomKeepsWhatIsInIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        Setup s = setup(helper, "architect_move", 200);
        TardisRecord t = s.tardis();
        Rooms.Placement before = Rooms.placement(server, s.origin(), t.rooms().get(0)).orElseThrow();
        BlockPos chest = before.at(4, 1, 6);
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 3));

        Architect.Scene scene = Architect.scene(level, s.origin(), t);
        Grid.Port east = port(scene, Direction.EAST);
        var proposal = new Architect.Proposal(List.of(Optional.of(new GridSpot(east.cell().x(), east.cell().z(),
                1))), Set.of());
        var problems = Architect.problems(level, scene, proposal);
        helper.assertTrue(problems.isEmpty(), "moving to the east port: " + (problems.isEmpty() ? ""
                : problems.get(0).getString()));
        var out = Architect.apply(level, s.origin(), t, proposal, Optional.of(s.player()));
        helper.assertTrue(out.done(), "apply: " + out.problem().map(c -> c.getString()).orElse(""));

        Rooms.Placement after = Rooms.placement(server, s.origin(), t.rooms().get(0)).orElseThrow();
        BlockPos moved = after.at(4, 1, 6);
        helper.assertTrue(level.getBlockEntity(moved) instanceof ChestBlockEntity c
                && c.getItem(0).is(Items.DIAMOND) && c.getItem(0).getCount() == 3, "the chest didn't come along");
        helper.assertTrue(level.getBlockState(chest).isAir(), "the old place still has the chest");
        helper.assertTrue(level.getBlockState(before.at(1, 1, 2)).isAir(), "the old place still has shelves");
        helper.assertTrue(level.getBlockState(after.at(1, 1, 2)).is(Blocks.BOOKSHELF), "no shelves in the new place");
        // the hallway's stub leads in: the doorway in the room's west wall is open
        long[] last = east.stub().get(east.stub().size() - 1);
        BlockPos door = new BlockPos((int) last[0] + 1, Grid.geo(s.origin()).floorY() + 1, (int) last[1]);
        helper.assertTrue(level.getBlockState(door).isAir(), "no doorway from the east hallway at "
                + door.subtract(s.origin()));
        clear(level, s.origin());
        helper.succeed();
    }

    /**
     * Corridor tiles lead a room out from a hallway: the passage is open, and the service duct runs unbroken from the
     * hallway's stub along the corridor and across the room.
     */
    @GameTest(template = "platform")
    public static void aCorridorJoinsARoomWithTheDuct(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        Setup s = setup(helper, "architect_corridor", 240);
        TardisRecord t = s.tardis();
        Architect.Scene scene = Architect.scene(level, s.origin(), t);
        Grid.Port north = port(scene, Direction.NORTH);
        Cell a = north.cell();
        Cell b = new Cell(a.x(), a.z() - 1);
        Cell c = new Cell(a.x() + 1, a.z() - 1);
        // turned once, so its south wall (a door; its west and east walls are shelves) faces the corridor
        var proposal = new Architect.Proposal(List.of(Optional.of(new GridSpot(c.x() + 1, c.z(), 1))),
                Set.of(a, b, c));
        var problems = Architect.problems(level, scene, proposal);
        helper.assertTrue(problems.isEmpty(), "corridor: " + (problems.isEmpty() ? "" : problems.get(0).getString()));
        var out = Architect.apply(level, s.origin(), t, proposal, Optional.of(s.player()));
        helper.assertTrue(out.done(), "apply: " + out.problem().map(x -> x.getString()).orElse(""));
        helper.assertTrue(t.corridors().size() == 3, "corridors saved: " + t.corridors().size());

        Grid.Geo g = Grid.geo(s.origin());
        for (Cell tile : List.of(a, b, c)) {
            BlockPos m = g.cellMin(tile);
            BlockPos mid = new BlockPos(m.getX() + g.lane() + 1, g.floorY() + 1, m.getZ() + g.lane() + 1);
            helper.assertTrue(level.getBlockState(mid).isAir() && level.getBlockState(mid.above()).isAir(),
                    "the corridor at " + tile + " is blocked");
        }
        long[] first = north.stub().get(0);
        BlockPos start = new BlockPos((int) first[0] + 1, g.floorY(), (int) first[1]);
        Set<BlockPos> duct = ShellTests.connected(level, start);
        BoundingBox room = Grid.box(Rooms.placement(server, s.origin(), t.rooms().get(0)).orElseThrow());
        long across = duct.stream().filter(p -> p.getX() >= room.minX() && p.getX() <= room.maxX()
                && p.getZ() >= room.minZ() && p.getZ() <= room.maxZ()).count();
        helper.assertTrue(across >= 18, "the duct doesn't run from the hallway into the room: " + across + " of "
                + duct.size() + " gratings in it");
        helper.assertTrue(level.getBlockState(start).is(TardisBlocks.DUCT_GRATING.get()), "no duct at the stub");
        clear(level, s.origin());
        helper.succeed();
    }

    /** Overlapping rooms, a room on the console room and a room nothing leads to are all refused. */
    @GameTest(template = "platform")
    public static void aBadLayoutIsRefused(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Setup s = setup(helper, "architect_bad", 280);
        TardisRecord t = s.tardis();
        Architect.Scene scene = Architect.scene(level, s.origin(), t);
        var onConsole = new Architect.Proposal(List.of(Optional.of(new GridSpot(0, 0, 0))), Set.of());
        helper.assertFalse(Architect.problems(level, scene, onConsole).isEmpty(), "a room on the console room");
        var nowhere = new Architect.Proposal(List.of(Optional.of(new GridSpot(20, 20, 0))), Set.of());
        helper.assertFalse(Architect.problems(level, scene, nowhere).isEmpty(), "a room nothing leads to");
        Cell port = port(scene, Direction.NORTH).cell();
        var overTile = new Architect.Proposal(List.of(Optional.of(new GridSpot(port.x(), port.z(), 0))),
                Set.of(port));
        helper.assertFalse(Architect.problems(level, scene, overTile).isEmpty(), "a corridor under a room");
        long charge = t.charge();
        helper.assertFalse(Architect.apply(level, s.origin(), t, nowhere, Optional.of(s.player())).done(),
                "applied a room nothing leads to");
        helper.assertTrue(t.charge() == charge, "charge was taken for a refused layout");
        clear(level, s.origin());
        helper.succeed();
    }

    private static void clear(ServerLevel level, BlockPos origin) {
        List<BoundingBox> boxes = new ArrayList<>();
        boxes.add(new BoundingBox(origin.getX() - 48, origin.getY() - 9, origin.getZ() - 48, origin.getX() + 48,
                origin.getY() + 18, origin.getZ() + 24));
        ShellTests.clear(level, boxes);
    }

    /**
     * Kayla 2026-12-10: "hallways try to connect to rooms even dead-ending into walls". The library has shelves along
     * its west and east walls: a corridor against one of them doesn't join it, and the corridor beside it is loose.
     */
    @GameTest(template = "platform")
    public static void aCorridorDoesNotJoinARoomThroughAWallWithoutADoor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Setup s = setup(helper, "architect_door", 300);
        Architect.Scene scene = Architect.scene(level, s.origin(), s.tardis());
        Cell a = port(scene, Direction.NORTH).cell();
        Cell b = new Cell(a.x(), a.z() - 1);
        Cell c = new Cell(a.x() + 1, a.z() - 1);
        var shelves = new Architect.Proposal(List.of(Optional.of(new GridSpot(c.x() + 1, c.z(), 0))),
                Set.of(a, b, c));
        var problems = Architect.problems(level, scene, shelves);
        helper.assertTrue(problems.stream().anyMatch(p -> p.getString().contains("isn't joined")),
                "joined through the library's shelves: " + problems.stream().map(p -> p.getString()).toList());
        var plan = Architect.plan(level.getServer(), scene, shelves);
        Grid.Geo g = Grid.geo(s.origin());
        BlockPos m = g.cellMin(c);
        helper.assertFalse(plan.passage().contains(Grid.key(m.getX() + g.cell(), m.getZ() + g.lane() + 1)),
                "the corridor still cuts into the library's shelf wall");
        clear(level, s.origin());
        helper.succeed();
    }
}
