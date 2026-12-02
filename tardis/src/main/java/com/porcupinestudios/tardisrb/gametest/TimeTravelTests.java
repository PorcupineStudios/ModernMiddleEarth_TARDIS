package com.porcupinestudios.tardisrb.gametest;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.history.HistoryLog;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringbearer.api.time.TimeLayers;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Time travel: who is in which moment, the time layers, and the history log it reads (tardis/docs/time-travel.md). */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TimeTravelTests {
    private TimeTravelTests() {}

    /**
     * Done-when: a player sent back is in that moment (and their moment moves on with the present), the layers describe
     * it, and coming home puts them back in the present; both trips are in the history log. Waits for the world to be
     * old enough to have a past further back than {@code time_travel.present_within}.
     */
    @GameTest(template = "platform", setupTicks = 250)
    public static void aPlayerGoesBackInTimeAndComesHome(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = mockPlayer(helper);
        try {
            long now = TimeTravel.now(server);
            long moment = now / 2;
            helper.assertTrue(now - moment > TardisContent.tuning().timeTravel().presentWithin(),
                    "the world is too young for a past: " + now);
            TimeTravel.send(player, moment, Optional.empty());
            OptionalLong at = Providers.timeOf(player);
            helper.assertTrue(at.isPresent() && at.getAsLong() == moment, "the player is at " + at + ", not " + moment);
            helper.assertTrue(!TimeLayers.describe(server, moment, player).isEmpty(), "no layer says anything");
            long day = WorldClock.dayTimeAt(server, moment);
            helper.assertTrue(day <= server.overworld().getDayTime(), "the past's clock is ahead: " + day);
            TimeTravel.send(player, now, Optional.empty()); // the present: home
            helper.assertTrue(Providers.timeOf(player).isEmpty(), "still away after going to the present");
            List<HistoryEntry> trips = HistoryLog.get(server).between(now, now, TimeTravel.HISTORY);
            long mine = trips.stream().filter(e -> e.data().getUUID("player").equals(player.getUUID())).count();
            helper.assertTrue(mine == 2, "trips logged: " + mine);
            helper.succeed();
        } finally {
            server.getPlayerList().remove(player);
        }
    }

    /**
     * The history log keeps only its newest entries in memory: sealed segments are read back for the questions that
     * reach them (and only segments holding the asked types), survive a save and load, and a rewind cuts them.
     */
    @GameTest(template = "platform")
    public static void theHistoryLogAnswersFromItsSegments(GameTestHelper helper) throws IOException {
        Path dir = Files.createTempDirectory("ringbearer-history-test");
        ResourceLocation a = TardisRB.id("test_a");
        ResourceLocation b = TardisRB.id("test_b");
        HistoryLog log = new HistoryLog();
        log.attach(dir);
        for (int i = 0; i < 300; i++) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("i", i);
            log.append(new HistoryEntry(i * 10L, i < 200 ? a : b, Level.OVERWORLD, Optional.empty(), tag));
            if (i % 100 == 99) {
                log.seal();
            }
        }
        for (int i = 300; i < 310; i++) { // still in memory
            log.append(new HistoryEntry(i * 10L, b, Level.OVERWORLD, Optional.empty(), new CompoundTag()));
        }
        helper.assertTrue(log.segments().size() == 3, "segments " + log.segments());
        helper.assertTrue(log.size() == 310, "size " + log.size());
        helper.assertTrue(log.between(500, 1500, a).size() == 101, "a in 500-1500: " + log.between(500, 1500, a).size());
        helper.assertTrue(log.between(0, Long.MAX_VALUE, Set.of(b), e -> true).size() == 110, "every b");
        helper.assertTrue(log.segments().get(2).types().equals(Set.of(b)), "the type index " + log.segments().get(2));
        HistoryLog loaded = HistoryLog.load(log.save(new CompoundTag(), helper.getLevel().registryAccess()),
                helper.getLevel().registryAccess());
        loaded.attach(dir);
        helper.assertTrue(loaded.size() == 310 && loaded.between(1995, 2005, b)
                .size() == 1, "after a load: " + loaded.size());
        loaded.truncateAfter(1495);
        helper.assertTrue(loaded.size() == 150, "after the rewind: " + loaded.size());
        helper.assertTrue(loaded.last() != null && loaded.last().gameTime() == 1490, "last " + loaded.last());
        helper.succeed();
    }

    /** A mock player whose connection takes mod payloads (the clock layer sends the moment's time). */
    private static ServerPlayer mockPlayer(GameTestHelper helper) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(),
                "time-traveller"), false);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(),
                cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }
}
