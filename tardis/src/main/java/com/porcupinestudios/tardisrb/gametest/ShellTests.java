package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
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
        RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(LIBRARY).orElseThrow().cost()));
        var added = Rooms.add(level, origin, t, LIBRARY, Optional.of(player));
        helper.assertTrue(added.done(), "library: " + added.problem().map(c -> c.getString()).orElse(""));

        Set<BlockPos> duct = connected(level, origin.offset(-5, -4, -9));
        for (BlockPos port : new BlockPos[] {new BlockPos(-5, -4, -9), new BlockPos(5, -4, -9),
                new BlockPos(-8, -4, -6), new BlockPos(-8, -4, 5), new BlockPos(6, -4, 6)}) {
            helper.assertTrue(duct.contains(origin.offset(port)), "the duct doesn't pass the port at " + port);
        }
        Rooms.Placement at = Rooms.placement(server, origin, t.rooms().get(0)).orElseThrow();
        int back = at.size().getZ() - 1;
        helper.assertTrue(duct.contains(at.at(at.ductX(), 0, back)) && duct.contains(at.at(at.ductX() + 1, 0, back)),
                "the duct doesn't reach the library's back wall");
        for (BlockPos p : duct) {
            helper.assertTrue(level.getBlockState(p.below()).isAir() && level.getBlockState(p.below(2)).isAir()
                    && !level.getBlockState(p.below(3)).isAir(), "the duct is blocked or open under "
                    + p.subtract(origin));
        }
        helper.assertFalse(Protection.built(level, origin, t, at.at(at.ductX(), 0, 2),
                TardisBlocks.DUCT_GRATING.get()), "the duct's grating can't be lifted");
        clear(level, List.of(new BoundingBox(origin.getX() - 16, origin.getY() - 8, origin.getZ() - 16,
                origin.getX() + 16, origin.getY() + 18, origin.getZ() + 11), at.room()));
        helper.succeed();
    }

    /**
     * Phase 5 done-when: shells are placed by their real size. A hangar on the north hallway and one on the east would
     * overlap at their corners, so the east one is pushed out along a spur corridor; a closet bought later on the north
     * hallway starts where the hangar ends, and the duct runs on through both. Inside a shell is the players' own; its
     * hull, the corridor's walls and the duct's walls can't be broken, the grating can.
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
            RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(id).orElseThrow().cost()));
            var added = Rooms.add(level, origin, t, id, Optional.of(player));
            helper.assertTrue(added.done(), id + ": " + added.problem().map(c -> c.getString()).orElse(""));
        }
        List<Rooms.Placement> at = new ArrayList<>();
        List<BoundingBox> boxes = new ArrayList<>();
        for (TardisRecord.PlacedRoom placed : t.rooms()) {
            Rooms.Placement p = Rooms.placement(server, origin, placed).orElseThrow();
            at.add(p);
            boxes.add(p.room());
            p.corridor().ifPresent(boxes::add);
        }
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                helper.assertFalse(boxes.get(i).intersects(boxes.get(j)), "rooms overlap: " + i + " and " + j);
            }
        }
        Rooms.Placement north = at.get(0);
        Rooms.Placement east = at.get(1);
        Rooms.Placement closet = at.get(3);
        helper.assertTrue(north.facing() == Direction.NORTH && north.spur() == 0, "the first hangar isn't at the north "
                + "hallway's end");
        helper.assertTrue(east.facing() == Direction.EAST && east.spur() > 0, "the east hangar wasn't pushed out");
        helper.assertTrue(closet.facing() == Direction.NORTH && closet.spur() == 0
                && closet.at(closet.openX(), 1, 0).equals(north.at(north.openX(), 1, north.size().getZ())),
                "the closet doesn't start where the hangar ends");
        for (int z = -east.spur() - 1; z <= 0; z++) {             // the corridor is open from the hallway to the hangar
            for (int x = east.openX(); x < east.openX() + east.width(); x++) {
                for (int y = 1; y <= east.height(); y++) {
                    helper.assertTrue(level.getBlockState(east.at(x, y, z)).isAir(),
                            "the corridor is blocked at z " + z);
                }
            }
        }
        Set<BlockPos> duct = connected(level, north.at(north.ductX(), 0, 0));
        int back = closet.size().getZ() - 1;
        helper.assertTrue(duct.contains(closet.at(closet.ductX(), 0, back)), "the duct doesn't run on into the closet");
        Set<BlockPos> spurDuct = connected(level, east.at(east.ductX(), 0, -east.spur()));
        helper.assertTrue(spurDuct.contains(east.at(east.ductX(), 0, east.size().getZ() - 1)),
                "the duct doesn't run through the corridor and the east hangar");

        BlockPos inside = north.at(10, 1, 10);
        level.setBlockAndUpdate(inside, TardisBlocks.WALL_PANEL.get().defaultBlockState());
        helper.assertFalse(Protection.built(level, origin, t, inside, TardisBlocks.WALL_PANEL.get()),
                "a block inside the shell is protected");
        BlockPos hull = north.at(0, 4, 10);
        Block wall = level.getBlockState(hull).getBlock();
        helper.assertTrue(Protection.built(level, origin, t, hull, wall), "the shell's wall can be broken");
        BlockPos corridor = east.at(east.openX() - 1, 2, -1);
        helper.assertTrue(Protection.built(level, origin, t, corridor, level.getBlockState(corridor).getBlock()),
                "the corridor's wall can be broken");
        BlockPos ductWall = north.at(north.ductX() - 1, -2, 5);
        helper.assertTrue(Protection.built(level, origin, t, ductWall, level.getBlockState(ductWall).getBlock()),
                "the duct's wall can be broken");
        helper.assertFalse(Protection.built(level, origin, t, north.at(north.ductX(), 0, 5),
                TardisBlocks.DUCT_GRATING.get()), "the grating can't be lifted");

        boxes.add(new BoundingBox(origin.getX() - 16, origin.getY() - 8, origin.getZ() - 16, origin.getX() + 16,
                origin.getY() + 18, origin.getZ() + 11));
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
