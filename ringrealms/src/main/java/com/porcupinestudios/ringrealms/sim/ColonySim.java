package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.ringrealms.RRConfig;
import com.porcupinestudios.ringrealms.def.CropDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.LevelDef;
import com.porcupinestudios.ringrealms.def.NeedDef;
import com.porcupinestudios.ringrealms.def.PolicyDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.def.ScheduleDef;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.def.ThoughtDef;
import com.porcupinestudios.ringrealms.rules.Mood;
import com.porcupinestudios.ringrealms.rules.Starvation;
import com.porcupinestudios.ringrealms.rules.WorkMath;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Memory;
import com.porcupinestudios.ringrealms.state.NeedState;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Stock;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The colony simulation. A step covers the game time since the last one and runs the same way whether or not anyone
 * is watching: needs (stored as value plus rate, so reading between steps is exact), eating, starvation, thoughts and
 * mood, breaks and inspirations, jobs and work, immigration, rules and level. Bodies near players only show it and do
 * the visible part of the work (farms and building, see {@link #bodiesWork}).
 */
public final class ColonySim {
    /** One day, and one year of a colonist's age (Aaron, 2026-12-02). */
    public static final long DAY = 24000L;
    public static final String FOOD = "food";

    /** Needs other mods fill: need key -> how well this colonist's situation fills it (1 = holds level). */
    public interface NeedSource {
        double supply(ServerLevel level, Colony colony, Colonist colonist);
    }

    private static final Map<String, NeedSource> SOURCES = new java.util.concurrent.ConcurrentHashMap<>();

    private ColonySim() {}

    /** Lets a mod fill a race need it added ({@code ringrealms/need/<key>.json}). */
    public static void needSource(String need, NeedSource source) {
        SOURCES.put(need, source);
    }

    /** Most steps one call to {@link #advance} runs; longer gaps take longer steps. */
    public static final long MAX_STEPS = 2000;

    /** Runs steps up to {@code now}, at most one period each (fast-forwards and catch-up go through here). */
    public static void advance(ServerLevel level, Colony colony, long now) {
        long period = Math.max(20, Defs.settings().sim().periodTicks());
        // a very long gap (a colony in a dimension nobody loaded for a year) is covered in fewer, longer steps
        period = Math.max(period, (now - colony.lastStep) / MAX_STEPS);
        while (now - colony.lastStep > period) {
            step(level, colony, colony.lastStep + period);
        }
        if (now > colony.lastStep) {
            step(level, colony, now);
        }
    }

    public static void step(ServerLevel level, Colony colony, long now) {
        long dt = now - colony.lastStep;
        if (dt <= 0) {
            return;
        }
        Events.at(now);
        Regions.locate(level, colony);
        try {
            stepAt(level, colony, now, dt);
        } finally {
            Events.at(-1);
        }
    }

    private static void stepAt(ServerLevel level, Colony colony, long now, long dt) {
        double days = dt / (double) DAY;
        Settings s = Defs.settings();
        RandomSource random = RandomSource.create(colony.id().getLeastSignificantBits() ^ now);
        boolean recheck = colony.steps % Math.max(1, s.sim().recheckPeriods()) == 0;
        Taken.recheck(level, colony, now);
        if (recheck) {
            Places.recheck(level, colony);
        }
        ageing(level, colony, now);
        forgetDead(colony, now, s);
        Assign.homes(colony);
        Assign.jobs(colony);
        for (Colonist c : colony.colonists) {
            if (c.present()) {
                needs(level, colony, c, now, days, s);
                eat(colony, c, now, s);
                starvation(level, colony, c, now, days, s);
            }
        }
        for (Colonist c : colony.colonists) {
            if (c.present()) {
                c.memories.removeIf(m -> m.until() <= now);
                c.mood = mood(colony, c, now, s);
                mentalState(level, colony, c, now, days, s, random);
            }
        }
        work(level, colony, now, days, s);
        Society.step(level, colony, now, days, s, random);
        Market.days(colony, days);
        Caravans.step(level, colony, now);
        immigration(level, colony, now, s, random);
        runRules(level, colony, now);
        levelUp(level, colony);
        colony.lastStep = now;
        colony.steps++;
    }

    // ---- life and death

    private static void ageing(ServerLevel level, Colony colony, long now) {
        for (Colonist c : colony.colonists) {
            if (!c.present()) {
                continue;
            }
            RaceDef race = Defs.race(c.who.race()).orElse(null);
            if (race != null && race.lifespan() > 0 && c.age(now, DAY) >= race.lifespan()) {
                die(level, colony, c, now, "old age");
            }
        }
    }

    /** The dead stay in the colony's records for {@code forget_dead_days}, then only in the history log. */
    private static void forgetDead(Colony colony, long now, Settings s) {
        long keep = (long) (s.sim().forgetDeadDays() * DAY);
        colony.colonists.removeIf(c -> !c.alive && now - c.died > keep);
    }

    public static void die(ServerLevel level, Colony colony, Colonist c, long now, String cause) {
        if (!c.alive) {
            return;
        }
        c.alive = false;
        c.held = null;
        c.died = now;
        c.cause = cause;
        c.job = null;
        c.home = -1;
        for (Colonist o : colony.colonists) {
            if (o.alive) {
                remember(o, RingRealms_id("colonist_died"), now);
            }
        }
        Events.log(level.getServer(), colony, Events.DIED, c, cause);
    }

    private static ResourceLocation RingRealms_id(String path) {
        return com.porcupinestudios.ringrealms.RingRealms.id(path);
    }

    /** Gives a colonist a memory thought (lasting the thought's days). */
    public static void remember(Colonist c, ResourceLocation thought, long now) {
        ThoughtDef def = Defs.THOUGHTS.entries().get(thought);
        if (def == null || def.days() <= 0) {
            return;
        }
        c.memories.add(new Memory(thought, now + (long) (def.days() * DAY)));
    }

    // ---- needs

    private static void needs(ServerLevel level, Colony colony, Colonist c, long now, double days, Settings s) {
        RaceDef race = Defs.race(c.who.race()).orElse(null);
        if (race == null) {
            return;
        }
        ScheduleDef schedule = Defs.schedule(race);
        Room home = c.home >= 0 ? colony.room(c.home).orElse(null) : null;
        double decayScale = RRConfig.NEED_DECAY.get();
        for (Map.Entry<ResourceLocation, NeedDef> e : Defs.NEEDS.entries().entrySet()) {
            NeedDef def = e.getValue();
            String key = e.getKey().getPath();
            if (!def.appliesTo(c.who.race())) {
                continue;
            }
            NeedState st = c.needs.computeIfAbsent(key, k -> new NeedState(def.start(), now, 0));
            double decay = def.decayPerDay() * race.needRate(key) * decayScale;
            if (key.equals("rest")) {
                decay *= Policies.modifier(colony, "rest_decay");
            }
            double supply = supply(level, colony, c, key, race, schedule, home);
            double value = st.at(now, DAY);
            // The bar moves at the net rate from here to the next step: worked out on read in between.
            st.set(now, value, key.equals(FOOD) ? -decay : decay * (supply - 1));
        }
    }

    /** How well the colony fills a need for this colonist: 1 holds it level, above fills, below lets it fall. */
    private static double supply(ServerLevel level, Colony colony, Colonist c, String need, RaceDef race,
            ScheduleDef schedule, Room home) {
        double quality = home == null ? 0 : home.quality() / 100.0;
        return switch (need) {
            case "rest" -> (home != null && !home.beds().isEmpty() ? 1.15 : 0.55)
                    * Math.min(1.3, schedule.share(ScheduleDef.Activity.SLEEP) / (9 / 24.0))
                    * (c.state.equals("sick") ? 1.3 : 1);
            case "recreation" -> (0.6 + (hasRoom(colony, "common") ? 0.5 : 0.2))
                    * Math.min(1.4, schedule.share(ScheduleDef.Activity.LEISURE) / (3 / 24.0))
                    * Policies.modifier(colony, "recreation");
            case "social" -> (0.6 + 0.5 * Math.min(1, (colony.living().size() - 1) / 5.0))
                    * Policies.modifier(colony, "social");
            case "beauty" -> (0.55 + 0.7 * quality) * Policies.modifier(colony, "beauty");
            case "comfort" -> (home == null ? 0.5 : 0.85 + 0.4 * quality);
            case "safety" -> 1.05 * Policies.modifier(colony, "safety");
            case "temperature" -> {
                // the air at the Hall (Middle-earth's comes from its seasons and weather), softened by a home
                Settings.Climate climate = Defs.settings().climate();
                double felt = climate.felt(Providers.temperature(level, colony.hall()), home != null);
                yield climate.supply(felt, race.extra().comfortMin(), race.extra().comfortMax());
            }
            default -> {
                NeedSource src = SOURCES.get(need);
                yield src == null ? 1.0 : src.supply(level, colony, c);
            }
        };
    }

    private static boolean hasRoom(Colony colony, String kind) {
        for (Room r : colony.openRooms()) {
            RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
            if (t != null && t.kind().equals(kind)) {
                return true;
            }
        }
        return false;
    }

    // ---- food

    /** Food in the stores with its nutrition per item, best first (meals before raw food). */
    public static List<Map.Entry<ResourceLocation, Integer>> foods(Colony colony) {
        List<Map.Entry<ResourceLocation, Integer>> out = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Integer> e : colony.stock.view().entrySet()) {
            int n = nutrition(e.getKey());
            if (n > 0) {
                out.add(Map.entry(e.getKey(), n));
            }
        }
        out.sort(Comparator.comparingInt((Map.Entry<ResourceLocation, Integer> e) -> -e.getValue())
                .thenComparing(e -> e.getKey().toString()));
        return out;
    }

    private static final Map<ResourceLocation, Integer> NUTRITION = new java.util.concurrent.ConcurrentHashMap<>();

    public static int nutrition(ResourceLocation item) {
        return NUTRITION.computeIfAbsent(item, id -> {
            Item it = BuiltInRegistries.ITEM.get(id);
            FoodProperties f = new ItemStack(it).get(DataComponents.FOOD);
            return f == null ? 0 : f.nutrition();
        });
    }

    /** Food points in the stores. */
    public static double foodPoints(Colony colony) {
        double sum = 0;
        for (Map.Entry<ResourceLocation, Integer> e : foods(colony)) {
            sum += e.getValue() * (double) colony.stock.count(e.getKey());
        }
        return sum;
    }

    /** Food points the colony eats a day. */
    public static double foodPerDay(Colony colony) {
        double sum = 0;
        for (Colonist c : colony.colonists) {
            if (c.present()) {
                sum += Defs.race(c.who.race()).map(RaceDef::foodPerDay).orElse(4.0);
            }
        }
        return sum * Policies.modifier(colony, "food_use");
    }

    private static void eat(Colony colony, Colonist c, long now, Settings s) {
        NeedState food = c.needs.get(FOOD);
        RaceDef race = Defs.race(c.who.race()).orElse(null);
        NeedDef def = Defs.NEEDS.entries().get(com.porcupinestudios.ringrealms.RingRealms.id(FOOD));
        if (food == null || race == null || def == null) {
            return;
        }
        double value = food.at(now, DAY);
        boolean binge = c.state.equals("binge");
        if (value >= s.food().eatBelow() && !binge) {
            return;
        }
        double upTo = binge ? 100 : s.food().eatUpTo();
        // foodPerDay points fill a day's fall of the bar; rations change how far a point goes
        double perPoint = def.decayPerDay() * race.needRate(FOOD) * RRConfig.NEED_DECAY.get()
                / Math.max(0.1, race.foodPerDay()) / Math.max(0.1, Policies.modifier(colony, "food_use"));
        if (binge) {
            perPoint *= 0.5;
        }
        // food in their own pack first (a meal a player gave them), then the stores
        for (int i = Colonist.PACK; i < Colonist.INVENTORY_SIZE && value < upTo; i++) {
            ItemStack own = c.inventory.get(i);
            FoodProperties f = own.isEmpty() ? null : own.get(DataComponents.FOOD);
            while (f != null && f.nutrition() > 0 && value < upTo && !own.isEmpty()) {
                own.shrink(1);
                value += f.nutrition() * perPoint;
            }
            if (own.isEmpty()) {
                c.inventory.set(i, ItemStack.EMPTY);
            }
        }
        for (Map.Entry<ResourceLocation, Integer> f : foods(colony)) {
            while (value < upTo && colony.stock.take(f.getKey(), 1) == 1) {
                value += f.getValue() * perPoint;
            }
            if (value >= upTo) {
                break;
            }
        }
        food.set(now, value, food.rate());
    }

    private static void starvation(ServerLevel level, Colony colony, Colonist c, long now, double days, Settings s) {
        NeedState food = c.needs.get(FOOD);
        if (food == null) {
            return;
        }
        boolean empty = food.at(now, DAY) <= 0.5;
        double[] steps = s.food().starvationDays().stream().mapToDouble(Double::doubleValue).toArray();
        double inStep = (now - c.starvationSince) / (double) DAY;
        int next = Starvation.next(c.starvation, inStep, empty, steps, s.food().recoverDays());
        if (next == Starvation.DEAD && !RRConfig.STARVATION_KILLS.get()) {
            next = Starvation.BED;
        }
        if (next != c.starvation) {
            if (next > c.starvation) {
                Events.log(level.getServer(), colony, Events.STARVING, c, "step " + next);
            }
            c.starvation = next;
            c.starvationSince = now;
            if (next == Starvation.DEAD) {
                die(level, colony, c, now, "starvation");
                return;
            }
        } else if (!empty && c.starvation == Starvation.FED) {
            c.starvationSince = now;
        }
        if (c.starvation >= Starvation.BED) {
            c.health = Math.max(1, c.health - 25 * days);
        } else {
            c.health = Math.min(100, c.health + 20 * days);
        }
    }

    // ---- mood

    public static double mood(Colony colony, Colonist c, long now, Settings s) {
        return Mood.of(s.mood().base(), held(colony, c, now));
    }

    /** Every thought the colonist holds now: from needs, memories, policies, starvation and sickness. */
    public static List<Mood.Held> held(Colony colony, Colonist c, long now) {
        List<Mood.Held> held = new ArrayList<>();
        for (Map.Entry<ResourceLocation, NeedDef> e : Defs.NEEDS.entries().entrySet()) {
            NeedState st = c.needs.get(e.getKey().getPath());
            if (st == null) {
                continue;
            }
            double v = st.at(now, DAY);
            NeedDef.Level best = null;
            for (NeedDef.Level l : e.getValue().thoughts()) {
                if (v <= l.max() && l.min().map(m -> v > m).orElse(true) && (best == null || l.max() < best.max())) {
                    best = l;
                }
            }
            if (best != null) {
                hold(held, best.thought(), 1);
            }
        }
        for (Memory m : c.memories) {
            hold(held, m.thought(), 1);
        }
        for (ResourceLocation p : colony.policies) {
            PolicyDef def = Defs.POLICIES.entries().get(p);
            if (def != null && def.thought().isPresent()) {
                // a moral policy pleases the good and angers the evil (or the reverse, by the sign of "moral")
                double scale = def.moral() == 0 ? 1 : 1 + def.moral() * c.morality;
                hold(held, def.thought().get(), scale);
            }
        }
        if (c.starvation >= Starvation.MOOD) {
            hold(held, com.porcupinestudios.ringrealms.RingRealms.id("starving"), 1);
        }
        if (c.state.equals("sick")) {
            hold(held, com.porcupinestudios.ringrealms.RingRealms.id("sick"), 1);
        }
        for (ResourceLocation t : Society.thoughts(colony, c, Defs.settings())) {
            hold(held, t, 1);
        }
        // the thought of the home they live in (a house of their own, a crowded dormitory)
        if (c.home >= 0) {
            colony.room(c.home).map(r -> Defs.ROOMS.entries().get(r.type())).flatMap(t -> t == null
                    ? java.util.Optional.empty() : t.thought()).ifPresent(t -> hold(held, t, 1));
        }
        return held;
    }

    private static void hold(List<Mood.Held> held, ResourceLocation id, double scale) {
        ThoughtDef def = Defs.THOUGHTS.entries().get(id);
        if (def != null) {
            held.add(new Mood.Held(id.toString(), def.mood() * scale, def.stack(), def.stackFactor()));
        }
    }

    /** The thoughts a colonist holds now, for screens: shown name -> mood (stacks counted as mood counts them). */
    public static List<Map.Entry<String, Double>> thoughts(Colony colony, Colonist c, long now) {
        Map<String, Integer> seen = new HashMap<>();
        Map<String, Double> sums = new java.util.LinkedHashMap<>();
        for (Mood.Held h : held(colony, c, now)) {
            int n = seen.merge(h.id(), 1, Integer::sum);
            if (n > Math.max(1, h.stack())) {
                continue;
            }
            ThoughtDef d = Defs.THOUGHTS.entries().get(ResourceLocation.parse(h.id()));
            String name = d == null ? h.id() : d.name();
            sums.merge(name, h.mood() * Math.pow(h.stackFactor(), n - 1), Double::sum);
        }
        List<Map.Entry<String, Double>> out = new ArrayList<>(sums.entrySet());
        out.sort(Comparator.comparingDouble(Map.Entry::getValue));
        return out;
    }

    private static void mentalState(ServerLevel level, Colony colony, Colonist c, long now, double days, Settings s,
            RandomSource random) {
        if (c.starvation >= Starvation.BED) {
            c.state = "sick";
            c.stateUntil = Long.MAX_VALUE;
            return;
        }
        if (c.state.equals("sick")) {
            c.state = "ok";
        }
        if (!c.state.equals("ok") && now >= c.stateUntil) {
            c.state = "ok";
        }
        if (!c.state.equals("ok")) {
            return;
        }
        Mood.Band band = Mood.band(c.mood, s.mood().minorBreak(), s.mood().majorBreak(), s.mood().inspire());
        switch (band) {
            case MINOR_BREAK, MAJOR_BREAK -> {
                if (!RRConfig.BREAKS.get() || random.nextDouble() >= Mood.chanceWithin(s.mood().breakChancePerDay(), days)) {
                    return;
                }
                String kind = band == Mood.Band.MAJOR_BREAK ? "wander" : (random.nextBoolean() ? "sulk" : "binge");
                c.state = kind;
                c.stateUntil = now + (long) (s.mood().breakDays() * DAY);
                Events.log(level.getServer(), colony, Events.BREAK, c, kind);
            }
            case INSPIRED -> {
                if (random.nextDouble() >= Mood.chanceWithin(s.mood().inspireChancePerDay(), days)) {
                    return;
                }
                c.state = "inspired";
                c.stateUntil = now + (long) (s.mood().inspireDays() * DAY);
                Events.log(level.getServer(), colony, Events.INSPIRED, c, "");
            }
            default -> { }
        }
    }

    // ---- work

    /** Whether bodies do a site's work themselves right now (the colony is seen and bodies are on). */
    public static boolean bodiesWork(Colony colony) {
        return colony.seen && RRConfig.BODIES.get();
    }

    /** A worker's speed at their job: skill, stat, race, state, starvation, difficulty and policies. */
    public static double speed(Colony colony, Colonist c, JobDef job, Settings s) {
        if (!c.working()) {
            return 0;
        }
        RaceDef race = Defs.race(c.who.race()).orElse(null);
        double f = WorkMath.speed(c.skill(job.skill()), s.work().skillMax(), c.stat(job.stat()), s.work().statMax());
        f *= race == null ? 1 : race.jobFactor(c.job);
        f *= RRConfig.WORK_SPEED.get() * Policies.modifier(colony, "work_speed");
        if (c.state.equals("inspired")) {
            f *= s.mood().inspiredWork();
        }
        if (c.starvation == Starvation.WORK) {
            f *= s.food().starvingWork();
        }
        return f;
    }

    private static void work(ServerLevel level, Colony colony, long now, double days, Settings s) {
        Map<ResourceLocation, List<Colonist>> byJob = new HashMap<>();
        for (Colonist c : colony.colonists) {
            if (c.alive && c.job != null) {
                byJob.computeIfAbsent(c.job, k -> new ArrayList<>()).add(c);
            }
        }
        int haulers = 0;
        for (Map.Entry<ResourceLocation, List<Colonist>> e : byJob.entrySet()) {
            JobDef j = Defs.JOBS.entries().get(e.getKey());
            if (j != null && j.work().equals("haul")) {
                haulers += (int) e.getValue().stream().filter(Colonist::working).count();
            }
        }
        double haul = Math.min(s.work().haulMax(), s.work().haulBase() + haulers * s.work().haulPerWorker());
        double operators = 0;
        double oilings = 0;
        double healing = 0;
        List<Research.Contribution> scholars = new ArrayList<>();
        for (Map.Entry<ResourceLocation, List<Colonist>> e : byJob.entrySet()) {
            JobDef job = Defs.JOBS.entries().get(e.getKey());
            if (job == null) {
                continue;
            }
            double units = 0;
            for (Colonist c : e.getValue()) {
                double sp = speed(colony, c, job, s);
                units += sp * days;
                if (sp > 0) {
                    gainSkill(colony, c, job, days, s);
                    if (job.work().equals("research") && hasPlace(colony, job)) {
                        scholars.add(new Research.Contribution(c.who.race(), sp * days * job.perWorker()));
                    } else if (job.work().equals("operate") && c.working()) {
                        operators += 1;
                    }
                }
            }
            if (units <= 0) {
                continue;
            }
            if (job.work().equals("research") || job.work().equals("operate") || job.work().equals("guard")
                    || job.work().equals("judge") || job.work().equals("handle") || job.work().equals("trade")) {
                continue;
            } else if (job.work().equals("repair")) {
                oilings += units * job.perWorker();
            } else if (job.work().equals("heal")) {
                if (hasPlace(colony, job)) {
                    healing += units * job.perWorker();
                }
            } else if (job.atSite()) {
                siteWork(level, colony, job, units, days, haul);
            } else if (job.atRoom()) {
                roomWork(level, colony, e.getKey(), job, units);
            } else if (job.work().equals("build")) {
                Building.earn(colony, units * s.work().buildPerDay());
            }
        }
        // the land grows by its sites' clocks, watched or not (the game's own growth is stopped there)
        Fields.growSites(level, colony, days);
        if (!colony.seen) {
            Building.placeOwed(level, colony);
        } else if (!colony.builds.isEmpty()) {
            // watched builders place what is owed; past their backlog the step places it, so none is lost
            double perDay = byJob.entrySet().stream().filter(e -> Defs.JOBS.entries().get(e.getKey()) != null
                    && Defs.JOBS.entries().get(e.getKey()).work().equals("build"))
                    .mapToDouble(e -> e.getValue().stream().mapToDouble(c -> speed(colony, c,
                            Defs.JOBS.entries().get(e.getKey()), s)).sum() * s.work().buildPerDay()).sum();
            int n = WorkLedger.excess(colony.builds.get(0).owed, perDay);
            if (n > 0) {
                Building.placeOwed(level, colony, n);
            }
        }
        if (healing > 0) {
            heal(colony, healing);
        }
        if (!scholars.isEmpty()) {
            Research.work(level, colony, scholars, now);
        }
        if (!colony.machines.isEmpty()) {
            Machines.step(level, colony, operators, oilings, days);
        }
        Logistics.step(level, colony, days);
        Chests.sync(level, colony);
    }

    /** Healers' work: health shared out among the hurt, the worst first, none past full. */
    static void heal(Colony colony, double points) {
        List<Colonist> hurt = new ArrayList<>(colony.colonists.stream().filter(c -> c.alive && c.health < 100)
                .toList());
        hurt.sort(java.util.Comparator.comparingDouble(c -> c.health));
        for (int i = 0; i < hurt.size() && points > 0; i++) {
            Colonist c = hurt.get(i);
            double share = points / (hurt.size() - i);
            double give = Math.min(share, 100 - c.health);
            c.health += give;
            points -= give;
        }
    }

    /** Whether the colony has a place of the job's room or site type. */
    private static boolean hasPlace(Colony colony, JobDef job) {
        ResourceLocation t = job.placeType().orElse(null);
        if (t == null) {
            return true;
        }
        return job.atRoom() ? colony.openRooms().stream().anyMatch(r -> r.type().equals(t))
                : colony.openSites().stream().anyMatch(x -> x.type.equals(t));
    }

    private static void gainSkill(Colony colony, Colonist c, JobDef job, double workDays, Settings s) {
        List<Double> pg = s.work().passionGain();
        double factor = pg.isEmpty() ? 1 : pg.get(Math.min(c.passion(job.skill()), pg.size() - 1));
        double gain = s.work().skillGainPerDay() * workDays * factor * Policies.modifier(colony, "skill_gain");
        c.skills.merge(job.skill(), gain, (a, b) -> Math.min(s.work().skillMax(), a + b));
    }

    /**
     * A site's yield for the work done. Each worker at speed 1 tends {@code perWorker} cells; tended cells ripen once
     * a crop cycle. Seen sites are worked by bodies instead, so only their crop clock moves here.
     */
    private static void siteWork(ServerLevel level, Colony colony, JobDef job, double units, double days,
            double haul) {
        ResourceLocation siteType = job.placeType().orElse(null);
        List<Site> sites = colony.openSites().stream().filter(x -> x.type.equals(siteType)).toList();
        SiteTypeDef def = siteType == null ? null : Defs.SITES.entries().get(siteType);
        if (sites.isEmpty() || def == null || days <= 0) {
            return;
        }
        // workers spread over the sites by how many each fits (its plaque may limit it)
        double all = units / days;
        double fits = sites.stream().mapToInt(x -> Assign.siteCapacity(colony, x, job)).sum();
        double cycle = Math.max(0.05, def.cycleDays());
        for (Site site : sites) {
            double workers = fits <= 0 ? 0 : all * Assign.siteCapacity(colony, site, job) / fits;
            double tended = Math.min(site.cells.size(), job.perWorker() * workers);
            site.workedCells = (int) Math.round(tended);
            site.progress += days;
            boolean bodies = bodiesWork(colony);
            if (def.dig().isPresent()) {
                // a quarry gives what is really in its ground: the owed blocks are dug by bodies while seen, else here
                SiteTypeDef.Dig dig = def.dig().get();
                String k = WorkLedger.key(site, def, job.work());
                double perDay = workers * dig.blocksPerDay() * Policies.modifier(colony, def.yieldPerk());
                double owed = colony.vars.getOrDefault(k, 0.0) + perDay * days;
                int n = bodies ? WorkLedger.excess(owed, perDay) : (int) Math.floor(owed);
                if (n > 0) {
                    owed -= Quarry.digOwed(level, colony, site, dig, Math.min(n, dig.maxPerStep()),
                            job.tool().map(t -> new net.minecraft.world.item.ItemStack(
                                    net.minecraft.core.registries.BuiltInRegistries.ITEM.get(t)))
                                    .orElse(net.minecraft.world.item.ItemStack.EMPTY));
                }
                colony.vars.put(k, Math.min(owed, 8.0 * dig.maxPerStep())); // dug out or unloaded: don't hoard
                continue;
            }
            if (def.herd().isPresent()) {
                // a pasture gives what its real animals give: the owed tasks are done by bodies while seen, else here
                // (its chunks kept loaded so the animals are there)
                SiteTypeDef.Herd herd = def.herd().get();
                boolean butcher = job.work().equals("butcher");
                String k = WorkLedger.key(site, def, job.work());
                double perDay = workers * (butcher ? herd.slaughterPerDay() : herd.tendPerDay())
                        * Policies.modifier(colony, def.yieldPerk());
                double owed = colony.vars.getOrDefault(k, 0.0) + perDay * days;
                if (Herds.ready(level, site)) {
                    if (!butcher && !bodies) {
                        Herds.regrow(level, site, days);
                    }
                    int n = bodies ? WorkLedger.excess(owed, perDay) : (int) Math.floor(owed);
                    if (n > 0) {
                        owed -= Herds.work(level, colony, site, herd, butcher, Math.min(n, 64));
                    }
                }
                colony.vars.put(k, Math.min(owed, Math.max(1, perDay))); // nothing to do: don't hoard
                continue;
            }
            if (def.fish().isPresent() || def.hive().isPresent()) {
                // a fishery's catch is rolled at its real water, an apiary's honey taken from hives the bees filled;
                // the owed catches and harvests are made by bodies while seen, else here
                String k = WorkLedger.key(site, def, job.work());
                double perDay = workers * def.fish().map(SiteTypeDef.Fish::catchesPerDay)
                        .orElseGet(() -> def.hive().get().harvestsPerDay()) * Policies.modifier(colony, def.yieldPerk());
                double owed = colony.vars.getOrDefault(k, 0.0) + perDay * days;
                int n = Math.min(bodies ? WorkLedger.excess(owed, perDay) : (int) Math.floor(owed), 64);
                if (n > 0) {
                    if (def.fish().isPresent()) {
                        if (Fields.load(level, site)[0]) {
                            owed -= Gather.fish(level, colony, site, def.fish().get(), job.tool().map(t ->
                                    new net.minecraft.world.item.ItemStack(
                                            net.minecraft.core.registries.BuiltInRegistries.ITEM.get(t)))
                                    .orElse(net.minecraft.world.item.ItemStack.EMPTY), n);
                        }
                    } else if (Herds.ready(level, site)) {
                        owed -= Gather.hives(level, colony, site, def.hive().get(), n);
                    }
                }
                colony.vars.put(k, Math.min(owed, Math.max(1, perDay)));
                continue;
            }
            if (job.work().equals("farm") || job.work().equals("chop")) {
                // farms and forestries give what is really reaped and felled: the owed cells are worked by bodies
                // while seen, else here in the world (its chunks loaded for it); the land grows by the site's clock
                // either way (Fields.growSites)
                String k = WorkLedger.key(site, def, job.work());
                double perDay = tended / cycle;
                double owed = colony.vars.getOrDefault(k, 0.0) + perDay * days;
                int n = bodies ? WorkLedger.excess(owed, perDay) : (int) Math.floor(owed);
                if (n > 0 && Fields.load(level, site)[0]) {
                    owed -= Fields.work(level, colony, site, job.work(), n);
                }
                colony.vars.put(k, Math.min(owed, site.cells.size()));
                continue;
            }
            List<SiteTypeDef.Yield> yields = def.yields();
            if (def.cropFromCells() && site.crop != null) {
                yields = Defs.crop(site.crop).map(CropDef::yields).orElse(yields);
            }
            double ripe = tended * days / cycle * haul * Policies.modifier(colony, def.yieldPerk());
            for (SiteTypeDef.Yield y : yields) {
                give(colony, "_site:" + site.id + ":" + y.item(), y.item(), ripe * y.perCell());
            }
        }
    }

    /** Adds whole items and keeps the fraction for next time. */
    private static void give(Colony colony, String carryKey, ResourceLocation item, double amount) {
        double total = amount + colony.vars.getOrDefault(carryKey, 0.0);
        int whole = (int) Math.floor(total);
        colony.vars.put(carryKey, total - whole);
        colony.stock.add(item, whole);
    }

    /**
     * A room job: batches a day of its recipes, while inputs last and the targets aren't met, in turn over its rooms.
     * Each room works from its own depot: inputs couriers brought, outputs left for them to take.
     */
    private static void roomWork(ServerLevel level, Colony colony, ResourceLocation jobId, JobDef job,
            double units) {
        ResourceLocation roomType = job.placeType().orElse(null);
        List<Room> rooms = colony.openRooms().stream().filter(r -> r.type().equals(roomType)).toList();
        if (rooms.isEmpty()) {
            return;
        }
        double batches = units * job.perWorker() + colony.vars.getOrDefault("_carry:" + job.name(), 0.0);
        int whole = (int) Math.floor(batches);
        colony.vars.put("_carry:" + job.name(), batches - whole);
        int turn = (int) (colony.vars.getOrDefault("_turn:" + job.name(), 0.0) % rooms.size());
        for (int b = 0; b < whole; b++) {
            boolean made = false;
            for (int k = 0; k < rooms.size() && !made; k++) {
                Room room = rooms.get(turn++ % rooms.size());
                Stock depot = Logistics.depot(colony, room);
                if (Logistics.full(level, colony, Logistics.key(room))) {
                    continue;
                }
                for (JobDef.Recipe r : Regions.recipes(colony, jobId, job)) {
                    if (targetMet(colony, r) || !has(depot, r.consumes())) {
                        continue;
                    }
                    r.consumes().forEach((item, n) -> depot.take(item, n));
                    r.produces().forEach((item, n) -> depot.add(item, n));
                    made = true;
                    break;
                }
            }
            if (!made) {
                break;
            }
        }
        colony.vars.put("_turn:" + job.name(), (double) (turn % rooms.size()));
    }

    private static boolean targetMet(Colony colony, JobDef.Recipe r) {
        for (Map.Entry<ResourceLocation, Integer> out : r.produces().entrySet()) {
            int target = colony.targets.getOrDefault(out.getKey(), r.keep().orElse(-1));
            if (target < 0 || Logistics.total(colony, out.getKey()) < target) {
                return false;
            }
        }
        return true;
    }

    private static boolean has(Stock stock, Map<ResourceLocation, Integer> items) {
        for (Map.Entry<ResourceLocation, Integer> e : items.entrySet()) {
            if (stock.count(e.getKey()) < e.getValue()) {
                return false;
            }
        }
        return true;
    }

    // ---- growth

    /**
     * Newcomers. On the immigration timer, when the colony is content and fed (and has a bed for one more), a newcomer
     * comes to the Hall as an applicant ({@link Colony.Applicant}); up to {@code max_waiting} wait at once. The owner
     * can welcome or turn each away on the colony screen; one nobody turned away joins by themselves after
     * {@code decide_days} if there is still room. {@code decide_days} 0 lets newcomers in at once, as before.
     */
    private static void immigration(ServerLevel level, Colony colony, long now, Settings s, RandomSource random) {
        if (!RRConfig.IMMIGRATION.get()) {
            return;
        }
        Settings.Immigration im = s.immigration();
        // applicants whose time is up join by themselves, oldest first, while there is room
        for (var it = colony.applicants.iterator(); it.hasNext(); ) {
            Colony.Applicant a = it.next();
            if (a.joinAt() > now || !roomForOne(colony, im)) {
                continue;
            }
            it.remove();
            join(level, colony, a.colonist());
        }
        if (now < colony.nextImmigrant) {
            return;
        }
        colony.nextImmigrant = now + (long) (im.everyDays() * DAY / Math.max(0.05,
                Policies.modifier(colony, "immigration")));
        if (colony.applicants.size() >= Math.max(1, im.maxWaiting())) {
            return;
        }
        List<Colonist> living = colony.living();
        if (im.maxPopulation() > 0 && living.size() + colony.applicants.size() >= im.maxPopulation()) {
            return;
        }
        double mood = living.stream().mapToDouble(c -> c.mood).average().orElse(s.mood().base());
        if (mood < im.minMood()) {
            return;
        }
        double perDay = Math.max(1, foodPerDay(colony));
        if (foodPoints(colony) / perDay < im.minFoodDays()) {
            return;
        }
        if (im.needsBed() && Assign.freeBeds(colony) <= colony.applicants.size()) {
            return;
        }
        Recruit.roll(level, colony, now, random).ifPresent(c -> {
            if (im.decideDays() <= 0) {
                join(level, colony, c);
                return;
            }
            colony.applicants.add(new Colony.Applicant(c, now, now + (long) (im.decideDays() * DAY)));
            Events.log(level.getServer(), colony, Events.APPLIED, c, c.who.race().toString());
        });
    }

    private static boolean roomForOne(Colony colony, Settings.Immigration im) {
        if (im.maxPopulation() > 0 && colony.living().size() >= im.maxPopulation()) {
            return false;
        }
        return !im.needsBed() || Assign.freeBeds(colony) > 0;
    }

    private static void join(ServerLevel level, Colony colony, Colonist c) {
        colony.colonists.add(c);
        Events.log(level.getServer(), colony, Events.ARRIVED, c, c.who.race().toString());
    }

    /**
     * The owner's answer to an applicant: {@code welcome} lets them in now (a bed still needed, if the settings say
     * so), otherwise they are turned away and leave. Returns a reason it could not be done, or null.
     */
    public static String decide(ServerLevel level, Colony colony, java.util.UUID applicant, boolean welcome) {
        Colony.Applicant found = null;
        for (Colony.Applicant a : colony.applicants) {
            if (a.colonist().id().equals(applicant)) {
                found = a;
            }
        }
        if (found == null) {
            return "That newcomer has gone.";
        }
        if (welcome && !roomForOne(colony, Defs.settings().immigration())) {
            return "No free bed for them yet.";
        }
        colony.applicants.remove(found);
        if (welcome) {
            join(level, colony, found.colonist());
        } else {
            Events.log(level.getServer(), colony, Events.TURNED_AWAY, found.colonist(),
                    found.colonist().who.race().toString());
        }
        return null;
    }

    private static void runRules(ServerLevel level, Colony colony, long now) {
        if (colony.programs.isEmpty()) {
            return;
        }
        var world = level.getServer().overworld();
        // the day time at this step (catch-up steps are in the past)
        ColonyRuleContext ctx = new ColonyRuleContext(level, colony, now,
                world.getDayTime() - (world.getGameTime() - now));
        for (RuleProgram p : colony.programs) {
            if (colony.steps % Math.max(1, p.everyPeriods()) == 0 && RuleCheck.allowed(colony, p) == null) {
                p.run(ctx);
            }
        }
    }

    private static void levelUp(ServerLevel level, Colony colony) {
        int pop = colony.living().size();
        int reached = 1;
        for (LevelDef l : Defs.levels()) {
            boolean ok = pop >= l.population();
            for (Map.Entry<ResourceLocation, Integer> r : l.rooms().entrySet()) {
                long n = colony.openRooms().stream().filter(x -> x.type().equals(r.getKey())).count();
                ok &= n >= r.getValue();
            }
            if (ok) {
                reached = Math.max(reached, l.level());
            }
        }
        if (reached != colony.level) {
            int old = colony.level;
            colony.level = reached;
            Policies.fit(colony);
            Events.log(level.getServer(), colony, Events.LEVEL, null, old + " -> " + reached);
        }
    }
}
