package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/** Phase 4's numbers ({@code colony.json}, "trade"): markets and prices, caravans. */
public record TradeSettings(Market market, Caravans caravan, Routes routes) {
    public static final TradeSettings DEFAULT = new TradeSettings(Market.DEFAULT, Caravans.DEFAULT, Routes.DEFAULT);
    public static final Codec<TradeSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Market.CODEC.optionalFieldOf("market", Market.DEFAULT).forGetter(TradeSettings::market),
            Caravans.CODEC.optionalFieldOf("caravan", Caravans.DEFAULT).forGetter(TradeSettings::caravan),
            Routes.CODEC.optionalFieldOf("routes", Routes.DEFAULT).forGetter(TradeSettings::routes))
            .apply(i, TradeSettings::new));

    /**
     * Caravan routes ({@code sim/TradeRoutes}): A* over a grid of {@code cell} blocks. A cell's cost is its width in
     * blocks times: {@code road_costs[tier - 1]} on a road (tiers 1 track, 2 road, 3 paved: from the API's road
     * providers, or a road surface block, {@code #ringrealms:road_surface}), {@code rough_cost} in rough biomes
     * ({@code #ringrealms:rough}), else 1. Water (in a loaded chunk the real surface, else biomes
     * {@code #ringrealms:water}) is crossed only on a road or a registered bridge.
     *
     * @param cell the grid's cell width in blocks
     * @param margin cells the search may stray outside the box round both ends
     * @param maxNodes most cells one search looks at before giving up
     * @param keepDays how long a planned route is kept before it is planned again (bridges built or broken plan
     *                 again at once)
     * @param waterDepth blocks under the surface (or a deck) searched for water
     */
    public record Routes(int cell, List<Double> roadCosts, double roughCost, int margin, int maxNodes,
            double keepDays, int waterDepth) {
        public static final Routes DEFAULT = new Routes(16, List.of(0.7, 0.5, 0.35), 3, 32, 60000, 1, 12);
        public static final Codec<Routes> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 256).optionalFieldOf("cell", DEFAULT.cell).forGetter(Routes::cell),
                Codec.DOUBLE.listOf().optionalFieldOf("road_costs", DEFAULT.roadCosts).forGetter(Routes::roadCosts),
                Codec.DOUBLE.optionalFieldOf("rough_cost", DEFAULT.roughCost).forGetter(Routes::roughCost),
                Codec.INT.optionalFieldOf("margin", DEFAULT.margin).forGetter(Routes::margin),
                Codec.INT.optionalFieldOf("max_nodes", DEFAULT.maxNodes).forGetter(Routes::maxNodes),
                Codec.DOUBLE.optionalFieldOf("keep_days", DEFAULT.keepDays).forGetter(Routes::keepDays),
                Codec.INT.optionalFieldOf("water_depth", DEFAULT.waterDepth).forGetter(Routes::waterDepth))
                .apply(i, Routes::new));

        public double roadCost(int tier) {
            if (tier <= 0 || roadCosts.isEmpty()) {
                return 1;
            }
            return roadCosts.get(Math.min(tier, roadCosts.size()) - 1);
        }
    }

    /**
     * Caravans ({@code sim/Caravans}). Pack animals are the entity types in {@code #ringrealms:pack_animals}.
     *
     * @param carryPerMember items each member carries, {@code carryPerAnimal} each pack animal
     * @param blocksPerDay how far a caravan walks a day (a route's cost in blocks), {@code loadedSlowdown} the share
     *                     of speed lost when fully loaded
     * @param minDays shortest leg
     * @param coinShare share of the treasury a caravan takes to buy with
     * @param maxMembers most colonists in one caravan
     * @param gatherHours hours the members and animals take to gather at the Town Hall before setting off
     * @param catchUp watched, a caravan's bodies more than this many blocks from where its schedule puts it are put
     *                there (a river, a cliff, a mob in the way): the schedule, not the pathfinder, decides
     * @param leadBlocks watched, how far ahead of its scheduled place a caravan's bodies walk
     */
    public record Caravans(int carryPerMember, int carryPerAnimal, double blocksPerDay, double loadedSlowdown,
            double minDays, double coinShare, int maxMembers, double gatherHours, double catchUp, double leadBlocks) {
        public static final Caravans DEFAULT = new Caravans(64, 256, 2400, 0.3, 0.1, 0.5, 8, 1, 24, 3);
        public static final Codec<Caravans> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("carry_per_member", DEFAULT.carryPerMember).forGetter(Caravans::carryPerMember),
                Codec.INT.optionalFieldOf("carry_per_animal", DEFAULT.carryPerAnimal).forGetter(Caravans::carryPerAnimal),
                Codec.DOUBLE.optionalFieldOf("blocks_per_day", DEFAULT.blocksPerDay).forGetter(Caravans::blocksPerDay),
                Codec.DOUBLE.optionalFieldOf("loaded_slowdown", DEFAULT.loadedSlowdown)
                        .forGetter(Caravans::loadedSlowdown),
                Codec.DOUBLE.optionalFieldOf("min_days", DEFAULT.minDays).forGetter(Caravans::minDays),
                Codec.DOUBLE.optionalFieldOf("coin_share", DEFAULT.coinShare).forGetter(Caravans::coinShare),
                Codec.INT.optionalFieldOf("max_members", DEFAULT.maxMembers).forGetter(Caravans::maxMembers),
                Codec.DOUBLE.optionalFieldOf("gather_hours", DEFAULT.gatherHours).forGetter(Caravans::gatherHours),
                Codec.DOUBLE.optionalFieldOf("catch_up", DEFAULT.catchUp).forGetter(Caravans::catchUp),
                Codec.DOUBLE.optionalFieldOf("lead_blocks", DEFAULT.leadBlocks).forGetter(Caravans::leadBlocks))
                .apply(i, Caravans::new));
    }

    /**
     * Prices ({@code sim/Market}). A good's price is its value times a supply factor: (need / stock) to the power
     * {@code elasticity}, clamped to {@code minFactor}..{@code maxFactor}, where need is {@code needPerColonist} per
     * colonist plus what the colony's recipes use in {@code targetDays}.
     *
     * @param defaultValue the value of an item no value file lists
     * @param targetDays days of use the colony wants in store
     * @param needPerColonist goods of any kind a colonist wants kept
     * @param foodPerColonistDay food items a colonist eats a day (food's need)
     * @param elasticity how fast prices move with supply
     * @param minFactor cheapest a glut makes a good, {@code maxFactor} dearest scarcity makes it
     * @param sellShare what the colony pays for a good, as a share of what it charges
     * @param giftValue value of a gift that cheers every colonist (smaller gifts cheer in proportion of chance)
     * @param resentValue value taken for nothing that every colonist resents
     * @param coinRecoverPerDay share of the gap to full worth a debased coin regains a day once debasing stops
     * @param minCoinWorth the lowest a debased coin falls
     */
    public record Market(double defaultValue, double targetDays, double needPerColonist, double foodPerColonistDay,
            double elasticity, double minFactor, double maxFactor, double sellShare, double giftValue,
            double resentValue, double coinRecoverPerDay, double minCoinWorth) {
        public static final Market DEFAULT = new Market(1, 4, 2, 3, 0.5, 0.4, 3, 0.7, 40, 20, 0.05, 0.1);
        public static final Codec<Market> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("default_value", DEFAULT.defaultValue).forGetter(Market::defaultValue),
                Codec.DOUBLE.optionalFieldOf("target_days", DEFAULT.targetDays).forGetter(Market::targetDays),
                Codec.DOUBLE.optionalFieldOf("need_per_colonist", DEFAULT.needPerColonist)
                        .forGetter(Market::needPerColonist),
                Codec.DOUBLE.optionalFieldOf("food_per_colonist_day", DEFAULT.foodPerColonistDay)
                        .forGetter(Market::foodPerColonistDay),
                Codec.DOUBLE.optionalFieldOf("elasticity", DEFAULT.elasticity).forGetter(Market::elasticity),
                Codec.DOUBLE.optionalFieldOf("min_factor", DEFAULT.minFactor).forGetter(Market::minFactor),
                Codec.DOUBLE.optionalFieldOf("max_factor", DEFAULT.maxFactor).forGetter(Market::maxFactor),
                Codec.DOUBLE.optionalFieldOf("sell_share", DEFAULT.sellShare).forGetter(Market::sellShare),
                Codec.DOUBLE.optionalFieldOf("gift_value", DEFAULT.giftValue).forGetter(Market::giftValue),
                Codec.DOUBLE.optionalFieldOf("resent_value", DEFAULT.resentValue).forGetter(Market::resentValue),
                Codec.DOUBLE.optionalFieldOf("coin_recover_per_day", DEFAULT.coinRecoverPerDay)
                        .forGetter(Market::coinRecoverPerDay),
                Codec.DOUBLE.optionalFieldOf("min_coin_worth", DEFAULT.minCoinWorth).forGetter(Market::minCoinWorth))
                .apply(i, Market::new));
    }
}
