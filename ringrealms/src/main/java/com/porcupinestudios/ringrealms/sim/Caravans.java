package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.CurrencyDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.TradeSettings;
import com.porcupinestudios.ringrealms.state.Caravan;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Stock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * Caravan prefabs ({@code docs/plans/ring-realms-trade.md}, part 3). The owner forms a named caravan from colonists
 * (merchants, guards, drovers) and pack animals; rules read it ({@code caravan}) and send it ({@code send_caravan}).
 * A caravan sent out takes its sell goods and a share of the treasury, walks unseen to the other colony, sells and
 * buys at that colony's market prices, and walks home with what it bought and its profit. Its members are away from
 * their jobs (state {@code away}, no body) and its animals out of the world until it is back.
 */
public final class Caravans {
    public static final String AWAY = "away";
    public static final TagKey<EntityType<?>> PACK_ANIMALS =
            TagKey.create(Registries.ENTITY_TYPE, RingRealms.id("pack_animals"));
    public static final List<String> READINGS = List.of("home", "away", "members", "animals", "cargo", "days_out",
            "last_profit", "trips");

    private Caravans() {}

    private static TradeSettings.Caravans settings() {
        return Defs.settings().trade().caravan();
    }

    public static Optional<Caravan> find(Colony colony, String name) {
        String n = name.strip();
        return colony.caravans.stream().filter(c -> c.name.equalsIgnoreCase(n)).findFirst();
    }

    /** The caravan a colonist belongs to, if any. */
    public static Optional<Caravan> of(Colony colony, UUID colonist) {
        return colony.caravans.stream().filter(c -> c.members.containsKey(colonist)).findFirst();
    }

    // ---- forming

    /**
     * Forms (or re-forms) a caravan named {@code name} from these colonists (id -> role) and up to {@code animals}
     * pack animals found near the Town Hall. Returns why not, or null.
     */
    public static String form(ServerLevel level, Colony colony, String name, Map<UUID, String> members, int animals) {
        String n = name.strip();
        if (n.isEmpty() || n.length() > 32) {
            return "A caravan's name is 1 to 32 letters.";
        }
        Caravan old = find(colony, n).orElse(null);
        if (old != null && !old.home()) {
            return n + " is on the road.";
        }
        if (members.isEmpty() || members.size() > settings().maxMembers()) {
            return "A caravan has 1 to " + settings().maxMembers() + " members.";
        }
        for (Map.Entry<UUID, String> e : members.entrySet()) {
            Colonist c = colony.colonist(e.getKey()).orElse(null);
            if (c == null || !c.alive || !c.is(Colonist.FREE)) {
                return "Only free colonists of the colony may go.";
            }
            Caravan other = of(colony, e.getKey()).orElse(null);
            if (other != null && other != old) {
                return c.name() + " is in " + other.name + ".";
            }
            if (!List.of(Caravan.MERCHANT, Caravan.GUARD, Caravan.DROVER).contains(e.getValue())) {
                return "Roles are merchant, guard or drover.";
            }
        }
        if (members.values().stream().noneMatch(Caravan.MERCHANT::equals)) {
            return "A caravan needs a merchant.";
        }
        List<UUID> pack = old == null ? new ArrayList<>() : new ArrayList<>(old.animals);
        pack.removeIf(id -> !(level.getEntity(id) instanceof LivingEntity l) || !l.isAlive());
        if (pack.size() > animals) {
            pack = new ArrayList<>(pack.subList(0, Math.max(0, animals)));
        }
        if (pack.size() < animals) {
            for (UUID id : packAnimals(level, colony)) {
                if (pack.size() >= animals) {
                    break;
                }
                if (!pack.contains(id) && colony.caravans.stream().noneMatch(c -> c != old && c.animals.contains(id))) {
                    pack.add(id);
                }
            }
        }
        if (old != null) {
            colony.caravans.remove(old);
        }
        colony.caravans.add(new Caravan(n, members, pack, null, old == null ? 0 : old.lastProfit,
                old == null ? 0 : old.trips, old == null ? "" : old.lastReport));
        return null;
    }

