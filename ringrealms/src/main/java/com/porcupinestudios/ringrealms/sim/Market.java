package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.CurrencyDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.MarketRules;
import com.porcupinestudios.ringrealms.def.PolicyDef;
import com.porcupinestudios.ringrealms.def.TradeSettings;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A colony's market ({@code docs/plans/ring-realms-trade.md}, part 1): prices from item values and supply, the
 * treasury (the coins in the stores), and a player buying, selling, donating and taking under the colony's policies.
 * Trading needs a market room with a merchant at work. Only items without components (no names, enchantments) trade.
 */
public final class Market {
    /** Colony vars: the coin's worth (1 = full), the owner's barter credit (value), the tithe week and its takings. */
    public static final String COIN_WORTH = "_coin_worth";
    public static final String CREDIT = "_barter_credit";
    public static final String TITHE_WEEK = "_tithe_week";
    public static final String TITHE_TAKEN = "_tithe:";

    private Market() {}

    // ---- policies

    /** The colony's market rules across its policies. */
    public static MarketRules rules(Colony colony) {
        String take = MarketRules.PAY;
        double share = 0;
        boolean donate = true;
        boolean barter = false;
        double debase = 0;
        for (ResourceLocation id : colony.policies) {
            PolicyDef p = Defs.POLICIES.entries().get(id);
            if (p == null || p.market().isEmpty()) {
                continue;
            }
            MarketRules r = p.market().get();
            if (rank(r.take()) > rank(take)) {
                take = r.take();
            }
            share = Math.max(share, r.titheShare());
            donate &= r.donate();
            barter |= r.barter();
            debase += r.debasePerDay();
        }
        return new MarketRules(take, share, donate, barter, debase);
    }

    private static int rank(String take) {
        return switch (take) {
            case MarketRules.FREE -> 2;
            case MarketRules.TITHE -> 1;
            default -> 0;
        };
    }

    // ---- the market itself

