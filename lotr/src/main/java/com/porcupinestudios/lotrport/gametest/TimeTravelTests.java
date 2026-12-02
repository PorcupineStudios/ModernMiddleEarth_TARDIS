package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.time.AlignmentThroughTime;
import com.porcupinestudios.lotrport.time.LotrTimeLayers;
import com.porcupinestudios.ringbearer.api.history.HistoryEntry;
import com.porcupinestudios.ringbearer.api.time.TimeShift;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Alignment through time (time/AlignmentThroughTime, api/docs/time-layers.md): a time traveller stands with each
 * faction as they stood at their moment, worked out from the history log, and what they gain there comes home with
 * them, dated to that moment.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TimeTravelTests {
    private static final ResourceLocation ROHAN = LotrPort.id("rohan");
    private static final ResourceLocation GONDOR = LotrPort.id("gondor");

    private TimeTravelTests() {}

    /** The rule alone: the first change after the moment gives its value; visits before it carried home add theirs. */
    @GameTest(template = "empty")
    public static void alignmentAtAMomentComesFromTheLog(GameTestHelper helper) {
        UUID p = UUID.randomUUID();
        List<HistoryEntry> after = List.of(
                change(p, 150, ROHAN, 10, 40, null), // the first after 100: Rohan was 10 then
                change(p, 160, ROHAN, 40, 90, null),
                change(p, 170, GONDOR, -5, 0, null), // Gondor was -5
                change(p, 180, ROHAN, 90, 95, 120L), // a visit to 120, carried home at 180: after 100, not before
                change(p, 190, GONDOR, 0, 7, 50L)); // a visit to 50 carried home at 190: it belongs before 100
        Map<ResourceLocation, Float> present = Map.of(ROHAN, 95f, GONDOR, 7f, LotrPort.id("mordor"), -30f);
        Map<ResourceLocation, Float> then = AlignmentThroughTime.at(after, 100, present);
        helper.assertTrue(then.get(ROHAN) == 10f, "Rohan then " + then.get(ROHAN));
        helper.assertTrue(then.get(GONDOR) == 2f, "Gondor then " + then.get(GONDOR) + " (-5 and the +7 of the visit)");
        helper.assertTrue(then.get(LotrPort.id("mordor")) == -30f, "Mordor never changed: " + then);
        Map<ResourceLocation, Float> later = AlignmentThroughTime.at(after.subList(1, 5), 155, present);
        // 40 then, plus the +5 of the visit to 120, which is before 155
        helper.assertTrue(later.get(ROHAN) == 45f, "Rohan at 155 " + later.get(ROHAN));
        helper.succeed();
    }

    /**
     * Done-when: a player goes back to before they won Rohan's favour (their alignment is what it was then), gains
     * standing there and comes home with it; going back again they find the standing they had won in the past.
     */
    @GameTest(template = "empty")
    @SuppressWarnings("removal")
    public static void alignmentGoesBackAndComesHome(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        long now = server.overworld().getGameTime();
        Alignment.set(player, ROHAN, 100); // logged now
        long moment = now - 1000;
        var layer = LotrTimeLayers.AlignmentLayer.INSTANCE;
        layer.shift(new TimeShift(player, OptionalLong.empty(), OptionalLong.of(moment), now));
        helper.assertTrue(Alignment.get(player, ROHAN) == 0f, "in the past Rohan stands at "
                + Alignment.get(player, ROHAN));
        var data = player.getData(LotrRegistries.PLAYER_DATA);
        player.setData(LotrRegistries.PLAYER_DATA, data.withAlignment(ROHAN, 30)); // earned in the past
        layer.shift(new TimeShift(player, OptionalLong.of(moment), OptionalLong.empty(), now));
        helper.assertTrue(Alignment.get(player, ROHAN) == 130f, "home with " + Alignment.get(player, ROHAN));
        Map<ResourceLocation, Float> again = AlignmentThroughTime.at(server, player.getUUID(), moment,
                player.getData(LotrRegistries.PLAYER_DATA).alignment());
        Map<ResourceLocation, Float> before = AlignmentThroughTime.at(server, player.getUUID(), moment - 1,
                player.getData(LotrRegistries.PLAYER_DATA).alignment());
        helper.assertTrue(again.getOrDefault(ROHAN, 0f) == 30f, "back at the moment: " + again);
        helper.assertTrue(before.getOrDefault(ROHAN, 0f) == 0f, "just before it: " + before);
        helper.assertTrue(AlignmentThroughTime.get(server).stay(player.getUUID()).isEmpty(), "the stay wasn't closed");
        helper.succeed();
    }

    private static HistoryEntry change(UUID player, long time, ResourceLocation faction, float old, float value,
            Long from) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("player", player);
        tag.putString("faction", faction.toString());
        tag.putFloat("old", old);
        tag.putFloat("new", value);
        if (from != null) {
            tag.putLong("from", from);
        }
        return new HistoryEntry(time, Alignment.HISTORY_TYPE, Level.OVERWORLD, Optional.empty(), tag);
    }
}
