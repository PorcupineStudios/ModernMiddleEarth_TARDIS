package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.core.TardisRecord.Cell;
import com.porcupinestudios.tardisrb.interior.Grid;
import com.porcupinestudios.tardisrb.interior.Architect;
import com.porcupinestudios.tardisrb.interior.Protection;
import com.porcupinestudios.tardisrb.interior.Rooms;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Rooms between which lines run unbroken, and empty shells in sizes up to megastructures
 * (docs/plans/engine-room-and-rooms.md, phases 4 and 5). Built high above the test, clear of the other room tests.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShellTests {
    private static final ResourceLocation LIBRARY = TardisRB.id("library");
    private static final ResourceLocation HANGAR = TardisRB.id("shell_hangar");
    private static final ResourceLocation CLOSET = TardisRB.id("shell_closet");

    private ShellTests() {}

    /**
     * Phase 4 done-when: in the Create room, the service duct runs unbroken under its grating from in front of every
     * engine port, out along the north hallway and under an added preset room to its back wall.
     */
    @GameTest(template = "platform")
    public static void aDuctRunsUnbrokenFromThePortsToAnAddedRoom(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RepairLoopTests.crew(helper, "ducts");
        TardisRecord t = TardisManager.get(server).create(server, "Duct test", Optional.of(player.getUUID()));
        BlockPos origin = helper.absolutePos(new BlockPos(0, 120, 0));
        StructureTemplate create = server.getStructureManager().get(TardisRB.id("interior/console_room_create"))
                .orElseThrow();
        Interiors.build(level, origin, create);
        t.applyRepair(TardisRB.id("rooms_1"), TardisContent.repair(TardisRB.id("rooms_1")).orElseThrow());
        t.addCharge(100);
        FlightReady.energy(t);
        RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(LIBRARY).orElseThrow().cost()));
        var added = Rooms.add(level, origin, t, LIBRARY, Optional.of(player));
        helper.assertTrue(added.done(), "library: " + added.problem().map(c -> c.getString()).orElse(""));

        Set<BlockPos> duct = connected(level, origin.offset(-5, -4, -9));
        for (BlockPos port : new BlockPos[] {new BlockPos(-5, -4, -9), new BlockPos(5, -4, -9),
                new BlockPos(-8, -4, -6), new BlockPos(-8, -4, 5), new BlockPos(6, -4, 6)}) {
            helper.assertTrue(duct.contains(origin.offset(port)), "the duct doesn't pass the port at " + port);
        }
        Rooms.Placement at = Rooms.placement(server, origin, t.rooms().get(0)).orElseThrow();
        BoundingBox libraryBox = Grid.box(at);
        long across = duct.stream().filter(p -> p.getX() >= libraryBox.minX() && p.getX() <= libraryBox.maxX()
                && p.getZ() >= libraryBox.minZ() && p.getZ() <= libraryBox.maxZ()).count();
        helper.assertTrue(across >= 2L * at.size().getZ(), "the duct doesn't run across the library: " + across);
        for (BlockPos p : duct) {
            helper.assertTrue(level.getBlockState(p.below()).isAir() && level.getBlockState(p.below(2)).isAir()
                    && !level.getBlockState(p.below(3)).isAir(), "the duct is blocked or open under "
                    + p.subtract(origin));
        }
        BlockPos aGrating = duct.iterator().next();
        helper.assertFalse(Protection.built(level, origin, t, aGrating, TardisBlocks.DUCT_GRATING.get()),
                "the duct's grating can't be lifted");
        clear(level, List.of(new BoundingBox(origin.getX() - 24, origin.getY() - 8, origin.getZ() - 32,
                origin.getX() + 24, origin.getY() + 18, origin.getZ() + 16)));
        helper.succeed();
    }

    /**
     * Phase 5 done-when, on the Architect's grid: two hangar shells, a library and a closet are bought and each goes
     * on the grid where it fits, joined to the console room, none overlapping. Inside a shell is the players' own; its
     * hull and the corridors' walls can't be broken.
     */
    @GameTest(template = "platform")
    public static void bigShellsArePlacedWithoutOverlapping(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RepairLoopTests.crew(helper, "shells");
        TardisRecord t = TardisManager.get(server).create(server, "Shell test", Optional.of(player.getUUID()));
        BlockPos origin = helper.absolutePos(new BlockPos(0, 160, 0));
        Interiors.build(level, origin, server.getStructureManager().get(TardisContent.tuning().interior().room())
                .orElseThrow());
        t.passMilestone(TardisRB.id("restored_core"));       // lets power reach 3
        t.passMilestone(TardisRB.id("void_anchor"));         // lets the room systems reach 3
        for (String repair : new String[] {"rooms_1", "rooms_2", "rooms_3", "power_1", "power_2", "power_3"}) {
            t.applyRepair(TardisRB.id(repair), TardisContent.repair(TardisRB.id(repair)).orElseThrow());
        }
        helper.assertTrue(Rooms.cap(t) == 5, "room cap " + Rooms.cap(t));
        for (ResourceLocation id : new ResourceLocation[] {HANGAR, HANGAR, LIBRARY, CLOSET}) {
            t.addCharge(1000);
            FlightReady.energy(t);
            RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(id).orElseThrow().cost()));
            var added = Rooms.add(level, origin, t, id, Optional.of(player));
            helper.assertTrue(added.done(), id + ": " + added.problem().map(c -> c.getString()).orElse(""));
        }
        List<Rooms.Placement> at = new ArrayList<>();
        List<BoundingBox> boxes = new ArrayList<>();
        for (TardisRecord.PlacedRoom placed : t.rooms()) {
            helper.assertTrue(placed.grid().isPresent(), placed.room() + " isn't on the Architect's grid");
            Rooms.Placement p = Rooms.placement(server, origin, placed).orElseThrow();
            at.add(p);
            boxes.add(Grid.box(p));
        }
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                BoundingBox a = boxes.get(i);
                BoundingBox b = boxes.get(j);
                // rooms side by side share a wall line; they must not overlap past it
                boolean overlap = a.minX() < b.maxX() && b.minX() < a.maxX() && a.minZ() < b.maxZ()
                        && b.minZ() < a.maxZ();
                helper.assertFalse(overlap, "rooms overlap: " + i + " and " + j);
            }
        }
        Architect.Scene scene = Architect.scene(level, origin, t);
        var problems = Architect.problems(level, scene, Architect.Proposal.of(scene));
        helper.assertTrue(problems.isEmpty(), "the rooms as bought: " + (problems.isEmpty() ? ""
                : problems.get(0).getString()));
        Rooms.Placement hangar = at.get(0);
        BlockPos inside = hangar.at(10, 1, 10);
        level.setBlockAndUpdate(inside, TardisBlocks.WALL_PANEL.get().defaultBlockState());
        helper.assertFalse(Protection.built(level, origin, t, inside, TardisBlocks.WALL_PANEL.get()),
                "a block inside the shell is protected");
        BlockPos hull = hangar.at(0, 4, 10);
        helper.assertTrue(Protection.built(level, origin, t, hull, level.getBlockState(hull).getBlock()),
                "the shell's wall can be broken");
        Grid.Plan plan = Architect.plan(server, scene, Architect.Proposal.of(scene));
        if (!t.corridors().isEmpty()) {
            Grid.Geo g = Grid.geo(origin);
            long k = plan.walls().stream().filter(w -> t.corridors().contains(g.cellAt(Grid.kx(w), Grid.kz(w))))
                    .findFirst().orElseThrow();
            BlockPos wall = new BlockPos(Grid.kx(k), g.floorY() + 2, Grid.kz(k));
            helper.assertTrue(Protection.built(level, origin, t, wall, level.getBlockState(wall).getBlock()),
                    "a corridor's wall can be broken: " + level.getBlockState(wall));
        }
        boxes.add(new BoundingBox(origin.getX() - 24, origin.getY() - 8, origin.getZ() - 32, origin.getX() + 24,
                origin.getY() + 18, origin.getZ() + 16));
        for (Cell c : t.corridors()) {
            BlockPos m = Grid.geo(origin).cellMin(c);
            boxes.add(new BoundingBox(m.getX(), m.getY() - 4, m.getZ(), m.getX() + 8, m.getY() + 6, m.getZ() + 8));
        }
        clear(level, boxes);
        helper.succeed();
    }

    /** The duct gratings joined to {@code start} at its height. */
    static Set<BlockPos> connected(ServerLevel level, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(start));
        while (!todo.isEmpty() && seen.size() < 20000) {
            BlockPos p = todo.poll();
            if (!seen.contains(p) && level.getBlockState(p).is(TardisBlocks.DUCT_GRATING.get())) {
                seen.add(p);
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    todo.add(p.relative(d));
                }
            }
        }
        return seen;
    }

    static void clear(ServerLevel level, List<BoundingBox> boxes) {
        for (BoundingBox b : boxes) {
            for (BlockPos p : BlockPos.betweenClosed(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ())) {
                if (!level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
