package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;

/**
 * Colony tuning ({@code data/ringrealms/ringrealms/settings/colony.json}; a pack replaces the file to change it).
 * Every number here is read on use, so {@code /reload} applies changes live.
 */
public record Settings(Sim sim, Food food, Mood mood, Immigration immigration, Work work, Machines machines,
        JusticeSettings justice, Logistics logistics, TradeSettings trade, Buildings buildings) {
    public static final Codec<Settings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Sim.CODEC.optionalFieldOf("sim", Sim.DEFAULT).forGetter(Settings::sim),
            Food.CODEC.optionalFieldOf("food", Food.DEFAULT).forGetter(Settings::food),
            Mood.CODEC.optionalFieldOf("mood", Mood.DEFAULT).forGetter(Settings::mood),
            Immigration.CODEC.optionalFieldOf("immigration", Immigration.DEFAULT).forGetter(Settings::immigration),
            Work.CODEC.optionalFieldOf("work", Work.DEFAULT).forGetter(Settings::work),
            Machines.CODEC.optionalFieldOf("machines", Machines.DEFAULT).forGetter(Settings::machines),
            JusticeSettings.CODEC.optionalFieldOf("justice", JusticeSettings.DEFAULT).forGetter(Settings::justice),
            Logistics.CODEC.optionalFieldOf("logistics", Logistics.DEFAULT).forGetter(Settings::logistics),
            TradeSettings.CODEC.optionalFieldOf("trade", TradeSettings.DEFAULT).forGetter(Settings::trade),
            Buildings.CODEC.optionalFieldOf("buildings", Buildings.DEFAULT).forGetter(Settings::buildings))
            .apply(i, Settings::new));

    public static final Settings DEFAULT = new Settings(Sim.DEFAULT, Food.DEFAULT, Mood.DEFAULT, Immigration.DEFAULT,
            Work.DEFAULT, Machines.DEFAULT, JusticeSettings.DEFAULT, Logistics.DEFAULT, TradeSettings.DEFAULT,
            Buildings.DEFAULT);

    /**
     * Buildings looking after themselves ({@code sim/Remeasure}, {@code net/PlaqueLabels}).
     *
     * @param remeasureTicks a block changed in or around a registered building has it measured again this many ticks
     *                       later, and no building is measured more often than this
     * @param labelTicks how often players near a colony are sent its plaques' labels (only when they changed)
     */
    public record Buildings(int remeasureTicks, int labelTicks) {
        public static final Buildings DEFAULT = new Buildings(40, 40);
        public static final Codec<Buildings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("remeasure_ticks", DEFAULT.remeasureTicks).forGetter(Buildings::remeasureTicks),
                Codec.INT.optionalFieldOf("label_ticks", DEFAULT.labelTicks).forGetter(Buildings::labelTicks))
                .apply(i, Buildings::new));
    }

    /**
     * Couriers and depots ({@code sim/Logistics}).
     *
     * @param carry items a courier carries on one trip
     * @param minLoad fewest items an output-only trip waits for (unless the depot is full)
     * @param inputBatches recipe batches of inputs a workplace asks for
     * @param seedKeep seeds a farm keeps, {@code saplingKeep} saplings a forestry, {@code feedKeep} feed a pasture,
     *                 {@code containerKeep} buckets and such a pasture
     * @param walkSpeed blocks a courier walks a tick, {@code stopTicks} ticks it spends at each chest
     * @param workTicks working ticks in a courier's day, {@code selfHaulTicks} in a worker's day for carrying its own
     *                  goods when the colony has no courier
     * @param depotStacks stacks a workplace without a chest can hold before its work stops
     * @param hallRadius chests this close to the Town Hall are storehouse chests
     * @param syncTicks how often chests and depots are matched while a player is near
     */
    public record Logistics(int carry, int minLoad, int inputBatches, int seedKeep, int saplingKeep, int feedKeep,
            int containerKeep, double walkSpeed, int stopTicks, int workTicks, int selfHaulTicks, int depotStacks,
            int hallRadius, int syncTicks) {
        public static final Logistics DEFAULT = new Logistics(128, 32, 4, 16, 8, 8, 4, 0.2, 40, 9000, 2000, 27, 3, 20);
        public static final Codec<Logistics> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("carry", DEFAULT.carry).forGetter(Logistics::carry),
                Codec.INT.optionalFieldOf("min_load", DEFAULT.minLoad).forGetter(Logistics::minLoad),
                Codec.INT.optionalFieldOf("input_batches", DEFAULT.inputBatches).forGetter(Logistics::inputBatches),
                Codec.INT.optionalFieldOf("seed_keep", DEFAULT.seedKeep).forGetter(Logistics::seedKeep),
                Codec.INT.optionalFieldOf("sapling_keep", DEFAULT.saplingKeep).forGetter(Logistics::saplingKeep),
                Codec.INT.optionalFieldOf("feed_keep", DEFAULT.feedKeep).forGetter(Logistics::feedKeep),
                Codec.INT.optionalFieldOf("container_keep", DEFAULT.containerKeep).forGetter(Logistics::containerKeep),
                Codec.DOUBLE.optionalFieldOf("walk_speed", DEFAULT.walkSpeed).forGetter(Logistics::walkSpeed),
                Codec.INT.optionalFieldOf("stop_ticks", DEFAULT.stopTicks).forGetter(Logistics::stopTicks),
                Codec.INT.optionalFieldOf("work_ticks", DEFAULT.workTicks).forGetter(Logistics::workTicks),
                Codec.INT.optionalFieldOf("self_haul_ticks", DEFAULT.selfHaulTicks).forGetter(Logistics::selfHaulTicks),
                Codec.INT.optionalFieldOf("depot_stacks", DEFAULT.depotStacks).forGetter(Logistics::depotStacks),
                Codec.INT.optionalFieldOf("hall_radius", DEFAULT.hallRadius).forGetter(Logistics::hallRadius),
                Codec.INT.optionalFieldOf("sync_ticks", DEFAULT.syncTicks).forGetter(Logistics::syncTicks))
                .apply(i, Logistics::new));
    }

    /**
     * Machine posts (the Create patch): a post lets its machine run while an operator is posted and its wear is
     * under {@code maxWear}; running wears it, mechanics take wear off with oil from the stores.
     *
     * @param wearPerDay wear a running machine gains a day
     * @param maxWear wear at which it stops until fixed
     * @param oil the item mechanics use
     * @param wearPerOil wear one oil takes off
     * @param fixFrom mechanics only fix machines worn at least this much (so oil isn't spent on new machines)
     * @param colonyRadius how far from the Town Hall a post joins the colony
     */
    public record Machines(double wearPerDay, double maxWear, ResourceLocation oil, double wearPerOil, double fixFrom,
            int colonyRadius) {
        public static final Machines DEFAULT = new Machines(20, 100,
                ResourceLocation.fromNamespaceAndPath("ringrealms", "machine_oil"), 25, 25, 80);
        public static final Codec<Machines> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("wear_per_day", DEFAULT.wearPerDay).forGetter(Machines::wearPerDay),
                Codec.DOUBLE.optionalFieldOf("max_wear", DEFAULT.maxWear).forGetter(Machines::maxWear),
                ResourceLocation.CODEC.optionalFieldOf("oil", DEFAULT.oil).forGetter(Machines::oil),
                Codec.DOUBLE.optionalFieldOf("wear_per_oil", DEFAULT.wearPerOil).forGetter(Machines::wearPerOil),
                Codec.DOUBLE.optionalFieldOf("fix_from", DEFAULT.fixFrom).forGetter(Machines::fixFrom),
                Codec.INT.optionalFieldOf("colony_radius", DEFAULT.colonyRadius).forGetter(Machines::colonyRadius))
                .apply(i, Machines::new));
    }

    /**
     * @param periodTicks how often a colony's simulation steps (unseen and seen alike)
     * @param observeRadius a player this close to the Town Hall (same dimension) sees the colony: bodies walk
     * @param colonyRadius rooms and work sites count within this distance of the Town Hall
     * @param hallGap least distance between two Town Halls
     * @param firstSettlers colonists a new colony starts with
     * @param starterFood food items (id -> count) a new colony starts with
     * @param maxBodies most colonist bodies one colony shows at once (the rest stay simulated)
     * @param recheckPeriods rooms and sites are measured again every this many steps
     * @param forgetDeadDays days the dead stay in the colony's records (the history log keeps them for good)
     */
    public record Sim(int periodTicks, int observeRadius, int colonyRadius, int hallGap, int firstSettlers,
            Map<String, Integer> starterFood, int maxBodies, int recheckPeriods, double forgetDeadDays,
            int stuckTicks, int lostDistance, int bodyActTicks, int joinDistance, int pathBudget, double trunkMaxAgeDays,
            boolean workUnloadedLand) {
        public static final Sim DEFAULT = new Sim(600, 64, 80, 160, 4, Map.of("minecraft:bread", 24,
                "minecraft:wheat_seeds", 16), 40, 20, 30, 100, 32, 40, 12, 8, 1, true);
        public static final Codec<Sim> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("period_ticks", DEFAULT.periodTicks).forGetter(Sim::periodTicks),
                Codec.INT.optionalFieldOf("observe_radius", DEFAULT.observeRadius).forGetter(Sim::observeRadius),
                Codec.INT.optionalFieldOf("colony_radius", DEFAULT.colonyRadius).forGetter(Sim::colonyRadius),
                Codec.INT.optionalFieldOf("hall_gap", DEFAULT.hallGap).forGetter(Sim::hallGap),
                Codec.INT.optionalFieldOf("first_settlers", DEFAULT.firstSettlers).forGetter(Sim::firstSettlers),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("starter_food", DEFAULT.starterFood)
                        .forGetter(Sim::starterFood),
                Codec.INT.optionalFieldOf("max_bodies", DEFAULT.maxBodies).forGetter(Sim::maxBodies),
                Codec.INT.optionalFieldOf("recheck_periods", DEFAULT.recheckPeriods).forGetter(Sim::recheckPeriods),
                Codec.DOUBLE.optionalFieldOf("forget_dead_days", DEFAULT.forgetDeadDays)
                        .forGetter(Sim::forgetDeadDays),
                Codec.INT.optionalFieldOf("stuck_ticks", DEFAULT.stuckTicks).forGetter(Sim::stuckTicks),
                Codec.INT.optionalFieldOf("lost_distance", DEFAULT.lostDistance).forGetter(Sim::lostDistance),
                Codec.INT.optionalFieldOf("body_act_ticks", DEFAULT.bodyActTicks).forGetter(Sim::bodyActTicks),
                Codec.INT.optionalFieldOf("join_distance", DEFAULT.joinDistance).forGetter(Sim::joinDistance),
                Codec.INT.optionalFieldOf("path_budget", DEFAULT.pathBudget).forGetter(Sim::pathBudget),
                Codec.DOUBLE.optionalFieldOf("trunk_max_age_days", DEFAULT.trunkMaxAgeDays)
                        .forGetter(Sim::trunkMaxAgeDays),
                Codec.BOOL.optionalFieldOf("work_unloaded_land", DEFAULT.workUnloadedLand)
                        .forGetter(Sim::workUnloadedLand))
                .apply(i, Sim::new));
    }

    /**
     * @param eatBelow a colonist eats when the food need is under this
     * @param eatUpTo and eats until it reaches this
     * @param starvationDays days at an empty food bar before each starvation step after the first (mood): work
     *                       slows, then sick in bed, then death
     * @param starvingWork work speed while starving (step 2)
     * @param recoverDays days of being fed for a starvation step to heal
     */
    public record Food(double eatBelow, double eatUpTo, List<Double> starvationDays, double starvingWork,
            double recoverDays) {
        public static final Food DEFAULT = new Food(60, 95, List.of(1.0, 2.0, 4.0), 0.5, 1.0);
        public static final Codec<Food> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("eat_below", DEFAULT.eatBelow).forGetter(Food::eatBelow),
                Codec.DOUBLE.optionalFieldOf("eat_up_to", DEFAULT.eatUpTo).forGetter(Food::eatUpTo),
                Codec.DOUBLE.listOf().optionalFieldOf("starvation_days", DEFAULT.starvationDays)
                        .forGetter(Food::starvationDays),
                Codec.DOUBLE.optionalFieldOf("starving_work", DEFAULT.starvingWork).forGetter(Food::starvingWork),
                Codec.DOUBLE.optionalFieldOf("recover_days", DEFAULT.recoverDays).forGetter(Food::recoverDays))
                .apply(i, Food::new));

        public double stepDays(int step) {
            return starvationDays.isEmpty() ? 1 : starvationDays.get(Math.min(step, starvationDays.size() - 1));
        }
    }

    /**
     * @param base mood with no thoughts
     * @param minorBreak under this, minor breaks can happen (sulking, binge eating)
     * @param majorBreak under this, major ones (wandering off, brawls)
     * @param inspire over this, inspirations can happen
     * @param breakChancePerDay chance a day, under a threshold, that a break starts
     * @param breakDays how long a break lasts
     * @param inspireChancePerDay chance a day, over the threshold, of an inspiration
     * @param inspireDays how long one lasts
     * @param inspiredWork work speed while inspired
     */
    public record Mood(double base, double minorBreak, double majorBreak, double inspire, double breakChancePerDay,
            double breakDays, double inspireChancePerDay, double inspireDays, double inspiredWork) {
        public static final Mood DEFAULT = new Mood(50, 25, 10, 85, 0.6, 0.5, 0.3, 1.0, 1.5);
        public static final Codec<Mood> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("base", DEFAULT.base).forGetter(Mood::base),
                Codec.DOUBLE.optionalFieldOf("minor_break", DEFAULT.minorBreak).forGetter(Mood::minorBreak),
                Codec.DOUBLE.optionalFieldOf("major_break", DEFAULT.majorBreak).forGetter(Mood::majorBreak),
                Codec.DOUBLE.optionalFieldOf("inspire", DEFAULT.inspire).forGetter(Mood::inspire),
                Codec.DOUBLE.optionalFieldOf("break_chance_per_day", DEFAULT.breakChancePerDay)
                        .forGetter(Mood::breakChancePerDay),
                Codec.DOUBLE.optionalFieldOf("break_days", DEFAULT.breakDays).forGetter(Mood::breakDays),
                Codec.DOUBLE.optionalFieldOf("inspire_chance_per_day", DEFAULT.inspireChancePerDay)
                        .forGetter(Mood::inspireChancePerDay),
                Codec.DOUBLE.optionalFieldOf("inspire_days", DEFAULT.inspireDays).forGetter(Mood::inspireDays),
                Codec.DOUBLE.optionalFieldOf("inspired_work", DEFAULT.inspiredWork).forGetter(Mood::inspiredWork))
                .apply(i, Mood::new));
    }

    /**
     * @param everyDays at most one newcomer this often
     * @param minMood the colony's average mood must be at least this
     * @param minFoodDays and its stores must feed everyone this many days
     * @param needsBed a newcomer needs a free bed
     * @param maxPopulation newcomers stop at this many (0 = no limit)
     */
    public record Immigration(double everyDays, double minMood, double minFoodDays, boolean needsBed,
            int maxPopulation) {
        public static final Immigration DEFAULT = new Immigration(1.0, 40, 2, true, 0);
        public static final Codec<Immigration> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("every_days", DEFAULT.everyDays).forGetter(Immigration::everyDays),
                Codec.DOUBLE.optionalFieldOf("min_mood", DEFAULT.minMood).forGetter(Immigration::minMood),
                Codec.DOUBLE.optionalFieldOf("min_food_days", DEFAULT.minFoodDays).forGetter(Immigration::minFoodDays),
                Codec.BOOL.optionalFieldOf("needs_bed", DEFAULT.needsBed).forGetter(Immigration::needsBed),
                Codec.INT.optionalFieldOf("max_population", DEFAULT.maxPopulation).forGetter(Immigration::maxPopulation))
                .apply(i, Immigration::new));
    }

    /**
     * @param skillMax highest skill level
     * @param skillGainPerDay levels a full day of work adds (times the passion factor)
     * @param passionGain gain factor for no passion, a passion, a burning passion
     * @param statMax highest stat
     * @param buildPerDay blocks one builder places a day when unseen
     * @param haulBase work sites' yield with no haulers (workers carry their own harvest)
     * @param haulPerWorker yield added by each hauler
     * @param haulMax highest yield factor from haulers
     * @param seenBacklogDays watched, bodies work a site's owed work; what is owed past this many days of the site's
     *                        rate is worked off by the step, so bodies that fall behind lose nothing
     */
    public record Work(int skillMax, double skillGainPerDay, List<Double> passionGain, int statMax,
            double buildPerDay, double haulBase, double haulPerWorker, double haulMax, double seenBacklogDays) {
        public static final Work DEFAULT = new Work(20, 0.25, List.of(0.5, 1.0, 1.5), 20, 200, 0.85, 0.1, 1.15, 0.1);
        public static final Codec<Work> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("skill_max", DEFAULT.skillMax).forGetter(Work::skillMax),
                Codec.DOUBLE.optionalFieldOf("skill_gain_per_day", DEFAULT.skillGainPerDay)
                        .forGetter(Work::skillGainPerDay),
                Codec.DOUBLE.listOf().optionalFieldOf("passion_gain", DEFAULT.passionGain)
                        .forGetter(Work::passionGain),
                Codec.INT.optionalFieldOf("stat_max", DEFAULT.statMax).forGetter(Work::statMax),
                Codec.DOUBLE.optionalFieldOf("build_per_day", DEFAULT.buildPerDay).forGetter(Work::buildPerDay),
                Codec.DOUBLE.optionalFieldOf("haul_base", DEFAULT.haulBase).forGetter(Work::haulBase),
                Codec.DOUBLE.optionalFieldOf("haul_per_worker", DEFAULT.haulPerWorker).forGetter(Work::haulPerWorker),
                Codec.DOUBLE.optionalFieldOf("haul_max", DEFAULT.haulMax).forGetter(Work::haulMax),
                Codec.DOUBLE.optionalFieldOf("seen_backlog_days", DEFAULT.seenBacklogDays)
                        .forGetter(Work::seenBacklogDays))
                .apply(i, Work::new));
    }

}
