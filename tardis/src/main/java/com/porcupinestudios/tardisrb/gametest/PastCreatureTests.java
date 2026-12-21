package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringbearer.api.record.EntityLog;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.time.PastEntities;
import com.porcupinestudios.tardisrb.time.PastTuning;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * The entity recorder and the creatures of the past (Kayla 2026-12-02), and deep time: a creature's track is kept and
 * read back at a moment; a past world shows the recorded creature where it was and refuses its own natural spawning
 * (not what the crew spawns); a traveller can go before the world's first tick, paying both fuels.
 */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PastCreatureTests {
    private PastCreatureTests() {}

    private static boolean has(List<EntityLog.Seen> seen, UUID id, Vec3 near) {
        return seen.stream().anyMatch(s -> s.uuid().equals(id) && near.distanceTo(new Vec3(s.x(), s.y(), s.z())) < 1.5);
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void theRecorderFollowsCreatures(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        Sheep sheep = helper.spawn(EntityType.SHEEP, new BlockPos(1, 2, 1));
        sheep.setNoAi(true);
        Vec3 a = sheep.position();
        UUID id = sheep.getUUID();
        helper.runAfterDelay(2, () -> {
            // the tick before the move: on a sample tick (one in 20) the recorder samples after this runs, so "now"
            // already has the sheep at B (failed so twice in 200 runs, 2026-12)
            long t1 = TimeTravel.now(server) - 1;
            Vec3 b = a.add(5, 0, 0);
            sheep.moveTo(b.x, b.y, b.z);
            helper.runAfterDelay(25, () -> { // one sample (recorder.entitySampleTicks, 20) later
                long t2 = TimeTravel.now(server);
                EntityLog log = EntityLog.get(server);
                helper.assertTrue(has(log.at(Level.OVERWORLD, a.x, a.z, 16, t1), id, a), "not at A at " + t1 + ": "
                        + log.at(Level.OVERWORLD, a.x, a.z, 16, t1));
                helper.assertTrue(has(log.at(Level.OVERWORLD, b.x, b.z, 16, t2), id, b), "not at B at " + t2);
                sheep.kill();
                helper.runAfterDelay(2, () -> {
                    long t3 = TimeTravel.now(server);
                    helper.assertTrue(log.at(Level.OVERWORLD, b.x, b.z, 16, t3).stream()
                            .noneMatch(s -> s.uuid().equals(id)), "still there after it died");
                    helper.assertTrue(log.livesOn(Level.OVERWORLD, id, a.x, a.z, t1), "it lived on after " + t1);
                    helper.assertTrue(!log.livesOn(Level.OVERWORLD, id, a.x, a.z, t3), "it lives on after dying");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = "platform", timeoutTicks = 200)
    public static void aPastShowsItsCreaturesAndSpawnsNoneOfItsOwn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        Sheep sheep = helper.spawn(EntityType.SHEEP, new BlockPos(2, 2, 2));
        sheep.setNoAi(true);
        UUID id = sheep.getUUID();
        Vec3 at = sheep.position();
        helper.runAfterDelay(3, () -> {
            long moment = TimeTravel.now(server) - 1;
            ServerPlayer player = TimeTravelTests.mockPlayer(helper);
            ServerLevel past = PastWorlds.open(server, Level.OVERWORLD, UUID.randomUUID(), moment,
                    TimeTravel.now(server));
            Runnable cleanUp = () -> {
                server.getPlayerList().remove(player);
                if (past != null) {
                    PastWorlds.info(server, past.dimension()).ifPresent(i -> PastWorlds.close(server, i));
                }
            };
            if (past == null) {
                cleanUp.run();
                helper.fail("no past");
                return;
            }
            net.minecraft.world.level.ChunkPos cp = new net.minecraft.world.level.ChunkPos(BlockPos.containing(at));
            past.setChunkForced(cp.x, cp.z, true); // a mock player loads no chunks round itself
            player.teleportTo(past, at.x + 3, at.y, at.z, 0, 0);
            helper.runAfterDelay(5, () -> {
                try {
                    PastEntities.tick(server, PastTuning.get().creatures());
                    Entity copy = PastEntities.copyOf(past.dimension(), id).orElse(null);
                    helper.assertTrue(copy instanceof Sheep && copy.distanceToSqr(at) < 4,
                            "the past has no sheep where it stood: " + copy);
                    helper.assertTrue(copy.getUUID().equals(id), "the copy isn't the sheep itself, back then");
                    PastEntities.tick(server, PastTuning.get().creatures());
                    helper.assertTrue(PastEntities.copyOf(past.dimension(), id).orElse(null) == copy && !copy.isRemoved(),
                            "a second pass showed the sheep again: " + PastEntities.copyOf(past.dimension(), id));
                    helper.assertTrue(copy != sheep && copy.level() == past, "the copy is the present's sheep");
                    BlockPos spot = BlockPos.containing(at).east(2);
                    helper.assertTrue(EntityType.ZOMBIE.spawn(past, spot, MobSpawnType.NATURAL) == null,
                            "a natural zombie spawned in the past");
                    Entity egg = EntityType.ZOMBIE.spawn(past, spot, MobSpawnType.SPAWN_EGG);
                    helper.assertTrue(egg != null, "the crew's own spawn egg was refused");
                    egg.discard();
                    sheep.discard();
                    helper.succeed();
                } finally {
                    cleanUp.run();
                }
            });
        });
    }

    @GameTest(template = "platform")
    public static void deepTimeIsBeforeTheFirstTick(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = TimeTravelTests.mockPlayer(helper);
        try {
            long deep = -48_000;
            TimeTravel.send(player, deep, Optional.empty());
            OptionalLong t = Providers.timeOf(player);
            helper.assertTrue(t.isPresent() && t.getAsLong() == deep, "the traveller is at " + t + ", not " + deep);
            WorldClock.dayTimeAt(server, deep); // the clock reads deep time
            List<long[]> fuel = TimeTravel.fuelFor(TimeTravel.now(server), deep);
            helper.assertTrue(fuel.size() == 2 && fuel.get(1)[0] == 4 && fuel.get(1)[1] > 0,
                    "deep fuel: " + fuel.stream().map(java.util.Arrays::toString).toList());
            TimeTravel.home(player);
            helper.succeed();
        } finally {
            server.getPlayerList().remove(player);
        }
    }
}