    /** Whether a room type is a market: some job with work {@code trade} is worked there. */
    public static boolean isMarket(ResourceLocation roomType) {
        for (JobDef j : Defs.JOBS.entries().values()) {
            if (j.work().equals("trade") && j.atRoom() && j.placeType().map(roomType::equals).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    public static Optional<Room> room(Colony colony) {
        return colony.openRooms().stream().filter(r -> isMarket(r.type())).findFirst();
    }

    /** Colonists at work as merchants. */
    public static List<Colonist> merchants(Colony colony) {
        List<Colonist> out = new ArrayList<>();
        for (Colonist c : colony.living()) {
            JobDef j = c.job == null ? null : Defs.JOBS.entries().get(c.job);
            if (j != null && j.work().equals("trade")) {
                out.add(c);
            }
        }
        return out;
    }

    /** Why nobody can trade here now, or null. */
    public static String closed(Colony colony) {
        if (room(colony).isEmpty()) {
            return "The colony has no market.";
        }
        if (merchants(colony).isEmpty()) {
            return "No merchant keeps the market.";
        }
        return null;
    }

    // ---- values and prices

    /** An item's base value, from the value files (an item's own entry first, then its tags), else the default. */
    public static double value(ResourceLocation item) {
        Item it = BuiltInRegistries.ITEM.getOptional(item).orElse(null);
        Double tagged = null;
        String key = item.toString();
        for (Map<String, Double> file : Defs.VALUES.entries().values()) {
            Double v = file.get(key);
            if (v != null) {
                return v;
            }
            if (tagged == null && it != null) {
                for (Map.Entry<String, Double> e : file.entrySet()) {
                    if (e.getKey().startsWith("#") && isIn(it, e.getKey().substring(1))) {
                        tagged = e.getValue();
                        break;
                    }
                }
            }
        }
        return tagged != null ? tagged : Defs.settings().trade().market().defaultValue();
    }

    private static boolean isIn(Item it, String tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag);
        if (id == null) {
            return false;
        }
        Holder<Item> h = it.builtInRegistryHolder();
        return h.is(TagKey.create(Registries.ITEM, id));
    }

    /** How many of an item the colony wants in hand: a share per colonist, food for its days, its recipes' inputs. */
    public static double need(Colony colony, ResourceLocation item) {
        TradeSettings.Market m = Defs.settings().trade().market();
        int people = colony.living().size();
        double need = m.needPerColonist() * people;
        Item it = BuiltInRegistries.ITEM.getOptional(item).orElse(null);
        if (it != null && new ItemStack(it).has(DataComponents.FOOD)) {
            need += m.foodPerColonistDay() * people * m.targetDays();
        }
        Map<ResourceLocation, Integer> holders = new java.util.HashMap<>();
        for (Colonist c : colony.living()) {
            if (c.job != null) {
                holders.merge(c.job, 1, Integer::sum);
            }
        }
        for (Map.Entry<ResourceLocation, Integer> e : holders.entrySet()) {
            JobDef j = Defs.JOBS.entries().get(e.getKey());
            List<JobDef.Recipe> recipes = j == null ? List.of() : Regions.recipes(colony, e.getKey(), j);
            for (JobDef.Recipe r : recipes) {
                Integer per = r.consumes().get(item);
                if (per != null) {
                    // each worker makes per_worker batches a day, shared among the job's recipes
                    need += per * j.perWorker() * e.getValue() * m.targetDays() / recipes.size();
                }
            }
        }
        return Math.max(1, need);
    }

    /** The supply factor: dear when scarce, cheap in a glut. */
    public static double factor(Colony colony, ResourceLocation item) {
        TradeSettings.Market m = Defs.settings().trade().market();
        double have = Math.max(1, Logistics.total(colony, item));
        double f = Math.pow(need(colony, item) / have, m.elasticity());
        return Math.max(m.minFactor(), Math.min(m.maxFactor(), f));
    }

    /** What the colony charges for one, in value: its value, its supply, and whether it is a good of this land. */
    public static double buyValue(Colony colony, ResourceLocation item) {
        return value(item) * factor(colony, item) * Regions.priceFactor(colony, item);
    }

    /** What the colony pays for one, in value. */
    public static double sellValue(Colony colony, ResourceLocation item) {
        return buyValue(colony, item) * Defs.settings().trade().market().sellShare();
    }

    // ---- currency and treasury

    /** The currency in use: the loaded one with the highest priority whose coins all exist. */
    public static Optional<CurrencyDef> currency() {
        return Defs.CURRENCIES.entries().values().stream()
                .filter(c -> !c.coins().isEmpty() && c.coins().keySet().stream()
                        .allMatch(id -> BuiltInRegistries.ITEM.containsKey(id)))
                .max(Comparator.comparingInt(CurrencyDef::priority));
    }

    public static boolean isCoin(ResourceLocation item) {
        return Defs.CURRENCIES.entries().values().stream().anyMatch(c -> c.coins().containsKey(item));
    }

    /** The colony's coin's worth: 1, or less once debased. */
    public static double coinWorth(Colony colony) {
        return colony.vars.getOrDefault(COIN_WORTH, 1.0);
    }

    /** The value of one unit of the colony's coin. */
    public static double unitValue(Colony colony, CurrencyDef cur) {
        return cur.unitValue() * coinWorth(colony);
    }

    /** Coins (in units) for a value, in whole smallest coins: rounded up when charging and down when paying. */
    public static long units(Colony colony, CurrencyDef cur, double value, boolean charge) {
        int step = cur.coins().values().stream().mapToInt(Integer::intValue).min().orElse(1);
        double u = value / unitValue(colony, cur) / step;
        return step * (charge ? (long) Math.ceil(u - 1e-9) : (long) Math.floor(u + 1e-9));
    }

    /** The coins in the stores, in units. */
    public static long treasury(Colony colony, CurrencyDef cur) {
        long t = 0;
        for (Map.Entry<ResourceLocation, Integer> e : cur.coins().entrySet()) {
            t += (long) colony.stock.count(e.getKey()) * e.getValue();
        }
        return t;
    }

    /** Takes units from the stores' coins (with change put back). False if there isn't enough. */
    public static boolean pay(Colony colony, CurrencyDef cur, long units) {
        long have = treasury(colony, cur);
        if (have < units) {
            return false;
        }
        for (ResourceLocation coin : cur.coins().keySet()) {
            colony.stock.take(coin, colony.stock.count(coin));
        }
        for (Map.Entry<ResourceLocation, Integer> e : denominations(cur, have - units).entrySet()) {
            colony.stock.add(e.getKey(), e.getValue());
        }
        return true;
    }

    /** Units in the fewest coins. */
    public static Map<ResourceLocation, Integer> denominations(CurrencyDef cur, long units) {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        List<Map.Entry<ResourceLocation, Integer>> coins = new ArrayList<>(cur.coins().entrySet());
        coins.sort(Map.Entry.<ResourceLocation, Integer>comparingByValue().reversed());
        for (Map.Entry<ResourceLocation, Integer> e : coins) {
            long n = units / e.getValue();
            if (n > 0) {
                out.put(e.getKey(), (int) Math.min(Integer.MAX_VALUE, n));
                units -= n * e.getValue();
            }
        }
        return out;
    }

    /** A player's coins of the currency, in units. */
    public static long purse(Player p, CurrencyDef cur) {
        long t = 0;
        for (Map.Entry<ResourceLocation, Integer> e : cur.coins().entrySet()) {
            t += (long) count(p, e.getKey()) * e.getValue();
        }
        return t;
    }

    // ---- the player's inventory

    /** Plain stacks (no components changed) of the item a player holds. */
    public static int count(Player p, ResourceLocation item) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) {
            if (plain(s, item)) {
                n += s.getCount();
            }
        }
        return n;
    }

