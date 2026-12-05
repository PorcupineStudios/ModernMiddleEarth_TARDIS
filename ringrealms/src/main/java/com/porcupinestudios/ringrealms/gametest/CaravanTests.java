package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.sim.Caravans;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Founding;
import com.porcupinestudios.ringrealms.sim.Market;
import com.porcupinestudios.ringrealms.state.Caravan;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Caravan prefabs (done-when 4): a caravan formed from chosen colonists is sent by a rule naming it, travels, sells
 * at another colony's market, buys there, and comes home with the goods and its profit, its members back at work.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CaravanTests {
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation WHEAT = mc("wheat");
    private static final ResourceLocation BREAD = mc("bread");
    private static final ResourceLocation EMERALD = mc("emerald");

    private CaravanTests() {}

    private static ResourceLocation mc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    /** A second colony, "Bree", with a staffed market, at {@code (x, z)} of the test. */
    static Colony bree(GameTestHelper h, UUID owner, int x, int z) {
        ServerLevel level = h.getLevel();
        BlockPos hall = h.absolutePos(new BlockPos(x, 1, z));
        level.setBlock(hall, RRContent.TOWN_HALL.get().defaultBlockState(), 3);
        Founding.Result r = Founding.found(level, hall, owner, "Bree", true);
        check(r.ok(), "second colony: " + (r.ok() ? "" : r.problem().getString()));
        Colony d = r.colony();
        d.colonists.clear();
        for (var e : new java.util.ArrayList<>(d.stock.view().entrySet())) {
            d.stock.take(e.getKey(), e.getValue());
        }
        BlockPos plaque = room(h, x + 2, z + 2, x + 7, z + 7, o -> {
            h.setBlock(o.getX() + 2, 1, o.getZ() + 3, Blocks.BARREL);
            h.setBlock(o.getX() + 4, 1, o.getZ() + 4, Blocks.LECTERN);
        });
        String msg = choose(level, d, plaque, "room:ringrealms:market").getString();
        check(Market.room(d).isPresent(), "Bree's market refused: " + msg);
        settle(d, MAN, 3, level.getGameTime(), RandomSource.create(97));
        d.living().get(0).job = RingRealms.id("merchant");
        d.lastStep = level.getGameTime() + 1_000_000; // Bree itself isn't stepped here
        return d;
    }

    @GameTest(template = "field", timeoutTicks = 400)
    public static void caravanSentByRuleTradesAndComesHome(GameTestHelper h) {
        ground(h, 44);
        UUID owner = UUID.randomUUID();
        Colony c = colony(h, owner);
        ServerLevel level = h.getLevel();
        Colony d = null;
        try {
            d = bree(h, owner, 26, 26);
            d.stock.add(BREAD, 60);
            d.stock.add(EMERALD, 300);
            long now = level.getGameTime();
            settle(c, MAN, 4, now, RandomSource.create(93));
            c.level = 2; // caravan blocks unlock at level 2
            c.stock.add(WHEAT, 200);
            c.stock.add(mc("cooked_beef"), 200);
            c.stock.add(EMERALD, 20);
            Colonist merchant = c.living().get(0);
            Colonist guard = c.living().get(1);
            Map<UUID, String> members = new LinkedHashMap<>();
            members.put(merchant.id(), Caravan.MERCHANT);
            members.put(guard.id(), Caravan.GUARD);
            String why = Caravans.form(level, c, "Traders", members, 0);
            check(why == null, "form refused: " + why);
            check(Caravans.form(level, c, "Others", Map.of(merchant.id(), Caravan.MERCHANT), 0) != null,
                    "a colonist joined two caravans");
            var programs = RuleProgram.fromJson("""
                    [{"name": "trade", "body": [{"type": "if",
                      "cond": {"type": "logic", "op": "and",
                        "a": {"type": "compare", "op": ">", "a": {"type": "stock", "item": "minecraft:wheat"},
                              "b": {"type": "num", "value": 150}},
                        "b": {"type": "caravan", "name": "Traders", "reading": "home"}},
                      "then": [{"type": "send_caravan", "name": "Traders", "to": "Bree",
                        "sell": [{"item": "minecraft:wheat", "count": 100}],
                        "buy": [{"item": "minecraft:bread", "count": 10}]}]}]}]
                    """).getOrThrow();
            c.programs.addAll(programs);
            long period = Defs.settings().sim().periodTicks();
            ColonySim.step(level, c, now + period);
            check(Caravans.read(c, "Traders", "away", now) == 1, "not sent by the rule");
            check(c.stock.count(WHEAT) == 100, "wheat not loaded: " + c.stock.count(WHEAT));
            check(merchant.state.equals(Caravans.AWAY) && !merchant.working(), "the merchant stayed at work");
            check(Caravans.read(c, "Traders", "cargo", now) == 100, "cargo "
                    + Caravans.read(c, "Traders", "cargo", now));
            // a day later it has been there and back
            ColonySim.advance(level, c, now + ColonySim.DAY);
            Caravan t = Caravans.find(c, "Traders").orElseThrow();
            check(t.home(), "not home: " + (t.trip == null ? "" : "back " + t.trip.back + ", home at " + t.trip.home
                    + ", report " + t.trip.report));
            check(d.stock.count(WHEAT) > 0, "nothing sold at Bree: " + t.lastReport);
            check(c.stock.count(BREAD) == 10, "bread brought home: " + c.stock.count(BREAD) + "; " + t.lastReport);
            check(t.trips == 1 && t.lastProfit != 0, "profit " + t.lastProfit + ", trips " + t.trips);
            check(merchant.state.equals("ok") && merchant.working(), "the merchant isn't back at work: "
                    + merchant.state);
            check(guard.state.equals("ok"), "the guard isn't back: " + guard.state);
        } finally {
            end(h, c);
            if (d != null) {
                end(h, d);
            }
        }
        h.succeed();
    }

    /**
     * Caravans you can watch ({@code docs/plans/ring-realms-watch-parity.md}): a caravan gathers at the Hall before it
     * leaves; a viewer on its route sees its members there, put where its schedule says; they go when the viewer
     * goes; and watching never moves its times.
     */
    @GameTest(template = "field", timeoutTicks = 400)
    @SuppressWarnings("removal")
    public static void caravanGathersAndIsSeenOnItsRoute(GameTestHelper h) {
        ground(h, 44);
        UUID owner = UUID.randomUUID();
        Colony c = colony(h, owner);
        ServerLevel level = h.getLevel();
        Colony d = null;
        net.minecraft.world.entity.player.Player viewer = null;
        try {
            d = bree(h, owner, 30, 30);
            d.stock.add(EMERALD, 300);
            long now = level.getGameTime();
            settle(c, MAN, 3, now, RandomSource.create(95));
            c.stock.add(WHEAT, 200);
            Colonist merchant = c.living().get(0);
            Colonist guard = c.living().get(1);
            Map<UUID, String> members = new LinkedHashMap<>();
            members.put(merchant.id(), Caravan.MERCHANT);
            members.put(guard.id(), Caravan.GUARD);
            check(Caravans.form(level, c, "Traders", members, 0) == null, "form refused");
            String why = Caravans.send(level, c, "Traders", "Bree", java.util.List.of(new Caravan.Order(WHEAT, 100)),
                    java.util.List.of(), now);
            check(why == null, "send refused: " + why);
            Caravan t = Caravans.find(c, "Traders").orElseThrow();
            long depart = t.trip.depart;
            long arrive = t.trip.arrive;
            check(depart > now, "set off with no gathering");
            var hall = net.minecraft.world.phys.Vec3.atBottomCenterOf(c.hall());
            check(com.porcupinestudios.ringrealms.sim.CaravanBodies.at(c, t, now).distanceTo(hall) < 1,
                    "not gathering at the Hall");
            long mid = (depart + arrive) / 2;
            var at = com.porcupinestudios.ringrealms.sim.CaravanBodies.at(c, t, mid);
            check(at.distanceTo(hall) > 8, "halfway is still at the Hall: " + at);
            // a viewer stands where it should be halfway: its members are there
            com.porcupinestudios.ringrealms.sim.CaravanBodies.stow(level, c, t);
            viewer = h.makeMockServerPlayerInLevel();
            viewer.teleportTo(at.x, h.absolutePos(new BlockPos(0, 1, 0)).getY(), at.z);
            com.porcupinestudios.ringrealms.sim.CaravanBodies.tick(level, c, mid);
            check(com.porcupinestudios.ringrealms.sim.CaravanBodies.shown(c, t) == 2,
                    "members shown: " + com.porcupinestudios.ringrealms.sim.CaravanBodies.shown(c, t));
            var near = level.getEntitiesOfClass(com.porcupinestudios.ringrealms.body.ColonistEntity.class,
                    new net.minecraft.world.phys.AABB(at.x - 4, at.y - 64, at.z - 4, at.x + 4, at.y + 320, at.z + 4),
                    e -> c.id().equals(e.colonyId()));
            check(near.size() == 2, near.size() + " members where the schedule puts the caravan");
            // the viewer goes: so do the bodies; the trip's times never moved
            viewer.discard();
            viewer = null;
            com.porcupinestudios.ringrealms.sim.CaravanBodies.tick(level, c, mid);
            check(com.porcupinestudios.ringrealms.sim.CaravanBodies.shown(c, t) == 0, "bodies stayed unwatched");
            check(t.trip.depart == depart && t.trip.arrive == arrive, "watching moved the trip's times");
            ColonySim.advance(level, c, now + ColonySim.DAY);
            check(t.home(), "not home a day later");
        } finally {
            if (viewer != null) {
                viewer.discard();
            }
            end(h, c);
            if (d != null) {
                end(h, d);
            }
        }
        h.succeed();
    }
}
