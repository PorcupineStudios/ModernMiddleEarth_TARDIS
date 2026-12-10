package com.porcupinestudios.tardisrb.gametest;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.block.ExteriorBlock;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.net.WorkshopNet;
import com.porcupinestudios.tardisrb.progression.Cost;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Unlocks;
import com.porcupinestudios.tardisrb.repair.Repairs;
import com.porcupinestudios.tardisrb.repair.WorldDamage;
import com.porcupinestudios.tardisrb.research.Researching;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** TARDIS phase 3: repairs from the repair tree, timed research, the box's look, explosion damage. */
@GameTestHolder(TardisRB.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RepairLoopTests {
    private static final String PLATFORM = "platform";
    private static final ResourceLocation NAVIGATION = TardisRB.id("navigation");
    private static final ResourceLocation HULL = TardisRB.id("hull");

    private RepairLoopTests() {}

    static ServerPlayer crew(GameTestHelper helper, String id) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(
                id.getBytes(java.nio.charset.StandardCharsets.UTF_8)), "tardis_" + id));
        p.getInventory().clearContent();
        p.getAbilities().instabuild = false;
        return p;
    }

    static void give(ServerPlayer player, Cost cost) {
        for (Cost.ItemCost c : cost.items()) {
            ItemStack stack = c.ingredient().getItems()[0].copy();
            stack.setCount(c.count());
            player.getInventory().add(stack);
        }
    }

    static int look(GameTestHelper helper, TardisRecord t) {
        return helper.getLevel().getBlockState(t.location().get().pos()).getValue(ExteriorBlock.LOOK);
    }

    static WorkshopNet.Entry node(WorkshopNet.WorkshopView view, ResourceLocation id) {
        return view.entries().stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow();
    }

    static WorkshopNet.Entry subsystem(WorkshopNet.WorkshopView view, String path) {
        return view.entries().stream().filter(e -> e.kind() == WorkshopNet.REPAIR && e.title().equals(path))
                .findFirst().orElseThrow();
    }

    /**
     * Phase 3 done-when (reworked 2026-11-19 for the upgrade tree): repairing navigation from the tree and buying
     * one upgrade (hop calibration, at once: no research time) raise the jump range, the box's look changes, and the
     * tree shows each node's level / max and exactly what the next level changes.
     */
    @GameTest(template = PLATFORM)
    public static void repairingFromTheTreeAndResearchingANodeRaiseRangeAndChangeTheLook(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer player = crew(helper, "loop");
        TardisRecord t = WreckTests.onPlatform(helper, Optional.of(player));
        ResourceLocation repair = TardisRB.id("navigation_1");
        ResourceLocation node = TardisRB.id("hop_calibration");
        helper.assertTrue(Unlocks.stat(t, "range") == 0, "the wreck already has range");
        helper.assertTrue(look(helper, t) == 0, "the wreck doesn't look wrecked");

        WorkshopNet.WorkshopView before = WorkshopNet.view(player, t, "");
        WorkshopNet.Entry nav = subsystem(before, "navigation");
        helper.assertTrue(nav.id().equals(repair) && nav.state() == WorkshopNet.AVAILABLE,
                "navigation's next repair isn't navigation 1");
        helper.assertTrue(nav.level() == 0 && nav.max() == 4, "navigation shows " + nav.level() + "/" + nav.max());
        helper.assertTrue(nav.outcome().stream().anyMatch(c -> c.key().equals("range") && c.before() == 0
                && c.after() > 0), "the tree doesn't say the repair gives range");
        helper.assertTrue(node(before, node).parents().equals(TardisContent.research(node).orElseThrow()
                .parents()), "the research node lost its parents");
        helper.assertTrue(before.entries().stream().noneMatch(e -> e.kind() > WorkshopNet.RESEARCH), "rooms shown");
        helper.assertFalse(WorkshopNet.act(player, t, WorkshopNet.REPAIR, repair).done(), "repaired with empty hands");
        give(player, TardisContent.get().cost(TardisContent.repair(repair).orElseThrow().cost()));
        FlightReady.afford(t, TardisContent.get().cost(TardisContent.repair(repair).orElseThrow().cost()));
        Repairs.Outcome fixed = WorkshopNet.act(player, t, WorkshopNet.REPAIR, repair);
        helper.assertTrue(fixed.done(), "repair failed: " + fixed.problem().map(c -> c.getString()).orElse(""));
        helper.assertTrue(subsystem(WorkshopNet.view(player, t, ""), "navigation").level() == 1,
                "the tree doesn't show navigation at level 1");
        double afterPart = Unlocks.stat(t, "range");
        helper.assertTrue(afterPart > 0, "the repair gave no range");
        helper.assertTrue(look(helper, t) > 0, "the box looks the same after the repair");

        give(player, TardisContent.get().cost(TardisContent.research(node).orElseThrow().level(1).cost()));
        FlightReady.afford(t, TardisContent.get().cost(TardisContent.research(node).orElseThrow().level(1).cost()));
        Repairs.Outcome bought = Researching.start(server, t, node, Optional.of(player));
        if (!bought.done()) {
            helper.fail("upgrade not bought: " + bought.problem().get().getString());
        }
        helper.assertTrue(t.researchLevel(node) == 1, "the upgrade isn't done at once");
        helper.assertTrue(Unlocks.stat(t, "range") > afterPart, "the upgrade gave no range");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anExplosionByTheBoxLowersTheHull(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TardisRecord t = WreckTests.onPlatform(helper, Optional.empty());
        FlightReady.energy(t);
        helper.assertTrue(Repairs.attempt(server, t, TardisRB.id("hull_1"), Optional.empty()).done(), "hull repair");
        helper.assertTrue(Unlocks.level(t, HULL) == 1, "hull not repaired");
        int patched = look(helper, t);
        helper.assertTrue(patched >= 2, "a patched hull doesn't change the look: " + patched);
        WorldDamage.explosion(helper.getLevel(), t.location().get().pos().getCenter().add(2, 0, 0));
        helper.assertTrue(Unlocks.level(t, HULL) == 0, "the explosion did no damage");
        helper.assertTrue(t.repairedLevel(HULL) == 1 && t.repairs().contains(TardisRB.id("hull_1")),
                "damage forgot the repair");
        helper.assertTrue(look(helper, t) < patched, "the box still looks patched");
        WorldDamage.explosion(helper.getLevel(), t.location().get().pos().getCenter().add(40, 0, 0));
        helper.assertTrue(Unlocks.level(t, NAVIGATION) == 0, "far explosion");
        helper.succeed();
    }

    /** Stage 4: colonist researchers (through the shared API) make running research finish sooner. */
    @GameTest(template = PLATFORM)
    public static void researchersSpeedUpResearch(GameTestHelper helper) {
        TardisRecord t = WreckTests.onPlatform(helper, Optional.empty());
        long now = helper.getLevel().getServer().overworld().getGameTime();
        ResourceLocation node = TardisRB.id("hop_calibration");
        t.startResearch(new TardisRecord.ResearchJob(node, now + 200));
        helper.assertTrue(Researching.bonusTicks(0, 100) == 0, "no researchers still helped");
        long bonus = Researching.bonusTicks(2, 100);
        double speed = TardisContent.tuning().research().speedPerResearcher();
        helper.assertTrue(bonus == Math.round(100 * 2 * speed), "bonus " + bonus);
        helper.assertTrue(Researching.bonusTicks(99, 100) == Researching.bonusTicks(
                TardisContent.tuning().research().maxResearchers(), 100), "the researcher cap didn't hold");
        t.hurryResearch(bonus);
        helper.assertTrue(t.researching().get().finishAt() == now + 200 - bonus,
                "finish at " + t.researching().get().finishAt());
        helper.succeed();
    }

    /** 2026-11-19: hop range 0 / 1k / 10k / 50k / 100k by navigation level; the flight speed upgrade adds up per level. */
    @GameTest(template = PLATFORM)
    public static void hopRangesAndSpeedUpgrades(GameTestHelper helper) {
        TardisRecord t = WreckTests.onPlatform(helper, Optional.empty());
        double[] ranges = {1000, 10000, 50000, 100000};
        for (int n = 1; n <= 3; n++) { // level 4 waits for a milestone (start_cap 3)
            t.applyRepair(TardisRB.id("navigation_" + n), TardisContent.repair(TardisRB.id("navigation_" + n)).orElseThrow());
            helper.assertTrue(Unlocks.stat(t, "range") == ranges[n - 1], "navigation " + n + " gives range "
                    + Unlocks.stat(t, "range"));
        }
        helper.assertTrue(TardisContent.get().subsystems().get(NAVIGATION).value(4, "range") == 100000,
                "navigation 4 isn't 100k");
        ResourceLocation speed = TardisRB.id("flight_speed");
        t.advanceResearch(speed);
        t.advanceResearch(speed);
        helper.assertTrue(t.researchLevel(speed) == 2, "flight speed is at level " + t.researchLevel(speed));
        helper.assertTrue(Math.abs(Unlocks.stat(t, "flight_speed") - 0.5) < 1e-9,
                "two flight speed levels give " + Unlocks.stat(t, "flight_speed"));
        helper.succeed();
    }
}