    private static boolean plain(ItemStack s, ResourceLocation item) {
        return !s.isEmpty() && s.isComponentsPatchEmpty() && BuiltInRegistries.ITEM.getKey(s.getItem()).equals(item);
    }

    private static int remove(Player p, ResourceLocation item, int n) {
        int left = n;
        for (ItemStack s : p.getInventory().items) {
            if (left <= 0) {
                break;
            }
            if (plain(s, item)) {
                int t = Math.min(left, s.getCount());
                s.shrink(t);
                left -= t;
            }
        }
        p.getInventory().setChanged();
        return n - left;
    }

    private static void give(Player p, ResourceLocation item, int n) {
        Item it = BuiltInRegistries.ITEM.getOptional(item).orElse(Items.AIR);
        if (it == Items.AIR) {
            return;
        }
        int max = new ItemStack(it).getMaxStackSize();
        while (n > 0) {
            int k = Math.min(n, max);
            ItemStack s = new ItemStack(it, k);
            if (!p.getInventory().add(s)) {
                p.drop(s, false);
            }
            n -= k;
        }
    }

    /** Takes units from a player's purse, giving change in the fewest coins. */
    private static boolean charge(Player p, CurrencyDef cur, long units) {
        long have = purse(p, cur);
        if (have < units) {
            return false;
        }
        for (ResourceLocation coin : cur.coins().keySet()) {
            remove(p, coin, count(p, coin));
        }
        denominations(cur, have - units).forEach((coin, n) -> give(p, coin, n));
        return true;
    }

    // ---- trading

    /** What happened: done (with a line to show) or refused (with why). */
    public record Result(boolean ok, String message) {
        static Result no(String why) {
            return new Result(false, why);
        }

        static Result yes(String what) {
            return new Result(true, what);
        }
    }

    public static boolean isOwner(Colony colony, Player p) {
        return colony.charter.owner().equals(p.getUUID()) || p.hasPermissions(2);
    }

