package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Phase 4's numbers ({@code colony.json}, "trade"): markets and prices; caravans and routes come later. */
public record TradeSettings(Market market) {
    public static final TradeSettings DEFAULT = new TradeSettings(Market.DEFAULT);
    public static final Codec<TradeSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Market.CODEC.optionalFieldOf("market", Market.DEFAULT).forGetter(TradeSettings::market))
            .apply(i, TradeSettings::new));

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
