package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.sim.Caravans;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.TradeRoutes;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.world.PlaqueBlock;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Caravan routes ({@code docs/plans/ring-realms-trade.md}, done-when 5): a route follows a road where one runs; a
 * river with no bridge blocks it; a bridge registered on its plaque lets it cross; breaking the deck blocks it again.
 * The grid is two blocks a cell here so a 44-block field holds a road and a river.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RouteTests {
    private RouteTests() {}

    private static void routeSettings() {
        Defs.overrideSettings(Settings.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"sim": {"hall_gap": 0}, "justice": {"crime": {"desert_per_day": 0}},
                 "trade": {"routes": {"cell": 2, "margin": 0, "road_costs": [0.5, 0.4, 0.3], "keep_days": 0}}}
                """)).getOrThrow());
        TradeRoutes.forget();
    }

    private static void fill(GameTestHelper h, int x0, int x1, int z0, int z1, int y, Block b) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                h.setBlock(x, y, z, b);
            }
        }
    }

    @GameTest(template = "field", timeoutTicks = 200, skyAccess = true)
    public static void routesFollowRoadsAndNeedBridges(GameTestHelper h) {
        ground(h, 44);
        UUID owner = UUID.randomUUID();
        Colony c = colony(h, owner);
        ServerLevel level = h.getLevel();
        Colony d = null;
        try {
            d = CaravanTests.bree(h, owner, 34, 34);
            routeSettings();
            // open ground: the straight way (sky access: else the runner's barrier roof is the surface)
            TradeRoutes.Route plain = TradeRoutes.route(level, c, d);
            check(plain.found() && plain.roadShare() == 0, "plain route: " + plain);

            // a road round two sides is cheaper than the straight way, and the route takes it
            fill(h, 0, 43, 0, 2, 0, Blocks.DIRT_PATH);
            fill(h, 34, 36, 0, 43, 0, Blocks.DIRT_PATH);
            TradeRoutes.forget();
            TradeRoutes.Route road = TradeRoutes.route(level, c, d);
            check(road.found() && road.length() < plain.length() && road.roadShare() > 0.8,
                    "road route " + road.length() + " (plain " + plain.length() + "), on road " + road.roadShare());
            fill(h, 0, 43, 0, 2, 0, Blocks.OAK_PLANKS);
            fill(h, 34, 36, 0, 43, 0, Blocks.OAK_PLANKS);

            // a river across the whole way, no bridge: no route, and the caravan can't be sent
            fill(h, 18, 20, 0, 43, 0, Blocks.WATER);
            TradeRoutes.forget();
            TradeRoutes.Route river = TradeRoutes.route(level, c, d);
            check(!river.found() && river.why().contains("water"), "crossed a river: " + river);
            check(Caravans.legTicks(level, c, d, 0) < 0, "a caravan leg across the river");

            // a deck over the river, land at both ends, registered on its plaque as a Bridge
            fill(h, 17, 21, 10, 12, 1, Blocks.OAK_PLANKS);
            h.setBlock(16, 2, 11, Blocks.OAK_PLANKS);
            BlockPos plaque = h.absolutePos(new BlockPos(17, 2, 11));
            level.setBlock(plaque, RRContent.PLAQUE.get().defaultBlockState()
                    .setValue(PlaqueBlock.FACING, Direction.EAST), 2);
            String msg = choose(level, c, plaque, "site:ringrealms:bridge").getString();
            check(c.sites.stream().anyMatch(TradeRoutes::bridge), "bridge refused: " + msg);
            TradeRoutes.Route over = TradeRoutes.route(level, c, d);
            check(over.found(), "no route over the bridge: " + over.why());
            check(Caravans.legTicks(level, c, d, 0) > 0, "no caravan leg over the bridge");

            // the deck broken over the water: the bridge stops counting
            fill(h, 18, 20, 10, 12, 1, Blocks.AIR);
            Places.recheck(level, c);
            check(c.openSites().stream().noneMatch(TradeRoutes::bridge), "a broken bridge still counts");
            TradeRoutes.Route broken = TradeRoutes.route(level, c, d);
            check(!broken.found(), "crossed a broken bridge");
        } finally {
            TradeRoutes.forget();
            end(h, c);
            if (d != null) {
                end(h, d);
            }
        }
        h.succeed();
    }
}