    private static String name(ResourceLocation item) {
        return BuiltInRegistries.ITEM.getOptional(item).map(i -> new ItemStack(i).getHoverName().getString())
                .orElse(item.getPath());
    }

    private static Result tradable(ResourceLocation item, int n) {
        if (n <= 0) {
            return Result.no("Nothing to trade.");
        }
        if (!BuiltInRegistries.ITEM.containsKey(item) || isCoin(item)) {
            return Result.no("That isn't traded.");
        }
        return null;
    }

    /** The player buys {@code n} from the stores (coin, or barter credit under Barter). */
    public static Result buy(ServerLevel level, Colony colony, Player p, ResourceLocation item, int n) {
        Result bad = tradable(item, n);
        if (bad != null) {
            return bad;
        }
        String why = closed(colony);
        if (why != null) {
            return Result.no(why);
        }
        if (colony.stock.count(item) < n) {
            return Result.no("The stores hold only " + colony.stock.count(item) + " " + name(item) + ".");
        }
        double value = buyValue(colony, item) * n;
        if (rules(colony).barter()) {
            double credit = colony.vars.getOrDefault(CREDIT, 0.0);
            if (!isOwner(colony, p) || credit + 1e-9 < value) {
                return Result.no("Barter: sell goods worth " + Math.round(value) + " first (credit "
                        + Math.round(credit) + ").");
            }
            colony.vars.put(CREDIT, credit - value);
        } else {
            CurrencyDef cur = currency().orElse(null);
            if (cur == null) {
                return Result.no("No currency is loaded.");
            }
            long cost = units(colony, cur, value, true);
            if (!charge(p, cur, cost)) {
                return Result.no("It costs " + cost + " " + cur.name() + "; you have " + purse(p, cur) + ".");
            }
            denominations(cur, cost).forEach(colony.stock::add);
        }
        colony.stock.take(item, n);
        give(p, item, n);
        Chests.sync(level, colony);
        return Result.yes("Bought " + n + " " + name(item) + ".");
    }

    /** The player sells {@code n} to the colony, paid from the treasury (or in barter credit). */
    public static Result sell(ServerLevel level, Colony colony, Player p, ResourceLocation item, int n) {
        Result bad = tradable(item, n);
        if (bad != null) {
            return bad;
        }
        String why = closed(colony);
        if (why != null) {
            return Result.no(why);
        }
        if (count(p, item) < n) {
            return Result.no("You have only " + count(p, item) + " " + name(item) + ".");
        }
        double value = sellValue(colony, item) * n;
        if (rules(colony).barter()) {
            if (!isOwner(colony, p)) {
                return Result.no("This colony only barters with its lord.");
            }
            colony.vars.merge(CREDIT, value, Double::sum);
        } else {
            CurrencyDef cur = currency().orElse(null);
            if (cur == null) {
                return Result.no("No currency is loaded.");
            }
            long price = units(colony, cur, value, false);
            if (!pay(colony, cur, price)) {
                return Result.no("The treasury holds only " + treasury(colony, cur) + " " + cur.name() + " of "
                        + price + ".");
            }
            denominations(cur, price).forEach((coin, k) -> give(p, coin, k));
        }
        remove(p, item, n);
        colony.stock.add(item, n);
        Chests.sync(level, colony);
        return Result.yes("Sold " + n + " " + name(item) + ".");
    }

    /** The player gives {@code n} to the colony; a big enough gift cheers everyone. Refused under No gifts. */
    public static Result donate(ServerLevel level, Colony colony, Player p, ResourceLocation item, int n, long now) {
        Result bad = tradable(item, n);
        if (bad != null) {
            return bad;
        }
        if (!rules(colony).donate()) {
            return Result.no("The colony takes no gifts.");
        }
        if (count(p, item) < n) {
            return Result.no("You have only " + count(p, item) + " " + name(item) + ".");
        }
        remove(p, item, n);
        colony.stock.add(item, n);
        double value = value(item) * n;
        if (value >= Defs.settings().trade().market().giftValue()) {
            for (Colonist c : colony.living()) {
                ColonySim.remember(c, RingRealms.id("gift"), now);
            }
        }
        Chests.sync(level, colony);
        return Result.yes("Gave " + n + " " + name(item) + ".");
    }

