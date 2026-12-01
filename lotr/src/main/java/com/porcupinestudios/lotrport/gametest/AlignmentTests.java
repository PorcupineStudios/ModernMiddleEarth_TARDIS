package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.faction.Alignment;
import com.porcupinestudios.lotrport.faction.AlignmentHud;
import com.porcupinestudios.lotrport.border.Borders;
import com.porcupinestudios.lotrport.faction.FactionInfluence;
import com.porcupinestudios.lotrport.faction.FactionKills;
import com.porcupinestudios.lotrport.faction.Factions;
import com.porcupinestudios.lotrport.faction.FactionScreens;
import com.porcupinestudios.lotrport.faction.Pledges;
import com.porcupinestudios.lotrport.net.FactionNet;
import com.porcupinestudios.lotrport.npc.LotrNpc;
import com.porcupinestudios.lotrport.player.PlayerLotrData;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * LOTR's alignment rules (LOTRPlayerData.addAlignment, the pledge rules, the drain) and the Factions screen's view:
 * kills are worth each NPC's own value, losses grow with standing, civilians are only worth something to factions
 * that approve of war crimes, gains halve at the pledge rank until pledged, mortal enemies block a pledge, a broken
 * pledge costs two ranks and a cooldown, and a pledge breaks when the player no longer qualifies.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AlignmentTests {
    private static final String EMPTY = "empty";
    private static final ResourceLocation GONDOR = LotrPort.id("gondor");
    private static final ResourceLocation ROHAN = LotrPort.id("rohan");
    private static final ResourceLocation MORDOR = LotrPort.id("mordor");
    private static final ResourceLocation RHUDEL = LotrPort.id("rhudel");

    private AlignmentTests() {}

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 here = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.moveTo(here.x, here.y, here.z);
        return player;
    }

    private static LotrNpc npc(GameTestHelper helper, String type) {
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 2, 2.5));
        LotrNpc npc = LotrNpc.spawn(helper.getLevel(), LotrPort.id(type), at.x, at.y, at.z).orElseThrow();
        npc.setNoAi(true);
        return npc;
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.001f;
    }

    /**
     * A kill is worth the NPC's own value (a Gondor soldier 2, LOTR's getAlignmentBonus), its own faction always pays
     * it, and the loss grows with the standing it comes off: at 500, ten times (LOTR's scalePenalty, 500 / 50).
     */
    @GameTest(template = EMPTY)
    public static void killsCostTheNpcsValueScaledByStanding(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LotrNpc soldier = npc(helper, "gondor_soldier");
        helper.assertTrue(soldier.npcType().conduct().alignmentBonus().orElse(0f) == 2f,
                "a Gondor soldier isn't worth LOTR's 2");
        FactionKills.killed(player, soldier);
        helper.assertTrue(near(Alignment.get(player, GONDOR), -2f), "at 0 the kill cost "
                + Alignment.get(player, GONDOR) + ", want -2");
        Alignment.set(player, GONDOR, 500f);
        FactionKills.killed(player, soldier);
        helper.assertTrue(near(Alignment.get(player, GONDOR), 480f), "at 500 the kill left "
                + Alignment.get(player, GONDOR) + ", want 480");
        soldier.discard();
        helper.succeed();
    }

    /**
     * Killing a civilian (an Easterling townsman) earns nothing with Gondor, which doesn't approve of war crimes,
     * though a Gondor soldier stands by; an Easterling warrior earns its 2. Rhûdel pays either way.
     */
    @GameTest(template = EMPTY)
    public static void civiliansAreWorthNothingToFactionsAgainstWarCrimes(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        LotrNpc witness = npc(helper, "gondor_soldier");
        LotrNpc townsman = npc(helper, "easterling");
        helper.assertTrue(townsman.npcType().conduct().civilian(), "an Easterling isn't a civilian");
        FactionKills.killed(player, townsman);
        helper.assertTrue(Alignment.get(player, GONDOR) == 0f, "Gondor rewarded killing a civilian");
        helper.assertTrue(near(Alignment.get(player, RHUDEL), -1f), "Rhudel didn't pay for its townsman");
        LotrNpc warrior = npc(helper, "easterling_warrior");
        FactionKills.killed(player, warrior);
        helper.assertTrue(near(Alignment.get(player, GONDOR), 2f), "an Easterling warrior earned "
                + Alignment.get(player, GONDOR) + " with Gondor, want 2");
        witness.discard();
        townsman.discard();
        warrior.discard();
        helper.succeed();
    }

    /**
     * Gains halve once the player has the pledge rank without pledging; pledged, they come whole; and gains with a
     * mortal enemy of the pledged faction stop at 0.
     */
    @GameTest(template = EMPTY)
    public static void gainsHalveAtThePledgeRankAndStopAtZeroWithItsEnemies(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, GONDOR, 100f); // the pledge rank (at-arms)
        Alignment.earn(player, GONDOR, 10f);
        helper.assertTrue(near(Alignment.get(player, GONDOR), 105f), "unpledged gain wasn't halved: "
                + Alignment.get(player, GONDOR));
        helper.assertTrue(Pledges.pledge(player, GONDOR) == Pledges.Result.PLEDGED, "could not pledge");
        Alignment.earn(player, GONDOR, 10f);
        helper.assertTrue(near(Alignment.get(player, GONDOR), 115f), "pledged gain was cut: "
                + Alignment.get(player, GONDOR));
        Alignment.set(player, MORDOR, -3f);
        Alignment.earn(player, MORDOR, 10f);
        helper.assertTrue(near(Alignment.get(player, MORDOR), 0f), "Mordor rose past 0 while pledged to Gondor");
        helper.assertTrue(Pledges.enemyLimited(player, MORDOR), "Mordor isn't limited by the pledge");
        helper.succeed();
    }

    /** Standing above 0 with a mortal enemy (Mordor) blocks a pledge to Gondor until it's gone. */
    @GameTest(template = EMPTY)
    public static void mortalEnemiesBlockAPledge(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, GONDOR, 150f);
        Alignment.set(player, MORDOR, 5f);
        helper.assertTrue(Pledges.pledge(player, GONDOR) == Pledges.Result.ENEMIES, "pledged despite Mordor");
        helper.assertTrue(Pledges.preventing(player, GONDOR).stream().anyMatch(f -> f.id().equals(MORDOR)),
                "Mordor isn't listed as preventing it");
        Alignment.set(player, MORDOR, 0f);
        helper.assertTrue(Pledges.pledge(player, GONDOR) == Pledges.Result.PLEDGED, "could not pledge after");
        helper.succeed();
    }

    /** Breaking a pledge at 600 (Knight) drops to two ranks down (at-arms, 100) and starts the cooldown. */
    @GameTest(template = EMPTY)
    public static void aBrokenPledgeCostsTwoRanksAndACooldown(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, GONDOR, 600f);
        helper.assertTrue(Pledges.pledge(player, GONDOR) == Pledges.Result.PLEDGED, "could not pledge");
        Pledges.unpledge(player);
        helper.assertTrue(Pledges.pledge(player).isEmpty(), "still pledged");
        helper.assertTrue(near(Alignment.get(player, GONDOR), 100f), "after breaking it: "
                + Alignment.get(player, GONDOR) + ", want 100");
        PlayerLotrData.Pledging p = player.getData(LotrRegistries.PLAYER_DATA).pledging();
        helper.assertTrue(p.broken().equals(java.util.Optional.of(GONDOR)), "the broken pledge isn't remembered");
        // 36000 ticks, plus 180000 * (600 - 100) / 5000
        helper.assertTrue(p.cooldownLength() == 36000 + 18000, "cooldown " + p.cooldownLength());
        helper.assertTrue(Pledges.pledge(player, GONDOR) == Pledges.Result.COOLDOWN, "pledged again at once");
        helper.succeed();
    }

    /** A pledge breaks by itself when standing falls below the pledge rank. */
    @GameTest(template = EMPTY)
    public static void aPledgeBreaksWhenStandingFalls(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, ROHAN, 150f);
        helper.assertTrue(Pledges.pledge(player, ROHAN) == Pledges.Result.PLEDGED, "could not pledge");
        Alignment.set(player, ROHAN, 20f);
        helper.assertTrue(Pledges.pledge(player).isEmpty(), "the pledge held below its rank");
        helper.assertTrue(Pledges.cooldownLeft(player) > 0, "no cooldown after the pledge broke");
        helper.succeed();
    }

    /** Killing the pledged faction's people: the first kill warns, a second soon after breaks the pledge. */
    @GameTest(template = EMPTY)
    public static void killingYourOwnSideTwiceBreaksThePledge(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, GONDOR, 1000f);
        helper.assertTrue(Pledges.pledge(player, GONDOR) == Pledges.Result.PLEDGED, "could not pledge");
        LotrNpc soldier = npc(helper, "gondor_soldier");
        FactionKills.killed(player, soldier);
        helper.assertTrue(Pledges.pledgedTo(player, GONDOR), "one kill broke the pledge");
        FactionKills.killed(player, soldier);
        helper.assertTrue(Pledges.pledge(player).isEmpty(), "two kills didn't break the pledge");
        soldier.discard();
        helper.succeed();
    }

    /** The drain: standing above 0 with Gondor and Mordor (mortal enemies) costs each 5, never past 0. */
    @GameTest(template = EMPTY)
    public static void friendsOfMortalEnemiesDrain(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, GONDOR, 100f);
        Alignment.set(player, MORDOR, 3f);
        int drained = AlignmentHud.drainNow(player);
        helper.assertTrue(drained >= 2, "drained " + drained + " factions");
        helper.assertTrue(near(Alignment.get(player, GONDOR), 95f), "Gondor " + Alignment.get(player, GONDOR));
        helper.assertTrue(near(Alignment.get(player, MORDOR), 0f), "Mordor " + Alignment.get(player, MORDOR));
        helper.assertTrue(AlignmentHud.drainNow(player) == 0, "drained with no mortal enemies left in favour");
        helper.succeed();
    }

    /** The Factions screen's view: Gondor first, with its ranks, pledge rank, map, allies and the player's record. */
    @GameTest(template = EMPTY)
    public static void factionsScreenShowsEachFaction(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Alignment.set(player, GONDOR, 120f);
        Alignment.record(player, GONDOR, s -> s.addTrade());
        FactionNet.View view = FactionScreens.view(player, GONDOR.toString(), true);
        helper.assertTrue(view.first().equals(GONDOR.toString()), "first is " + view.first());
        FactionNet.Entry gondor = view.factions().stream().filter(e -> e.id().equals(GONDOR.toString())).findFirst()
                .orElseThrow();
        helper.assertTrue(gondor.ranks().size() == 8, gondor.ranks().size() + " ranks");
        helper.assertTrue(gondor.pledgeAlignment() == 100f, "pledge at " + gondor.pledgeAlignment());
        helper.assertTrue(gondor.mapRadius() > 0, "no map");
        helper.assertTrue(gondor.related("ally").contains(ROHAN.toString()), "Rohan isn't an ally");
        helper.assertTrue(gondor.related("mortal_enemy").contains(MORDOR.toString()), "Mordor isn't a mortal enemy");
        helper.assertTrue(gondor.alignment() == 120f && gondor.stats().trades() == 1, "record " + gondor.stats());
        helper.assertTrue(gondor.influenceBlocks() == 60 * 128, "Gondor's reach " + gondor.influenceBlocks());
        helper.assertTrue(view.factions().stream().noneMatch(e -> e.id().equals("lotr_port:hostile")),
                "a fixed faction is listed");
        helper.succeed();
    }

    /**
     * Each faction's word reaches past its land on the border map by its own influence range: Hobbits 8 map pixels,
     * Gondor 60, the Rangers 150. On the Rangers' land (the Angle) a kill counts in full, and 40 pixels out still
     * counts for most of it; Fangorn's (range 5) is gone a few pixels past its eaves. Gundabad, which holds no land on
     * the border map, counts LOTR's control zones as its land.
     */
    @GameTest(template = EMPTY)
    public static void influenceReachesPastBordersByEachFactionsRange(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ResourceLocation rangers = LotrPort.id("ranger_north");
        ResourceLocation fangorn = LotrPort.id("fangorn");
        int hobbitRange = Factions.get(server, LotrPort.id("hobbit")).orElseThrow().influenceRange();
        int gondorRange = Factions.get(server, GONDOR).orElseThrow().influenceRange();
        int rangerRange = Factions.get(server, rangers).orElseThrow().influenceRange();
        helper.assertTrue(hobbitRange < gondorRange && gondorRange < rangerRange,
                "ranges hobbit " + hobbitRange + ", Gondor " + gondorRange + ", Rangers " + rangerRange);

        int angle = firstPixelHeldBy(server, rangers);
        helper.assertTrue(angle >= 0, "the Rangers hold no land");
        helper.assertTrue(FactionInfluence.strengthAt(server, angle, rangers) == 1f, "not full on the Rangers' land");
        int out = eastUntil(server, angle, rangers, 40f);
        float d = FactionInfluence.distanceAt(server, out, rangers).orElse(-1f);
        float s = FactionInfluence.strengthAt(server, out, rangers);
        helper.assertTrue(d >= 40f && Math.abs(s - (1f - d / rangerRange)) < 1e-4,
                "40 pixels out: distance " + d + ", strength " + s);

        int eaves = firstPixelHeldBy(server, fangorn);
        helper.assertTrue(eaves >= 0, "Fangorn holds no land");
        int past = eastUntil(server, eaves, fangorn, 1000f); // walks until Fangorn's reach ends
        helper.assertTrue(FactionInfluence.strengthAt(server, past, fangorn) == 0f, "Fangorn's reach never ended");
        int walked = past % MiddleEarthMap.get().width() - eaves % MiddleEarthMap.get().width();
        helper.assertTrue(walked > 0, "no walk past Fangorn");

        ResourceLocation gundabad = LotrPort.id("gundabad");
        var zone = Factions.definitions().get(gundabad).controlZones().get(0);
        int centre = (int) zone.z() * MiddleEarthMap.get().width() + (int) zone.x();
        helper.assertTrue(FactionInfluence.strengthAt(server, centre, gundabad) == 1f,
                "Gundabad's control zone isn't its land");
        helper.succeed();
    }

    /** The first pixel (row by row, every other one) the faction holds now, or -1. */
    private static int firstPixelHeldBy(MinecraftServer server, ResourceLocation faction) {
        MiddleEarthMap map = MiddleEarthMap.get();
        Borders borders = Borders.get(server);
        for (int z = 0; z < map.height(); z += 2) {
            for (int x = 0; x < map.width(); x += 2) {
                int i = z * map.width() + x;
                if (borders.owner(i).filter(faction::equals).isPresent()) {
                    return i;
                }
            }
        }
        return -1;
    }

    /**
     * Walks east from a pixel until the faction's land is at least {@code distance} away or out of its reach; returns
     * that pixel.
     */
    private static int eastUntil(MinecraftServer server, int from, ResourceLocation faction, float distance) {
        MiddleEarthMap map = MiddleEarthMap.get();
        int p = from;
        for (int step = 0; step < 600 && (p + 1) % map.width() != 0; step++) {
            p++;
            java.util.Optional<Float> d = FactionInfluence.distanceAt(server, p, faction);
            if (d.isEmpty() || d.get() >= distance) {
                return p;
            }
        }
        return p;
    }
}
