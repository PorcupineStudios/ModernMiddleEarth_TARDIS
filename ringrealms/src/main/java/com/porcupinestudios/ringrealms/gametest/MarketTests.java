package com.porcupinestudios.ringrealms.gametest;

import static com.porcupinestudios.ringrealms.gametest.ColonyTests.check;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.choose;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.colony;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.end;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.ground;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.room;
import static com.porcupinestudios.ringrealms.gametest.ColonyTests.settle;

import com.mojang.authlib.GameProfile;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.CurrencyDef;
import com.porcupinestudios.ringrealms.sim.Market;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Memory;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Markets ({@code docs/plans/ring-realms-trade.md}, done-when 1 and 2): a player buys with coin and sells for it,
 * prices follow supply, and the lord's taking and giving follow the colony's policies.
 */
@GameTestHolder(RingRealms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MarketTests {
    private static final ResourceLocation MAN = RingRealms.id("man");
    private static final ResourceLocation BREAD = mc("bread");
    private static final ResourceLocation WHEAT = mc("wheat");
    private static final ResourceLocation EMERALD = mc("emerald");

    private MarketTests() {}

    private static ResourceLocation mc(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "trader"));
        p.setPos(h.absoluteVec(new Vec3(2, 1, 2)));
        p.getInventory().clearContent();
        return p;
    }

    /** A colony owned by the player with a staffed market and four others. */
    private static Colony market(GameTestHelper h, ServerPlayer owner) {
        ground(h, 24);
        Colony c = colony(h, owner.getUUID());
        BlockPos plaque = room(h, 4, 4, 9, 9, o -> {
            h.setBlock(o.getX() + 2, 1, o.getZ() + 3, Blocks.BARREL);
            h.setBlock(o.getX() + 4, 1, o.getZ() + 4, Blocks.LECTERN);
        });
        String msg = choose(h.getLevel(), c, plaque, "room:ringrealms:market").getString();
        check(Market.room(c).isPresent(), "market refused: " + msg);
        settle(c, MAN, 5, h.getLevel().getGameTime(), RandomSource.create(81));
        c.living().get(0).job = RingRealms.id("merchant");
        return c;
    }

    private static CurrencyDef emeralds() {
        CurrencyDef cur = Market.currency().orElse(null);
        check(cur != null && cur.coins().containsKey(EMERALD), "currency " + cur);
        return cur;
    }

    private static boolean remembers(Colonist c, String thought) {
        for (Memory m : c.memories) {
            if (m.thought().equals(RingRealms.id(thought))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Talk to people (plan ring-realms-ux.md, slice 4): a plain right-click on the merchant at work opens the market,
     * shift-right-click their card; anyone else, or a merchant away from the market, opens the card.
     */
    @GameTest(template = "field")
    public static void clickMerchantToTrade(GameTestHelper h) {
        ServerPlayer p = player(h);
        Colony c = market(h, p);
        ServerLevel level = h.getLevel();
        try {
            com.porcupinestudios.ringrealms.sim.Bodies.sync(level, c);
            var plaque = Market.room(c).orElseThrow().marker();
            var merchant = (com.porcupinestudios.ringrealms.body.ColonistEntity)
                    com.porcupinestudios.ringrealms.sim.Bodies.body(level, c, c.living().get(0).id());
            var other = (com.porcupinestudios.ringrealms.body.ColonistEntity)
                    com.porcupinestudios.ringrealms.sim.Bodies.body(level, c, c.living().get(1).id());
            check(merchant != null && other != null, "no bodies");
            merchant.moveTo(plaque.getX() + 0.5, plaque.getY(), plaque.getZ() + 0.5);
            other.moveTo(plaque.getX() + 0.5, plaque.getY(), plaque.getZ() + 0.5);
            p.moveTo(plaque.getX() + 1.5, plaque.getY(), plaque.getZ() + 1.5);
            var market = com.porcupinestudios.ringrealms.body.ColonistEntity.Click.MARKET;
            var card = com.porcupinestudios.ringrealms.body.ColonistEntity.Click.CARD;
            p.setShiftKeyDown(false);
            check(merchant.clickTarget(p) == market, "a plain click on the merchant at work should trade");
            check(other.clickTarget(p) == card, "a plain click on a non-merchant should open their card");
            p.setShiftKeyDown(true);
            check(merchant.clickTarget(p) == card, "shift-click on the merchant should open their card");
            p.setShiftKeyDown(false);
            merchant.moveTo(plaque.getX() + 20.5, plaque.getY(), plaque.getZ() + 0.5);
            check(merchant.clickTarget(p) == card, "a merchant away from the market should open their card");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Done-when 1: the owner buys with coin and sells for coin; a scarce good costs more than a glut. */
    @GameTest(template = "field")
    public static void buyAndSell(GameTestHelper h) {
        ServerPlayer p = player(h);
        Colony c = market(h, p);
        ServerLevel level = h.getLevel();
        try {
            CurrencyDef cur = emeralds();
            // prices follow supply
            c.stock.add(mc("apple"), 2);
            double scarce = Market.buyValue(c, mc("apple"));
            c.stock.add(mc("apple"), 998);
            double glut = Market.buyValue(c, mc("apple"));
            check(scarce > Market.value(mc("apple")) && glut < Market.value(mc("apple")),
                    "apple at 2: " + scarce + ", at 1000: " + glut + ", value " + Market.value(mc("apple")));
            // buy bread with emeralds
            c.stock.add(BREAD, 40);
            c.stock.add(EMERALD, 20);
            p.getInventory().add(new ItemStack(Items.EMERALD, 30));
            long cost = Market.units(c, cur, Market.buyValue(c, BREAD) * 8, true);
            long treasury = Market.treasury(c, cur);
            var r = Market.buy(level, c, p, BREAD, 8);
            check(r.ok(), "buy refused: " + r.message());
            check(Market.count(p, BREAD) == 8 && c.stock.count(BREAD) == 32, "bread not moved");
            check(Market.purse(p, cur) == 30 - cost, "purse " + Market.purse(p, cur) + ", cost " + cost);
            check(Market.treasury(c, cur) == treasury + cost, "treasury " + Market.treasury(c, cur));
            // sell wheat for the colony's coin
            p.getInventory().add(new ItemStack(Items.WHEAT, 32));
            long pay = Market.units(c, cur, Market.sellValue(c, WHEAT) * 32, false);
            long purse = Market.purse(p, cur);
            r = Market.sell(level, c, p, WHEAT, 32);
            check(r.ok(), "sell refused: " + r.message());
            check(pay > 0 && Market.purse(p, cur) == purse + pay, "paid " + (Market.purse(p, cur) - purse) + " of "
                    + pay);
            check(c.stock.count(WHEAT) == 32 && Market.count(p, WHEAT) == 0, "wheat not moved");
            // selling more than the treasury holds is refused
            p.getInventory().add(new ItemStack(Items.DIAMOND, 64));
            r = Market.sell(level, c, p, mc("diamond"), 64);
            check(!r.ok() && Market.count(p, mc("diamond")) == 64, "the treasury paid more than it had");
            // a market with no merchant at work trades nothing
            c.living().get(0).job = null;
            r = Market.buy(level, c, p, BREAD, 1);
            check(!r.ok(), "bought with no merchant");
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /**
     * Done-when 2: without a policy taking is refused and giving works (and cheers); under Lord's due the owner takes
     * for nothing (and is resented); under No gifts a gift is refused; a tithe allows its share a week.
     */
    @GameTest(template = "field")
    public static void policiesRuleTakingAndGiving(GameTestHelper h) {
        ServerPlayer p = player(h);
        Colony c = market(h, p);
        ServerLevel level = h.getLevel();
        long now = level.getGameTime();
        try {
            c.stock.add(BREAD, 100);
            var r = Market.take(level, c, p, BREAD, 10, now);
            check(!r.ok() && c.stock.count(BREAD) == 100, "took without a policy");
            p.getInventory().add(new ItemStack(Items.IRON_INGOT, 10));
            r = Market.donate(level, c, p, mc("iron_ingot"), 10, now);
            check(r.ok() && c.stock.count(mc("iron_ingot")) == 10, "gift refused: " + r.message());
            check(remembers(c.living().get(1), "gift"), "a big gift cheered nobody");

            c.policies.add(RingRealms.id("lords_due"));
            r = Market.take(level, c, p, BREAD, 60, now);
            check(r.ok() && Market.count(p, BREAD) == 60 && c.stock.count(BREAD) == 40,
                    "Lord's due take: " + r.message());
            check(remembers(c.living().get(2), "lord_took"), "nobody resented it");
            c.policies.remove(RingRealms.id("lords_due"));

            c.policies.add(RingRealms.id("no_gifts"));
            p.getInventory().add(new ItemStack(Items.WHEAT, 5));
            r = Market.donate(level, c, p, WHEAT, 5, now);
            check(!r.ok() && Market.count(p, WHEAT) == 5, "gift taken under No gifts");
            c.policies.remove(RingRealms.id("no_gifts"));

            // tithe: 10% of each good a week (40 bread: 4)
            c.policies.add(RingRealms.id("tithe"));
            check(Market.mayTake(c, BREAD, now) == 4, "tithe allows " + Market.mayTake(c, BREAD, now));
            check(Market.take(level, c, p, BREAD, 4, now).ok(), "tithe take refused");
            check(!Market.take(level, c, p, BREAD, 1, now).ok(), "took past the tithe");
            long nextWeek = now + 7 * com.porcupinestudios.ringrealms.sim.ColonySim.DAY;
            check(Market.mayTake(c, BREAD, nextWeek) == 3, "tithe not renewed: " + Market.mayTake(c, BREAD, nextWeek));
        } finally {
            end(h, c);
        }
        h.succeed();
    }

    /** Barter trades on credit, no coin; a debased coin loses worth while the treasury's coins grow, then recovers. */
    @GameTest(template = "field")
    public static void barterAndDebasedCoin(GameTestHelper h) {
        ServerPlayer p = player(h);
        Colony c = market(h, p);
        ServerLevel level = h.getLevel();
        try {
            CurrencyDef cur = emeralds();
            c.policies.add(RingRealms.id("barter"));
            c.stock.add(BREAD, 50);
            check(!Market.buy(level, c, p, BREAD, 5).ok(), "bought with no credit");
            p.getInventory().add(new ItemStack(Items.IRON_INGOT, 10));
            check(Market.sell(level, c, p, mc("iron_ingot"), 10).ok(), "barter sale refused");
            check(Market.purse(p, cur) == 0, "barter paid coin");
            var r = Market.buy(level, c, p, BREAD, 5);
            check(r.ok() && Market.count(p, BREAD) == 5, "barter buy refused: " + r.message());
            c.policies.remove(RingRealms.id("barter"));

            c.stock.add(EMERALD, 100);
            long before = Market.treasury(c, cur);
            c.policies.add(RingRealms.id("debased_coin"));
            Market.days(c, 10);
            double worth = Market.coinWorth(c);
            check(worth < 0.9, "coin worth " + worth);
            check(Market.treasury(c, cur) > before, "treasury did not grow: " + Market.treasury(c, cur));
            c.policies.remove(RingRealms.id("debased_coin"));
            Market.days(c, 10);
            check(Market.coinWorth(c) > worth, "coin did not recover: " + Market.coinWorth(c));
        } finally {
            end(h, c);
        }
        h.succeed();
    }
}