    /** How many of an item the owner may still take for nothing now. */
    public static int mayTake(Colony colony, ResourceLocation item, long now) {
        MarketRules r = rules(colony);
        int have = colony.stock.count(item);
        return switch (r.take()) {
            case MarketRules.FREE -> have;
            case MarketRules.TITHE -> {
                int taken = (int) (double) colony.vars.getOrDefault(TITHE_TAKEN + item, 0.0);
                if (colony.vars.getOrDefault(TITHE_WEEK, -1.0) != week(now)) {
                    taken = 0;
                }
                yield Math.max(0, Math.min(have, (int) Math.floor(r.titheShare() * (have + taken)) - taken));
            }
            default -> 0;
        };
    }

    private static double week(long now) {
        return Math.floor(now / (7.0 * ColonySim.DAY));
    }

    /** The owner takes {@code n} from the stores for nothing, if a policy lets them; colonists resent a big take. */
    public static Result take(ServerLevel level, Colony colony, Player p, ResourceLocation item, int n, long now) {
        Result bad = tradable(item, n);
        if (bad != null) {
            return bad;
        }
        if (!isOwner(colony, p)) {
            return Result.no("Only the colony's lord takes from its stores.");
        }
        MarketRules r = rules(colony);
        if (r.take().equals(MarketRules.PAY)) {
            return Result.no("The colony's policies don't let you take its goods; buy them.");
        }
        int may = mayTake(colony, item, now);
        if (may < n) {
            return Result.no(r.take().equals(MarketRules.TITHE) ? "The tithe allows " + may + " more this week."
                    : "The stores hold only " + colony.stock.count(item) + ".");
        }
        if (r.take().equals(MarketRules.TITHE)) {
            if (colony.vars.getOrDefault(TITHE_WEEK, -1.0) != week(now)) {
                colony.vars.keySet().removeIf(k -> k.startsWith(TITHE_TAKEN));
                colony.vars.put(TITHE_WEEK, week(now));
            }
            colony.vars.merge(TITHE_TAKEN + item, (double) n, Double::sum);
        } else if (value(item) * n >= Defs.settings().trade().market().resentValue()) {
            for (Colonist c : colony.living()) {
                ColonySim.remember(c, RingRealms.id("lord_took"), now);
            }
        }
        colony.stock.take(item, n);
        give(p, item, n);
        Chests.sync(level, colony);
        return Result.yes("Took " + n + " " + name(item) + ".");
    }

    // ---- days

    /** A day's change to the coin: debased while a policy clips it (the treasury gains), else it recovers. */
    public static void days(Colony colony, double days) {
        TradeSettings.Market m = Defs.settings().trade().market();
        double debase = rules(colony).debasePerDay();
        double worth = coinWorth(colony);
        if (debase > 0) {
            double next = Math.max(m.minCoinWorth(), worth * Math.pow(1 - debase, days));
            if (next < worth) {
                currency().ifPresent(cur -> {
                    // the clipped silver is struck into new coin: the treasury's units grow as the worth falls
                    long t = treasury(colony, cur);
                    long more = (long) Math.floor(t * (worth / next - 1));
                    if (more > 0) {
                        denominations(cur, more).forEach(colony.stock::add);
                    }
                });
            }
            colony.vars.put(COIN_WORTH, next);
        } else if (worth < 1) {
            double next = worth + (1 - worth) * (1 - Math.pow(1 - m.coinRecoverPerDay(), days));
            if (next > 0.999) {
                colony.vars.remove(COIN_WORTH);
            } else {
                colony.vars.put(COIN_WORTH, next);
            }
        }
    }
}
