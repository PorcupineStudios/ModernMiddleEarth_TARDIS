package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What a policy does to the colony's market ({@code "market"} in a policy file). Across a colony's policies the most
 * generous {@code take} wins, donating is allowed only if every policy allows it, barter if any asks for it, and
 * debasement adds up.
 *
 * @param take what the owner may take without paying: {@code pay} (nothing), {@code tithe} (up to
 *             {@code titheShare} of each good a week), {@code free} (anything)
 * @param titheShare under {@code tithe}, the share of each good the owner may take a week
 * @param donate whether the colony accepts gifts
 * @param barter no coins: what the owner sells is credit for what they buy, by value
 * @param debasePerDay share of its worth the colony's coin loses a day while in force (and the treasury gains, minted
 *                     from clipped coin)
 */
public record MarketRules(String take, double titheShare, boolean donate, boolean barter, double debasePerDay) {
    public static final String PAY = "pay";
    public static final String TITHE = "tithe";
    public static final String FREE = "free";
    public static final MarketRules DEFAULT = new MarketRules(PAY, 0, true, false, 0);
    public static final Codec<MarketRules> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("take", PAY).forGetter(MarketRules::take),
            Codec.DOUBLE.optionalFieldOf("tithe_share", 0.0).forGetter(MarketRules::titheShare),
            Codec.BOOL.optionalFieldOf("donate", true).forGetter(MarketRules::donate),
            Codec.BOOL.optionalFieldOf("barter", false).forGetter(MarketRules::barter),
            Codec.DOUBLE.optionalFieldOf("debase_per_day", 0.0).forGetter(MarketRules::debasePerDay))
            .apply(i, MarketRules::new));
}
