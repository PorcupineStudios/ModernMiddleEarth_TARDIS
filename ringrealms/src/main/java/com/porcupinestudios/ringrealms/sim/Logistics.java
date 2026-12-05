package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.CropDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Depots;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import com.porcupinestudios.ringrealms.state.Stock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Goods between workplaces and the storehouse. Every workplace keeps its own depot: workers put what they make in it
 * and take their inputs from it. Couriers move the rest: a workplace's <b>requests</b> (recipe inputs for a few
 * batches, a farm's seed, a forestry's saplings, a pasture's feed and buckets) come from the storehouse, or straight
 * from another workplace's output when the storehouse has none; its <b>offers</b> (everything else) go to the
 * storehouse. Trips are planned to do the most with each walk: inputs first, the outputs taken back on the same round
 * trip, full loads, the nearest first. Unwatched, the step carries goods within the couriers' working time; watched,
 * courier bodies take the trips ({@link #claim}, {@link #arrive}). See {@code docs/plans/ring-realms-logistics.md}.
 */
public final class Logistics {
    /** The storehouse: the colony's stores ({@link Colony#stock}). */
    public static final String STORE = "store";

    /** A trip not yet taken: its stops, the items it moves, whether it fills a request. */
    public record Plan(List<Depots.Stop> stops, int items, boolean input, boolean urgent) {}

    /** What the couriers have done, for tests and the colony screen. */
    public static final class Stats {
        public int trips;
        /** Trips that brought inputs and took the place's output back on the same walk. */
        public int roundTrips;
        /** Inputs taken straight from one workplace to another, not through the storehouse. */
        public int across;
        public int moved;
        /** Stops made by courier bodies walking to the chest. */
        public int bodyStops;
    }

    private static final Map<UUID, Stats> STATS = new java.util.concurrent.ConcurrentHashMap<>();

    public static Stats stats(Colony colony) {
        return STATS.computeIfAbsent(colony.id(), k -> new Stats());
    }

    public static void forget(Colony colony) {
        STATS.remove(colony.id());
    }

    private static void count(Colony colony, List<Depots.Stop> stops) {
        Stats st = stats(colony);
        st.trips++;
        for (int i = 0; i < stops.size(); i++) {
            Depots.Stop s = stops.get(i);
            st.moved += s.drop().values().stream().mapToInt(Integer::intValue).sum();
            if (s.key().equals(STORE)) {
                continue;
            }
            if (!s.drop().isEmpty() && !s.take().isEmpty()) {
                st.roundTrips++;
            }
            boolean laterPlaceDrop = stops.subList(i + 1, stops.size()).stream()
                    .anyMatch(o -> !o.key().equals(STORE) && !o.drop().isEmpty());
            if (s.drop().isEmpty() && !s.take().isEmpty() && laterPlaceDrop) {
                st.across++;
            }
        }
    }

    private Logistics() {}

    public static String key(Site s) {
        return "site:" + s.id;
    }

    public static String key(Room r) {
        return "room:" + r.id();
    }

    public static Stock depot(Colony colony, Site s) {
        return stock(colony, key(s));
    }

    public static Stock depot(Colony colony, Room r) {
        return stock(colony, key(r));
    }

    /** The goods at a place: the stores for {@link #STORE}, else the place's depot. */
    public static Stock stock(Colony colony, String key) {
        return key.equals(STORE) ? colony.stock : colony.depots.stores.computeIfAbsent(key, k -> new Stock());
    }

    public static Room room(Colony colony, String key) {
        if (!key.startsWith("room:")) {
            return null;
        }
        int id = Integer.parseInt(key.substring(5));
        return colony.openRooms().stream().filter(r -> r.id() == id).findFirst().orElse(null);
    }

    public static Site site(Colony colony, String key) {
        if (!key.startsWith("site:")) {
            return null;
        }
        int id = Integer.parseInt(key.substring(5));
        return colony.openSites().stream().filter(s -> s.id == id).findFirst().orElse(null);
    }

    /** Workplaces: every open site, and every open room some job works at. */
    public static List<String> places(Colony colony) {
        Set<ResourceLocation> worked = new HashSet<>();
        for (JobDef j : Defs.JOBS.entries().values()) {
            if (j.atRoom()) {
                j.placeType().ifPresent(worked::add);
            }
        }
        List<String> out = new ArrayList<>();
        for (Site s : colony.openSites()) {
            if (!TradeRoutes.bridge(s)) {
                out.add(key(s));
            }
        }
        for (Room r : colony.openRooms()) {
            if (worked.contains(r.type())) {
                out.add(key(r));
            }
        }
        return out;
    }

    /** All of an item the colony has: stores, depots and what couriers carry. */
    public static int total(Colony colony, ResourceLocation item) {
        long n = colony.stock.count(item);
        for (Stock s : colony.depots.stores.values()) {
            n += s.count(item);
        }
        for (Depots.Trip t : colony.depots.trips) {
            n += t.carry.count(item);
        }
        return (int) Math.min(Integer.MAX_VALUE, n);
    }

    /** Where a place's goods are: its first chest, else its way in; the storehouse's, else the Town Hall. */
    public static BlockPos where(ServerLevel level, Colony colony, String key) {
        List<BlockPos> chests = Chests.of(level, colony, key);
        if (!chests.isEmpty()) {
            return chests.get(0);
        }
        Room r = room(colony, key);
        if (r != null) {
            return r.center();
        }
        Site s = site(colony, key);
        return s != null ? s.marker : colony.hall();
    }

    private static int stacks(Stock s) {
        int n = 0;
        for (var e : s.view().entrySet()) {
            int max = new ItemStack(BuiltInRegistries.ITEM.get(e.getKey())).getMaxStackSize();
            n += (e.getValue() + max - 1) / max;
        }
        return n;
    }

    /** Whether a workplace's chest (or its room for goods, with none) is full, so its work stops until fetched. */
    public static boolean full(ServerLevel level, Colony colony, String key) {
        if (key.equals(STORE)) {
            return false;
        }
        int slots = Chests.slots(level, colony, key);
        return stacks(stock(colony, key)) >= (slots < 0 ? Defs.settings().logistics().depotStacks() : slots);
    }

    /** What a workplace asks to have on hand for its work, by item. */
    public static Map<ResourceLocation, Integer> wants(ServerLevel level, Colony colony, String key) {
        Settings.Logistics s = Defs.settings().logistics();
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        Site site = site(colony, key);
        Room room = room(colony, key);
        ResourceLocation type = site != null ? site.type : room != null ? room.type() : null;
        if (type == null) {
            return out;
        }
        for (JobDef j : Defs.JOBS.entries().values()) {
            if (!j.placeType().map(type::equals).orElse(false)) {
                continue;
            }
            // nothing is fetched for work nobody is doing
            ResourceLocation jobId = Defs.JOBS.entries().entrySet().stream().filter(e -> e.getValue() == j)
                    .map(Map.Entry::getKey).findFirst().orElse(null);
            if (colony.living().stream().noneMatch(c -> jobId != null && jobId.equals(c.job))) {
                continue;
            }
            for (JobDef.Recipe r : Regions.recipes(colony, jobId, j)) {
                r.consumes().forEach((item, n) -> out.merge(item, n * s.inputBatches(), Math::max));
            }
            switch (j.work()) {
                case "farm" -> {
                    ResourceLocation seed = site != null && site.crop != null
                            ? Defs.crop(site.crop).map(CropDef::seed).orElse(null) : null;
                    out.merge(seed != null ? seed : ResourceLocation.withDefaultNamespace("wheat_seeds"), s.seedKeep(),
                            Math::max);
                }
                case "chop" -> out.merge(sapling(colony, key), s.saplingKeep(), Math::max);
                case "herd" -> {
                    if (site == null) {
                        break;
                    }
                    SiteTypeDef def = Defs.SITES.entries().get(site.type);
                    if (def != null && def.herd().isPresent()) {
                        def.herd().get().collect().forEach(c -> out.merge(c.takes(), s.containerKeep(), Math::max));
                        for (ResourceLocation feed : feeds(level, colony, site)) {
                            out.merge(feed, s.feedKeep(), Math::max);
                        }
                    }
                }
                default -> { }
            }
        }
        return out;
    }

    /** The sapling a forestry plants: one it has, else one the stores have, else oak. */
    private static ResourceLocation sapling(Colony colony, String key) {
        for (Stock st : new Stock[] {stock(colony, key), colony.stock}) {
            for (ResourceLocation id : st.view().keySet()) {
                if (new ItemStack(BuiltInRegistries.ITEM.get(id)).is(ItemTags.SAPLINGS)) {
                    return id;
                }
            }
        }
        return ResourceLocation.withDefaultNamespace("oak_sapling");
    }

    /** Feed for the kinds penned in a pasture: for each kind, the first food the stores or the pasture hold. */
    private static List<ResourceLocation> feeds(ServerLevel level, Colony colony, Site site) {
        if (!level.isLoaded(site.marker)) {
            return List.of();
        }
        Map<String, ResourceLocation> byKind = new HashMap<>();
        for (Animal a : Herds.animals(level, site)) {
            String kind = a.getType().toString();
            if (byKind.containsKey(kind)) {
                continue;
            }
            for (Stock st : new Stock[] {depot(colony, site), colony.stock}) {
                for (ResourceLocation id : st.view().keySet()) {
                    if (a.isFood(new ItemStack(BuiltInRegistries.ITEM.get(id)))) {
                        byKind.put(kind, id);
                        break;
                    }
                }
                if (byKind.containsKey(kind)) {
                    break;
                }
            }
        }
        return new ArrayList<>(new HashSet<>(byKind.values()));
    }

    /** Goods on their way into ({@code in}) and out of ({@code out}) each place, in trips already taken. */
    private static void underWay(Colony colony, Map<String, Map<ResourceLocation, Integer>> in,
            Map<String, Map<ResourceLocation, Integer>> out) {
        for (Depots.Trip t : colony.depots.trips) {
            for (int i = t.at; i < t.stops.size(); i++) {
                Depots.Stop st = t.stops.get(i);
                st.drop().forEach((item, n) -> in.computeIfAbsent(st.key(), k -> new HashMap<>()).merge(item, n,
                        Integer::sum));
                st.take().forEach((item, n) -> out.computeIfAbsent(st.key(), k -> new HashMap<>()).merge(item, n,
                        Integer::sum));
            }
        }
    }

    /** Everything a place holds beyond what it wants: its output, for the storehouse. */
    private static Map<ResourceLocation, Integer> offers(Colony colony, String key, Map<ResourceLocation, Integer> want,
            Map<ResourceLocation, Integer> leaving) {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        stock(colony, key).view().forEach((item, n) -> {
            int spare = n - want.getOrDefault(item, 0) - leaving.getOrDefault(item, 0);
            if (spare > 0) {
                out.put(item, spare);
            }
        });
        return out;
    }

    /** Takes up to {@code room} items from {@code from} into a trip's load map. */
    private static int load(Map<ResourceLocation, Integer> from, Map<ResourceLocation, Integer> into, int room) {
        int n = 0;
        for (var it = from.entrySet().iterator(); it.hasNext() && n < room;) {
            var e = it.next();
            int t = Math.min(e.getValue(), room - n);
            into.merge(e.getKey(), t, Integer::sum);
            n += t;
            if (t == e.getValue()) {
                it.remove();
            } else {
                e.setValue(e.getValue() - t);
            }
        }
        return n;
    }

    /**
     * The trips worth making now, best first: requests (urgent ones, where the work has none left, first), each
     * taking the place's output back on the return; then output-only trips that make a full load or empty a full
     * chest.
     */
    public static List<Plan> plan(ServerLevel level, Colony colony) {
        Settings.Logistics s = Defs.settings().logistics();
        Map<String, Map<ResourceLocation, Integer>> in = new HashMap<>();
        Map<String, Map<ResourceLocation, Integer>> leaving = new HashMap<>();
        underWay(colony, in, leaving);
        List<String> places = places(colony);
        Map<String, Map<ResourceLocation, Integer>> wants = new HashMap<>();
        Map<String, Map<ResourceLocation, Integer>> offers = new HashMap<>();
        for (String key : places) {
            Map<ResourceLocation, Integer> w = wants(level, colony, key);
            wants.put(key, w);
            offers.put(key, offers(colony, key, w, leaving.getOrDefault(key, Map.of())));
        }
        // the stores' goods not already promised to a trip
        Map<ResourceLocation, Integer> store = new HashMap<>(colony.stock.view());
        leaving.getOrDefault(STORE, Map.of()).forEach((item, n) -> store.merge(item, -n, Integer::sum));
        List<Plan> out = new ArrayList<>();
        Set<String> served = new HashSet<>();
        for (String key : places) {
            Stock have = stock(colony, key);
            Map<ResourceLocation, Integer> coming = in.getOrDefault(key, Map.of());
            Map<ResourceLocation, Integer> need = new LinkedHashMap<>();
            boolean urgent = false;
            for (var e : wants.get(key).entrySet()) {
                int n = e.getValue() - have.count(e.getKey()) - coming.getOrDefault(e.getKey(), 0);
                // only ask once it has used up a good part: no trips for a handful
                if (n > 0 && n * 2 >= e.getValue()) {
                    need.put(e.getKey(), n);
                    urgent |= have.count(e.getKey()) == 0;
                }
            }
            if (need.isEmpty()) {
                continue;
            }
            // fill it from the stores, else straight from another workplace's output
            Map<String, Map<ResourceLocation, Integer>> from = new LinkedHashMap<>();
            int room = s.carry();
            for (var e : need.entrySet()) {
                int want = Math.min(e.getValue(), room);
                int got = Math.min(want, Math.max(0, store.getOrDefault(e.getKey(), 0)));
                if (got > 0) {
                    from.computeIfAbsent(STORE, k -> new LinkedHashMap<>()).merge(e.getKey(), got, Integer::sum);
                    store.merge(e.getKey(), -got, Integer::sum);
                    room -= got;
                }
                for (String other : places) {
                    if (got >= want || other.equals(key)) {
                        continue;
                    }
                    Map<ResourceLocation, Integer> o = offers.get(other);
                    int t = Math.min(want - got, o.getOrDefault(e.getKey(), 0));
                    if (t > 0) {
                        from.computeIfAbsent(other, k -> new LinkedHashMap<>()).merge(e.getKey(), t, Integer::sum);
                        o.merge(e.getKey(), -t, Integer::sum);
                        o.remove(e.getKey(), 0);
                        got += t;
                        room -= t;
                    }
                }
            }
            if (from.isEmpty()) {
                continue;
            }
            List<Depots.Stop> stops = new ArrayList<>();
            Map<ResourceLocation, Integer> drop = new LinkedHashMap<>();
            from.forEach((src, items) -> {
                stops.add(new Depots.Stop(src, Map.copyOf(items), Map.of()));
                items.forEach((item, n) -> drop.merge(item, n, Integer::sum));
            });
            // the same walk takes the place's output back
            Map<ResourceLocation, Integer> back = new LinkedHashMap<>();
            int moved = drop.values().stream().mapToInt(Integer::intValue).sum();
            int backN = load(offers.get(key), back, s.carry());
            stops.add(new Depots.Stop(key, Map.copyOf(back), Map.copyOf(drop)));
            if (backN > 0) {
                stops.add(new Depots.Stop(STORE, Map.of(), Map.copyOf(back)));
            }
            served.add(key);
            out.add(new Plan(stops, moved + backN, true, urgent));
        }
        for (String key : places) {
            if (served.contains(key)) {
                continue;
            }
            Map<ResourceLocation, Integer> o = offers.get(key);
            int all = o.values().stream().mapToInt(Integer::intValue).sum();
            if (all <= 0 || all < s.minLoad() && !full(level, colony, key)) {
                continue;
            }
            Map<ResourceLocation, Integer> take = new LinkedHashMap<>();
            int n = load(o, take, s.carry());
            out.add(new Plan(List.of(new Depots.Stop(key, Map.copyOf(take), Map.of()),
                    new Depots.Stop(STORE, Map.of(), Map.copyOf(take))), n, false, full(level, colony, key)));
        }
        out.sort(Comparator.comparing((Plan p) -> !p.urgent()).thenComparing(p -> !p.input())
                .thenComparing(Comparator.comparingInt(Plan::items).reversed()));
        return out;
    }

    /** Ticks a trip takes from {@code start}: its walk at {@code walk_speed}, and the time at each chest. */
    public static double cost(ServerLevel level, Colony colony, Plan p, BlockPos start) {
        Settings.Logistics s = Defs.settings().logistics();
        double dist = 0;
        BlockPos at = start;
        for (Depots.Stop st : p.stops()) {
            BlockPos next = where(level, colony, st.key());
            dist += Math.sqrt(at.distSqr(next));
            at = next;
        }
        dist += Math.sqrt(at.distSqr(start));
        return dist / Math.max(0.01, s.walkSpeed()) + s.stopTicks() * p.stops().size();
    }

    /** Does one stop: takes what it can of its goods into the load, and leaves what it is to drop. */
    public static void doStop(Colony colony, Depots.Trip trip) {
        Depots.Stop st = trip.next();
        if (st == null) {
            return;
        }
        Stock here = stock(colony, st.key());
        st.drop().forEach((item, n) -> here.add(item, trip.carry.take(item, n)));
        st.take().forEach((item, n) -> trip.carry.add(item, here.take(item, n)));
        trip.at++;
        if (trip.done()) {
            // anything left over (a stop gave more than was dropped) goes to the stores
            new HashMap<>(trip.carry.view()).forEach((item, n) -> colony.stock.add(item, trip.carry.take(item, n)));
        }
    }

    private static void finish(Colony colony, Depots.Trip trip) {
        while (!trip.done()) {
            doStop(colony, trip);
        }
    }

    /** Couriers at work now, by colonist. */
    static List<Colonist> couriers(Colony colony) {
        List<Colonist> out = new ArrayList<>();
        for (Colonist c : colony.living()) {
            JobDef j = c.job == null ? null : Defs.JOBS.entries().get(c.job);
            if (j != null && j.work().equals("haul") && c.working()) {
                out.add(c);
            }
        }
        return out;
    }

    /**
     * A step's carrying. Trips whose courier has no body any more are finished. Unwatched, the planned trips are made
     * at once, best first, as long as the couriers' working time (from each trip's walk) lasts; with no courier,
     * the workers carry their own goods, more slowly.
     */
    public static void step(ServerLevel level, Colony colony, double days) {
        boolean bodies = ColonySim.bodiesWork(colony);
        for (var it = colony.depots.trips.iterator(); it.hasNext();) {
            Depots.Trip t = it.next();
            // a body still walking its trip finishes it; one gone (unwatched, unloaded) has it done now
            if (t.courier == null || Bodies.body(level, colony, t.courier) == null) {
                finish(colony, t);
                it.remove();
            }
        }
        if (bodies || days <= 0) {
            return;
        }
        Settings.Logistics s = Defs.settings().logistics();
        int couriers = couriers(colony).size();
        double budget;
        if (couriers > 0) {
            budget = couriers * days * s.workTicks();
        } else {
            long workers = colony.living().stream().filter(Colonist::working).filter(c -> c.job != null).count();
            budget = workers * days * s.selfHaulTicks();
        }
        // working time left over from short steps carries on, up to a day's worth
        double fresh = budget;
        budget += colony.vars.getOrDefault("_haul_time", 0.0);
        BlockPos home = where(level, colony, STORE);
        for (int round = 0; round < 64 && budget > 0; round++) {
            List<Plan> plans = plan(level, colony);
            Plan best = null;
            for (Plan p : plans) {
                if (cost(level, colony, p, home) <= budget) {
                    best = p;
                    break;
                }
            }
            if (best == null) {
                break;
            }
            budget -= cost(level, colony, best, home);
            Depots.Trip t = new Depots.Trip(colony.depots.nextTrip++, null, best.stops(), 0, new Stock());
            count(colony, best.stops());
            finish(colony, t);
        }
        double day = fresh / Math.max(1e-9, days);
        colony.vars.put("_haul_time", Math.max(0, Math.min(budget, day)));
    }

    /** A courier body's next trip, the best one nearest it; saved until it is done. Null when there is none. */
    public static Depots.Trip claim(ServerLevel level, Colony colony, UUID courier, Vec3 at) {
        Depots.Trip mine = trip(colony, courier);
        if (mine != null) {
            return mine;
        }
        List<Plan> plans = plan(level, colony);
        if (plans.isEmpty()) {
            return null;
        }
        // among the most pressing kind, the one with the shortest walk
        Plan first = plans.get(0);
        BlockPos from = BlockPos.containing(at);
        Plan best = plans.stream().filter(p -> p.urgent() == first.urgent() && p.input() == first.input())
                .min(Comparator.comparingDouble(p -> cost(level, colony, p, from) / Math.max(1, p.items())))
                .orElse(first);
        Depots.Trip t = new Depots.Trip(colony.depots.nextTrip++, courier, best.stops(), 0, new Stock());
        count(colony, best.stops());
        colony.depots.trips.add(t);
        return t;
    }

    public static Depots.Trip trip(Colony colony, UUID courier) {
        for (Depots.Trip t : colony.depots.trips) {
            if (courier.equals(t.courier)) {
                return t;
            }
        }
        return null;
    }

    /** A courier body reached its trip's next stop. */
    public static void arrive(Colony colony, Depots.Trip trip) {
        stats(colony).bodyStops++;
        doStop(colony, trip);
        if (trip.done()) {
            colony.depots.trips.remove(trip);
        }
    }
}