    /** Pack animals (tag {@code ringrealms:pack_animals}) near the Town Hall, nearest first. */
    public static List<UUID> packAnimals(ServerLevel level, Colony colony) {
        BlockPos hall = colony.hall();
        int r = Defs.settings().sim().colonyRadius();
        List<Entity> found = new ArrayList<>(level.getEntities((Entity) null, new AABB(hall).inflate(r, 16, r),
                e -> e.getType().is(PACK_ANIMALS) && e.isAlive()));
        found.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(hall.getCenter())));
        return found.stream().map(Entity::getUUID).toList();
    }

    public static boolean disband(Colony colony, String name) {
        Caravan c = find(colony, name).orElse(null);
        if (c == null || !c.home()) {
            return false;
        }
        colony.caravans.remove(c);
        return true;
    }

    // ---- sending

    /** The other colonies in the same world a caravan could go to. */
    public static List<Colony> destinations(ServerLevel level, Colony colony) {
        List<Colony> out = new ArrayList<>();
        for (Colony o : Colonies.get(level.getServer()).all()) {
            if (o != colony && o.charter.dimension().equals(colony.charter.dimension())) {
                out.add(o);
            }
        }
        return out;
    }

    public static Optional<Colony> destination(ServerLevel level, Colony colony, String name) {
        String n = name.strip();
        return destinations(level, colony).stream().filter(o -> o.name.equalsIgnoreCase(n)).findFirst();
    }

    public static int capacity(Caravan c, int members, int animals) {
        return members * settings().carryPerMember() + animals * settings().carryPerAnimal();
    }

    /** Ticks a leg takes: the route's length at the caravan's pace, slower when loaded. */
    public static long legTicks(ServerLevel level, Colony from, Colony to, double loadShare) {
        double blocks = TradeRoutes.length(level, from, to);
        if (blocks < 0) {
            return -1;
        }
        TradeSettings.Caravans s = settings();
        double days = blocks / Math.max(1, s.blocksPerDay()) * (1 + s.loadedSlowdown() * Math.min(1, loadShare));
        return (long) (Math.max(s.minDays(), days) * ColonySim.DAY);
    }

    /**
     * Sends the caravan to the colony named {@code to}: it carries everything over each sell order's count (the
     * amount to keep) and a share of the treasury, and buys each buy order's count there. Returns why not, or null.
     */
    public static String send(ServerLevel level, Colony colony, String name, String to, List<Caravan.Order> sell,
            List<Caravan.Order> buy, long now) {
        Caravan c = find(colony, name).orElse(null);
        if (c == null) {
            return "No caravan named " + name + ".";
        }
        if (!c.home()) {
            return c.name + " is on the road.";
        }
        Colony dest = destination(level, colony, to).orElse(null);
        if (dest == null) {
            return "No colony named " + to + " in this world.";
        }
        String closed = Market.closed(dest);
        if (closed != null) {
            return dest.name + ": " + closed;
        }
        c.members.keySet().removeIf(id -> colony.colonist(id).map(p -> !p.alive).orElse(true));
        List<Colonist> going = new ArrayList<>();
        for (UUID id : c.members.keySet()) {
            colony.colonist(id).filter(p -> p.present() && !p.state.equals(AWAY)).ifPresent(going::add);
        }
        if (going.isEmpty()) {
            return c.name + " has nobody to go.";
        }
        if (legTicks(level, colony, dest, 0) < 0) {
            return "No way to " + dest.name + ": " + TradeRoutes.why(level, colony, dest);
        }
        // the pack animals leave the world with it
        List<CompoundTag> animals = new ArrayList<>();
        for (UUID id : new ArrayList<>(c.animals)) {
            Entity e = level.getEntity(id);
            CompoundTag tag = new CompoundTag();
            if (e != null && e.isAlive() && e.saveAsPassenger(tag)) {
                animals.add(tag);
                e.discard();
            } else {
                c.animals.remove(id); // strayed or died
            }
        }
        int cap = capacity(c, going.size(), animals.size());
        Stock cargo = new Stock();
        int load = 0;
        for (Caravan.Order o : sell) {
            int n = Math.min(cap - load, colony.stock.count(o.item()) - Math.max(0, o.count()));
            if (n > 0 && !Market.isCoin(o.item())) {
                colony.stock.take(o.item(), n);
                cargo.add(o.item(), n);
                load += n;
            }
        }
        long coins = 0;
        double valueOut = 0;
        CurrencyDef cur = Market.currency().orElse(null);
        if (cur != null) {
            coins = Market.units(colony, cur, Market.treasury(colony, cur) * Market.unitValue(colony, cur)
                    * settings().coinShare(), false);
            if (!Market.pay(colony, cur, coins)) {
                coins = 0;
            }
            valueOut += coins * Market.unitValue(colony, cur);
        }
        for (Map.Entry<ResourceLocation, Integer> e : cargo.view().entrySet()) {
            valueOut += Market.buyValue(colony, e.getKey()) * e.getValue();
        }
        for (Colonist p : going) {
            p.state = AWAY;
            p.stateUntil = Long.MAX_VALUE;
        }
        long leg = legTicks(level, colony, dest, cap == 0 ? 0 : load / (double) cap);
        long depart = now + (long) (settings().gatherHours() * ColonySim.DAY / 24);
        List<BlockPos> route = new ArrayList<>();
        route.add(colony.hall());
        route.addAll(TradeRoutes.route(level, colony, dest).points());
        route.add(dest.hall());
        c.trip = new Caravan.Trip(dest.id(), dest.name, buy, cargo, coins, valueOut, now, depart + leg, 0, false,
                animals, "", depart, route);
        CaravanBodies.sent(level, colony, c);
        Chests.sync(level, colony);
        Events.log(level.getServer(), colony, Events.CARAVAN, null, c.name + " left for " + dest.name);
        return null;
    }

    // ---- on the road

    /** Moves every caravan on: trading at its destination when it arrives, unloading when it is home. */
    public static void step(ServerLevel level, Colony colony, long now) {
        for (Caravan c : colony.caravans) {
            Caravan.Trip t = c.trip;
            if (t == null) {
                continue;
            }
            if (!t.back && now >= t.arrive) {
                Colony dest = Colonies.get(level.getServer()).get(t.to).orElse(null);
                t.report = dest == null ? "found no colony there" : trade(level, colony, dest, c, t);
                t.back = true;
                int cap = capacity(c, c.members.size(), t.animals.size());
                long leg = dest == null ? t.arrive - t.left
                        : legTicks(level, colony, dest, cap == 0 ? 0 : t.cargo.total() / (double) cap);
                t.home = t.arrive + Math.max(0, leg < 0 ? t.arrive - t.left : leg);
            }
            if (t.back && now >= t.home) {
                home(level, colony, c, t);
            }
        }
    }

    /** Sells the cargo and buys the orders at the destination's market. Returns what happened, in words. */
    static String trade(ServerLevel level, Colony home, Colony dest, Caravan c, Caravan.Trip t) {
        String closed = Market.closed(dest);
        if (closed != null) {
            return closed.toLowerCase(Locale.ROOT);
        }
        CurrencyDef cur = Market.currency().orElse(null);
        if (cur == null) {
            return "no currency";
        }
        double homeUnit = Market.unitValue(home, cur);
        double destUnit = Market.unitValue(dest, cur);
        // its coin changes hands by value
        long coins = (long) Math.floor(t.coins * homeUnit / destUnit);
        int sold = 0;
        for (Map.Entry<ResourceLocation, Integer> e : new LinkedHashMap<>(t.cargo.view()).entrySet()) {
            ResourceLocation item = e.getKey();
            int n = e.getValue();
            while (n > 0) {
                long price = Market.units(dest, cur, Market.sellValue(dest, item) * n, false);
                if (Market.treasury(dest, cur) >= price) {
                    Market.pay(dest, cur, price);
                    coins += price;
                    dest.stock.add(item, n);
                    t.cargo.take(item, n);
                    sold += n;
                    break;
                }
                n /= 2; // sell what the treasury can pay for
            }
        }
        int cap = capacity(c, c.members.size(), t.animals.size());
        int bought = 0;
        for (Caravan.Order o : t.buy) {
            int n = Math.min(o.count(), Math.min(dest.stock.count(o.item()), cap - t.cargo.total()));
            while (n > 0) {
                long cost = Market.units(dest, cur, Market.buyValue(dest, o.item()) * n, true);
                if (cost <= coins) {
                    coins -= cost;
                    Market.denominations(cur, cost).forEach(dest.stock::add);
                    dest.stock.take(o.item(), n);
                    t.cargo.add(o.item(), n);
                    bought += n;
                    break;
                }
                n = n == 1 ? 0 : n / 2;
            }
        }
        t.coins = (long) Math.floor(coins * destUnit / homeUnit);
        return "sold " + sold + " and bought " + bought + " goods at " + dest.name;
    }

    /** Back home: the cargo and coin go into the stores, members back to work, animals back by the Hall. */
    static void home(ServerLevel level, Colony colony, Caravan c, Caravan.Trip t) {
        Colonies.get(level.getServer()).get(t.to).ifPresent(dest -> TradeRoutes.travelled(level, colony, dest));
        CaravanBodies.home(level, colony, c);
        double valueIn = 0;
        for (Map.Entry<ResourceLocation, Integer> e : t.cargo.view().entrySet()) {
            colony.stock.add(e.getKey(), e.getValue());
            valueIn += Market.buyValue(colony, e.getKey()) * e.getValue();
        }
        CurrencyDef cur = Market.currency().orElse(null);
        if (cur != null && t.coins > 0) {
            Market.denominations(cur, t.coins).forEach(colony.stock::add);
            valueIn += t.coins * Market.unitValue(colony, cur);
        }
        for (UUID id : c.members.keySet()) {
            colony.colonist(id).filter(p -> p.state.equals(AWAY)).ifPresent(p -> {
                p.state = "ok";
                p.stateUntil = 0;
            });
        }
        c.animals.clear();
        BlockPos at = Bodies.standable(level, colony.hall().above());
        for (CompoundTag tag : t.animals) {
            Entity e = EntityType.loadEntityRecursive(tag, level, x -> {
                x.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, x.getYRot(), x.getXRot());
                return x;
            });
            if (e != null && level.addFreshEntity(e)) {
                c.animals.add(e.getUUID());
            }
        }
        c.lastProfit = valueIn - t.valueOut;
        c.trips++;
        c.lastReport = t.report;
        c.trip = null;
        Chests.sync(level, colony);
        Events.log(level.getServer(), colony, Events.CARAVAN, null, c.name + " came home: " + t.report);
    }

    // ---- for rules

    public static double read(Colony colony, String name, String reading, long now) {
        Caravan c = find(colony, name).orElse(null);
        if (c == null) {
            return 0;
        }
        return switch (reading) {
            case "home" -> c.home() ? 1 : 0;
            case "away" -> c.home() ? 0 : 1;
            case "members" -> c.members.size();
            case "animals" -> c.trip == null ? c.animals.size() : c.trip.animals.size();
            case "cargo" -> c.trip == null ? 0 : c.trip.cargo.total();
            case "days_out" -> c.trip == null ? 0 : (now - c.trip.left) / (double) ColonySim.DAY;
            case "last_profit" -> c.lastProfit;
            case "trips" -> c.trips;
            default -> 0;
        };
    }
}
