package com.porcupinestudios.lotrport.gametest;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.net.MapNet;
import com.porcupinestudios.lotrport.registry.LotrRegistries;
import com.porcupinestudios.lotrport.social.Fellowships;
import com.porcupinestudios.lotrport.social.Social;
import com.porcupinestudios.lotrport.travel.CustomWaypoint;
import com.porcupinestudios.lotrport.travel.CustomWaypoints;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * LOTR's custom waypoints: the limit (5 + 1 per 5 achievements), making, renaming and deleting, sharing with a
 * fellowship, a shared waypoint opening only near it, hiding, travel to it, and the map data that carries them.
 * Waypoints can only be made in Middle-earth, so where the test level isn't Middle-earth the tests check that
 * making one is refused and stop there.
 */
@GameTestHolder(LotrPort.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("deprecation") // makeMockServerPlayerInLevel, as the other tests use
public final class CustomWaypointTests {
    private CustomWaypointTests() {}

    @GameTest(template = "empty")
    public static void settingsLoadWithLotrsDefaults(GameTestHelper helper) {
        helper.assertTrue(CustomWaypoints.loadProblems().isEmpty(), "problems: " + CustomWaypoints.loadProblems());
        var s = CustomWaypoints.settings();
        helper.assertTrue(s.base() == 5 && s.achievementsPerExtra() == 5 && s.unlockRange() == 1000,
                "custom waypoint settings aren't LOTR's: " + s);
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        helper.assertTrue(CustomWaypoints.max(p) >= 5, "fewer than 5 custom waypoints allowed");
        // map ids go there and back
        UUID u = UUID.randomUUID();
        var id = CustomWaypoints.markId(u, 7);
        helper.assertTrue(CustomWaypoints.parse(id).map(e -> e.getKey().equals(u) && e.getValue() == 7).orElse(false),
                "a custom waypoint's map id didn't parse back: " + id);
        helper.assertTrue(CustomWaypoints.parse(LotrPort.id("hobbiton")).isEmpty(), "a standard waypoint parsed");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void makeRenameDeleteAndTravel(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        CustomWaypoints cwp = CustomWaypoints.get(helper.getLevel().getServer());
        if (!LotrDimensions.isMiddleEarth(helper.getLevel())) {
            helper.assertTrue(!cwp.create(p, "Camp").ok(), "a custom waypoint was made outside Middle-earth");
            helper.succeed();
            return;
        }
        UUID me = p.getUUID();
        helper.assertTrue(!cwp.create(p, "   ").ok(), "a blank name was taken");
        helper.assertTrue(cwp.create(p, "  Camp  ").ok(), "couldn't make a waypoint");
        CustomWaypoint wp = cwp.own(me).getFirst();
        helper.assertTrue(wp.name().equals("Camp") && wp.pos().equals(p.blockPosition()),
                "the waypoint isn't where the player stood, or its name wasn't trimmed: " + wp);
        helper.assertTrue(cwp.rename(p, wp.id(), "Old Camp").ok()
                && cwp.find(me, wp.id()).orElseThrow().name().equals("Old Camp"), "rename failed");
        // the limit: 5 (no achievements), counted before making
        while (cwp.own(me).size() < CustomWaypoints.max(p)) {
            helper.assertTrue(cwp.create(p, "Spare").ok(), "couldn't make a waypoint under the limit");
        }
        helper.assertTrue(!cwp.create(p, "One too many").ok(), "the limit didn't hold");
        // travel there from elsewhere, then the wait applies
        p.setData(LotrRegistries.TRAVEL, p.getData(LotrRegistries.TRAVEL).ready());
        BlockPos at = wp.pos();
        p.teleportTo(at.getX() + 40.5, at.getY() + 5, at.getZ() + 0.5);
        helper.assertTrue(cwp.problem(p, me, wp.id()).isEmpty(), "travel refused: " + cwp.problem(p, me, wp.id()));
        helper.assertTrue(cwp.travel(p, me, wp.id()), "didn't travel");
        helper.assertTrue(Math.abs(p.getX() - (at.getX() + 0.5)) < 1 && Math.abs(p.getZ() - (at.getZ() + 0.5)) < 1,
                "landed in the wrong column");
        helper.assertTrue(cwp.problem(p, me, wp.id()).isPresent(), "no wait after travelling");
        // the map carries them
        MapNet.MapData data = MapNet.data(p);
        helper.assertTrue(data.custom().customs().size() == cwp.own(me).size()
                && data.marks().stream().anyMatch(m -> m.id().equals(CustomWaypoints.markId(me, wp.id()))),
                "the map is missing custom waypoints");
        // delete them all
        for (CustomWaypoint w : cwp.own(me)) {
            helper.assertTrue(cwp.delete(p, w.id()).ok(), "delete failed");
        }
        helper.assertTrue(cwp.own(me).isEmpty() && !cwp.delete(p, wp.id()).ok(), "deleting went wrong");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void sharedWithAFellowshipOpensNearby(GameTestHelper helper) {
        ServerPlayer owner = helper.makeMockServerPlayerInLevel();
        ServerPlayer member = helper.makeMockServerPlayerInLevel();
        ServerPlayer outsider = helper.makeMockServerPlayerInLevel();
        if (!LotrDimensions.isMiddleEarth(helper.getLevel())) {
            helper.succeed();
            return;
        }
        var server = helper.getLevel().getServer();
        CustomWaypoints cwp = CustomWaypoints.get(server);
        String name = "Rangers" + owner.getUUID().toString().substring(0, 6);
        helper.assertTrue(Fellowships.act(owner, Fellowships.Kind.CREATE, Optional.empty(), name).ok(),
                "couldn't make a fellowship");
        Social.Group g = Social.get(server).group(owner.getUUID(), name).orElseThrow();
        try {
            Social.get(server).put(g.withInvite(member.getUUID(), true)); // mock players can't be looked up by name
            helper.assertTrue(Fellowships.act(member, Fellowships.Kind.ACCEPT, Optional.of(g.id()), "").ok(),
                    "the member couldn't join");
            helper.assertTrue(cwp.create(owner, "Weather Hills camp").ok(), "couldn't make a waypoint");
            CustomWaypoint wp = cwp.own(owner.getUUID()).getLast();
            helper.assertTrue(!cwp.share(outsider, wp.id(), g.id(), true).ok(), "someone else's waypoint shared");
            helper.assertTrue(cwp.share(owner, wp.id(), g.id(), true).ok(), "couldn't share with the fellowship");
            helper.assertTrue(!cwp.share(owner, wp.id(), g.id(), true).ok(), "shared twice");
            helper.assertTrue(cwp.seenBy(server, outsider.getUUID()).isEmpty(), "an outsider sees it");
            var seen = cwp.seenBy(server, member.getUUID());
            helper.assertTrue(seen.size() == 1 && !seen.getFirst().unlocked(), "the member doesn't see it locked");
            // far away: still locked; near it: open
            BlockPos at = wp.pos();
            member.teleportTo(at.getX() + 1500.5, at.getY(), at.getZ() + 0.5);
            helper.assertTrue(cwp.unlockNearby(member) == 0 && cwp.problem(member, owner.getUUID(), wp.id())
                    .isPresent(), "opened from 1500 blocks away");
            member.teleportTo(at.getX() + 900.5, at.getY(), at.getZ() + 0.5);
            helper.assertTrue(cwp.unlockNearby(member) == 1, "didn't open within 1000 blocks");
            helper.assertTrue(cwp.seenBy(server, member.getUUID()).getFirst().unlocked(), "not kept open");
            // hiding
            helper.assertTrue(cwp.hide(member, owner.getUUID(), wp.id(), true).ok()
                    && cwp.seenBy(server, member.getUUID()).getFirst().hidden(), "couldn't hide it");
            helper.assertTrue(!cwp.hide(outsider, owner.getUUID(), wp.id(), true).ok(), "an outsider hid it");
            // the member leaves: it's gone for them
            Fellowships.act(member, Fellowships.Kind.LEAVE, Optional.of(g.id()), "");
            helper.assertTrue(cwp.seenBy(server, member.getUUID()).isEmpty(), "still shared after leaving");
            cwp.delete(owner, wp.id());
        } finally {
            Social.get(server).remove(g.id());
        }
        helper.succeed();
    }
}
