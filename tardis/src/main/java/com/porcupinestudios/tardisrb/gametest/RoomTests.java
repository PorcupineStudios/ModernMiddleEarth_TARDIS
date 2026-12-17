package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.RepairCoreBlockEntity;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.interior.Protection;
import com.porcupinestudios.tardisrb.interior.Rooms;
import com.porcupinestudios.tardisrb.progression.Repair;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** TARDIS phase 4: rooms added behind the console room, limited by the room cap. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RoomTests {
    private static final ResourceLocation LIBRARY = TardisRB.id("library");
    private static final ResourceLocation WORKSHOP = TardisRB.id("workshop");

    private RoomTests() {}

    /**
     * Phase 4 done-when: a repaired TARDIS can add a second room, and the cap blocks a third. Built 80 blocks above
     * the test (the interior dimension isn't made by the game test server; the CI world check covers it there). The
     * room goes at the end of the first hallway, turned along it, with an opening the hallway's size.
     */
    @GameTest(template = "platform")
    public static void aRepairedTardisAddsASecondRoomAndTheCapBlocksAThird(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RepairLoopTests.crew(helper, "rooms");
        TardisRecord t = TardisManager.get(server).create(server, "Room test", Optional.of(player.getUUID()));
        BlockPos origin = helper.absolutePos(new BlockPos(0, 80, 0));
        StructureTemplate console = server.getStructureManager().get(TardisContent.tuning().interior().room())
                .orElseThrow();
        Interiors.build(level, origin, console);

        helper.assertFalse(Rooms.add(level, origin, t, LIBRARY, Optional.of(player)).done(),
                "added a room before the room systems were repaired");

        ResourceLocation repairId = TardisRB.id("rooms_1");
        Repair repair = TardisContent.repair(repairId).orElseThrow();
        t.applyRepair(repairId, repair);
        helper.assertTrue(Rooms.cap(t) == 2, "room cap after rooms_1 is " + Rooms.cap(t) + ", expected 2");
        t.addCharge(100);
        FlightReady.energy(t);
        RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(LIBRARY).orElseThrow().cost()));
        var added = Rooms.add(level, origin, t, LIBRARY, Optional.of(player));
        helper.assertTrue(added.done(), "library: " + added.problem().map(c -> c.getString()).orElse(""));
        helper.assertTrue(t.roomCount() == 2, "room count " + t.roomCount());
        helper.assertTrue(player.getInventory().countItem(Items.BOOK) == 0, "the books weren't taken");

        Rooms.Placement at = Rooms.placement(server, origin, t.rooms().get(0)).orElseThrow();
        helper.assertTrue(level.getBlockState(at.at(1, 1, 2)).is(Blocks.BOOKSHELF), "no shelves in the library");
        for (int x = at.openX(); x < at.openX() + at.width(); x++) {
            for (int y = 1; y <= at.height(); y++) {
                BlockPos p = at.at(x, y, 0);
                helper.assertTrue(level.getBlockState(p).isAir(), "opening blocked at " + p.subtract(origin));
                // the hallway it opens onto
                helper.assertTrue(level.getBlockState(p.relative(at.facing().getOpposite())).isAir(),
                        "hallway blocked at " + p.subtract(origin));
            }
        }

        RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(WORKSHOP).orElseThrow().cost()));
        var third = Rooms.add(level, origin, t, WORKSHOP, Optional.of(player));
        helper.assertFalse(third.done(), "a third room got past the cap");
        helper.assertTrue(t.roomCount() == 2, "room count after the blocked room " + t.roomCount());

        WreckTests.clearInterior(level, origin);
        helper.succeed();
    }

    /**
     * The basement (Aaron 2026-11-10): a see-through grating only in the 5 x 5 round the console, 2 blocks of solid
     * floor to the platform's edges, and the 3 x 3 x 2 repair core under the console in place of the pedestal post.
     */
    @GameTest(template = "platform")
    public static void theBasementHasTheRepairCoreUnderAGrating(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 80, 0));
        Interiors.build(level, origin, server.getStructureManager().get(TardisContent.tuning().interior().room())
                .orElseThrow());
        int gratings = 0;
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-15, -4, -15), origin.offset(15, 7, 10))) {
            if (level.getBlockState(p).is(TardisBlocks.GRILLE_PLATE.get())) {
                gratings++;
                BlockPos rel = p.subtract(origin);
                helper.assertTrue(rel.getY() == -1 && Math.abs(rel.getX()) <= 2 && Math.abs(rel.getZ()) <= 2,
                        "a grating outside the field round the console at " + rel);
            }
        }
        helper.assertTrue(gratings == 25, "gratings: " + gratings);
        helper.assertFalse(level.getBlockState(origin.offset(1, -1, 1)).canOcclude(), "the grating isn't see-through");
        for (BlockPos edge : new BlockPos[] {new BlockPos(-3, -1, 0), new BlockPos(3, -1, 0), new BlockPos(0, -1, -3),
                new BlockPos(0, -1, 3)}) {
            helper.assertTrue(level.getBlockState(origin.offset(edge)).is(TardisBlocks.FLOOR_PLATE.get()),
                    "no solid floor at " + edge);
        }
        helper.assertTrue(level.getBlockState(origin.offset(0, -3, 0)).is(TardisBlocks.REPAIR_CORE.get())
                && level.getBlockEntity(origin.offset(0, -3, 0)) instanceof RepairCoreBlockEntity,
                "no repair core under the console");
        for (int x = -1; x <= 1; x++) {
            for (int y = -3; y <= -2; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (x != 0 || y != -3 || z != 0) {
                        helper.assertTrue(level.getBlockState(origin.offset(x, y, z)).is(TardisBlocks.CORE_CASING.get()),
                                "no core casing at " + x + "," + y + "," + z);
                    }
                }
            }
        }
        helper.succeed();
    }

    /**
     * Against looting (Kayla 2026-12-09): the blocks the console room and an added room were built with can't be
     * broken, explosions included; a block a player places is theirs. Built 80 blocks above the test, as above.
     */
    @GameTest(template = "platform")
    public static void theBlocksARoomWasBuiltWithCantBeBroken(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel level = helper.getLevel();
        ServerPlayer player = RepairLoopTests.crew(helper, "loot");
        TardisRecord t = TardisManager.get(server).create(server, "Loot test", Optional.of(player.getUUID()));
        BlockPos origin = helper.absolutePos(new BlockPos(0, 80, 0));
        var interior = TardisContent.tuning().interior();
        helper.assertTrue(interior.protectBuilt(), "protect_built is off in the tuning");
        StructureTemplate console = server.getStructureManager().get(interior.room()).orElseThrow();
        Interiors.build(level, origin, console);
        BlockPos corner = origin.offset(Interiors.offset(console));
        BlockPos wall = null;
        BlockPos open = null;
        for (BlockPos p : BlockPos.betweenClosed(corner, corner.offset(console.getSize()).offset(-1, -1, -1))) {
            if (wall == null && !level.getBlockState(p).isAir()) {
                wall = p.immutable();
            }
            if (open == null && level.getBlockState(p).isAir() && p.getY() > origin.getY()) {
                open = p.immutable();
            }
        }
        helper.assertTrue(wall != null && open != null, "the console room wasn't built");
        helper.assertTrue(Protection.built(level, origin, t, wall, level.getBlockState(wall).getBlock()),
                "the console room's block at " + wall.subtract(origin) + " can be broken");
        level.setBlockAndUpdate(open, Blocks.STONE.defaultBlockState());
        helper.assertFalse(Protection.built(level, origin, t, open, Blocks.STONE), "a player's block is protected");

        t.applyRepair(TardisRB.id("rooms_1"), TardisContent.repair(TardisRB.id("rooms_1")).orElseThrow());
        t.addCharge(100);
        FlightReady.energy(t);
        RepairLoopTests.give(player, TardisContent.get().cost(TardisContent.room(LIBRARY).orElseThrow().cost()));
        helper.assertTrue(Rooms.add(level, origin, t, LIBRARY, Optional.of(player)).done(), "no library");
        BlockPos shelf = Rooms.placement(server, origin, t.rooms().get(0)).orElseThrow().at(1, 1, 2);
        helper.assertTrue(Protection.built(level, origin, t, shelf, Blocks.BOOKSHELF), "the library's shelves can go");
        helper.succeed();
    }
}
