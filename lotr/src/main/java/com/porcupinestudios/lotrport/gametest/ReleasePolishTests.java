package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.faction.Pledges;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.npc.TravellingTraders;
import com.porcupinestudios.lotrport.progress.Achievements;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * LOTR rules found missing in the pre-release comparison with 1.7.10 (2026-12-18): the alignment rank achievements,
 * the kill achievements, and the travelling traders' visits.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ReleasePolishTests {
    private static final String EMPTY = "empty";
    private static final ResourceLocation GONDOR = LotrPort.id("gondor");

    private ReleasePolishTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 here = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.moveTo(here.x, here.y, here.z);
        return player;
    }

    /**
     * Reaching Gondor's ranks grants their achievements up to the pledge rank (at-arms, 100); the ranks above it
     * (soldier, 200) only once pledged, as LOTR's LOTRAchievementRank.
     */
    @GameTest(template = EMPTY)
    public static void rankAchievementsFollowAlignmentAndPledge(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, GONDOR, 250f);
        Achievements.checkRanks(player);
        helper.assertTrue(Achievements.has(player, "alignment_GONDOR_10"), "no achievement for Gondor's first rank");
        helper.assertTrue(Achievements.has(player, "alignment_GONDOR_100"), "no achievement for the pledge rank");
        helper.assertFalse(Achievements.has(player, "alignment_GONDOR_200"), "a rank above the pledge rank was "
                + "granted without a pledge");
        helper.assertFalse(Achievements.has(player, "alignment_GONDOR_500"), "a rank not reached was granted");
        helper.assertTrue(Pledges.pledge(player, GONDOR) == Pledges.Result.PLEDGED, "could not pledge to Gondor");
        Achievements.checkRanks(player);
        helper.assertTrue(Achievements.has(player, "alignment_GONDOR_200"), "pledged, the soldier rank wasn't granted");
        helper.succeed();
    }

    /** Killing a Gondor soldier grants LOTR's Gondorian Slayer; an orc of Mordor, Orc Slayer and Mordor's own. */
    @GameTest(template = EMPTY)
    public static void killsGrantLotrsKillAchievements(GameTestHelper helper) {
        helper.assertTrue(Achievements.killAchievements(LotrPort.id("gondor_soldier")).contains("killGondorian"),
                "a Gondor soldier has no Gondorian Slayer");
        List<String> orc = Achievements.killAchievements(LotrPort.id("mordor_orc"));
        helper.assertTrue(orc.contains("killOrc") && orc.contains("killMordorOrc"), "a Mordor orc grants " + orc);
        ServerPlayer player = player(helper);
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        LotrNpc soldier = LotrNpc.spawn(helper.getLevel(), LotrPort.id("gondor_soldier"), at.x, at.y, at.z)
                .orElseThrow();
        soldier.setNoAi(true);
        soldier.hurt(helper.getLevel().damageSources().playerAttack(player), 10000f);
        helper.assertTrue(Achievements.has(player, "killGondorian"), "killing a Gondor soldier didn't grant it");
        helper.succeed();
    }

    /**
     * A travelling trader comes with its guards, all marked to leave at the end of its stay, and once the day is over
     * they are gone. Every trader file names an NPC type that exists.
     */
    @GameTest(template = EMPTY, timeoutTicks = 100)
    public static void travellingTraderComesWithGuardsAndLeaves(GameTestHelper helper) {
        helper.assertTrue(TravellingTraders.traders().size() >= 10, "only " + TravellingTraders.traders().size()
                + " travelling traders loaded");
        for (var e : TravellingTraders.traders().entrySet()) {
            helper.assertTrue(com.porcupinestudios.lotrport.npc.NpcData.type(e.getValue().npc()).isPresent(),
                    e.getKey() + " names no NPC type " + e.getValue().npc());
            e.getValue().escort().ifPresent(g -> helper.assertTrue(
                    com.porcupinestudios.lotrport.npc.NpcData.type(g).isPresent(), e.getKey() + "'s guard " + g));
        }
        ServerPlayer player = player(helper);
        var t = TravellingTraders.traders().get(LotrPort.id("dale_merchant"));
        helper.assertTrue(t != null, "no Dale merchant");
        LotrNpc trader = TravellingTraders.visit(helper.getLevel(), player, t, true).orElseThrow(
                () -> new AssertionError("the Dale merchant found no room"));
        helper.assertTrue(trader.getPersistentData().contains(TravellingTraders.LEAVES_AT), "trader not marked");
        TravellingTraders.Visit visit = TravellingTraders.State.get(helper.getLevel().getServer()).visits().stream()
                .filter(v -> v.trader().equals(trader.getUUID())).findFirst().orElseThrow();
        helper.assertTrue(visit.escorts().size() >= t.escortsMin(), "only " + visit.escorts().size() + " guards");
        // end the visit now: its leaving time becomes this tick
        long now = helper.getLevel().getGameTime();
        trader.getPersistentData().putLong(TravellingTraders.LEAVES_AT, now);
        TravellingTraders.State.get(helper.getLevel().getServer()).endNow(trader.getUUID(), now);
        helper.runAfterDelay(25, () -> {
            helper.assertTrue(trader.isRemoved(), "the trader didn't leave");
            for (UUID id : visit.escorts()) {
                Entity g = helper.getLevel().getEntity(id);
                helper.assertTrue(g == null || g.isRemoved(), "a guard stayed behind");
            }
            helper.succeed();
        });
    }
}
