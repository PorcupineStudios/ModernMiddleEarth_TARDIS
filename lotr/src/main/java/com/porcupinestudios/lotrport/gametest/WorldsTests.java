package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.ringbearer.api.world.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Which world is which (API {@code world/Worlds}, plan {@code docs/plans/world-structure.md}): Middle-earth is its own
 * dimension and the Overworld stays vanilla; bedless respawns go to the start world; sleeping outside the Overworld
 * ends the night; nether portals lead back to the world you came from. The GameTest server has no datapack
 * dimensions (no Middle-earth), so the Nether stands in for a start world here; the dedicated-server world check
 * ({@code WorldCheck}) covers Middle-earth itself.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorldsTests {
    private WorldsTests() {}

    @GameTest(template = "empty")
    public static void middleEarthIsItsOwnDimension(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        helper.assertTrue(!LotrDimensions.isMiddleEarth(server.overworld()), "the Overworld counts as Middle-earth");
        ServerLevel me = LotrDimensions.middleEarth(server);
        helper.assertTrue(me == null || me.dimension() == LotrDimensions.MIDDLE_EARTH && LotrDimensions.isMiddleEarth(me),
                "Middle-earth's level has another id");
        helper.assertTrue(me != null || Worlds.start(server) == Level.OVERWORLD,
                "start world " + Worlds.start(server).location() + " though Middle-earth is missing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bedlessRespawnGoesToStartWorld(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "no Nether in the test server");
        ResourceKey<Level> before = Worlds.start(server);
        BlockPos spawn = new BlockPos(8, 70, 8);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            DimensionTransition vanilla = player.findRespawnPositionAndUseSpawnBlock(false, DimensionTransition.DO_NOTHING);
            helper.assertTrue(before != Level.OVERWORLD || vanilla.newLevel() == server.overworld(),
                    "with the Overworld as start, a bedless respawn left it");
            Worlds.setStart(server, Level.NETHER);
            Worlds.setSpawn(nether, spawn);
            DimensionTransition t = player.findRespawnPositionAndUseSpawnBlock(false, DimensionTransition.DO_NOTHING);
            helper.assertTrue(t.newLevel() == nether, "bedless respawn went to " + t.newLevel().dimension().location());
            helper.assertTrue(BlockPos.containing(t.pos()).equals(spawn), "respawned at " + t.pos() + ", not " + spawn);
        } finally {
            Worlds.setStart(server, before);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sleepingOutsideTheOverworldEndsTheNight(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        helper.assertTrue(nether != null, "no Nether in the test server");
        long before = server.overworld().getDayTime();
        long morning = before - before % 24000L + 24000L;
        long set = EventHooks.onSleepFinished(nether, morning, before);
        nether.setDayTime(set); // what vanilla does: nothing, outside the Overworld
        helper.assertTrue(server.overworld().getDayTime() == set,
                "the night went on: day time " + server.overworld().getDayTime() + ", slept to " + set);
        server.overworld().setDayTime(before);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void netherPortalsLeadBackToTheWorldLeft(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Pig pig = helper.spawn(EntityType.PIG, 1, 2, 1);
        helper.assertTrue(Worlds.netherReturn(server, pig) == Level.OVERWORLD, "a new pig returns somewhere else");
        Worlds.leftForNether(pig, Level.END);
        helper.assertTrue(Worlds.netherReturn(server, pig) == Level.END, "the pig doesn't go back to the End");
        Worlds.leftForNether(pig, ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                LotrPort.id("no_such_world")));
        helper.assertTrue(Worlds.netherReturn(server, pig) == Level.OVERWORLD, "a missing world isn't the Overworld");
        helper.succeed();
    }
}
