package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * Every number about the Zygons that is not a caste's own: {@code data/<ns>/tardis/zygon/rules/default.json}. All
 * fields are optional, times are in ticks and distances in blocks. Loads with {@code /reload}.
 */
public record ZygonRules(Venom venom, Print print, Infiltration infiltration, Tells tells, Boxes boxes,
        Beast skarasen, List<MerchantOffer> offers) {

    /** The sting: how long it stuns mobs and players, and the poison after it. */
    public record Venom(int stunMob, int stunPlayer, int poison, int poisonLevel) {
        static final Codec<Venom> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("stun_mob", 600).forGetter(Venom::stunMob),
                Codec.INT.optionalFieldOf("stun_player", 50).forGetter(Venom::stunPlayer),
                Codec.INT.optionalFieldOf("poison", 80).forGetter(Venom::poison),
                Codec.INT.optionalFieldOf("poison_level", 0).forGetter(Venom::poisonLevel))
                .apply(i, Venom::new));
    }

    /**
     * A body print: {@code lifetime} while the original lives in a pod, {@code unlinked_lifetime} when it was taken
     * from somebody who isn't in one; a Zygon goes back once less than {@code renew_at} (0..1) is left.
     */
    public record Print(int lifetime, int unlinkedLifetime, float renewAt, float stale) {
        static final Codec<Print> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(20, Integer.MAX_VALUE).optionalFieldOf("lifetime", 24000).forGetter(Print::lifetime),
                Codec.intRange(20, Integer.MAX_VALUE).optionalFieldOf("unlinked_lifetime", 1800)
                        .forGetter(Print::unlinkedLifetime),
                Codec.FLOAT.optionalFieldOf("renew_at", 0.35f).forGetter(Print::renewAt),
                Codec.FLOAT.optionalFieldOf("stale", 0.2f).forGetter(Print::stale))
                .apply(i, Print::new));
    }

    /**
     * Taking people: how far a Zygon looks for a victim, how near a player must be to count as a witness, how many
     * impostors may live round one place, how long between tries, how far home may be, and how likely (per second) a
     * disguised one turns on a lone player at night.
     */
    public record Infiltration(double searchRadius, double witnessRadius, int maxImpostors, double impostorRadius,
            int cooldown, double homeRadius, float ambushChance, int excusesBeforeReveal, float splinterShare,
            int blockedAfterUnmasking) {
        static final Codec<Infiltration> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("search_radius", 40.0).forGetter(Infiltration::searchRadius),
                Codec.DOUBLE.optionalFieldOf("witness_radius", 14.0).forGetter(Infiltration::witnessRadius),
                Codec.INT.optionalFieldOf("max_impostors", 3).forGetter(Infiltration::maxImpostors),
                Codec.DOUBLE.optionalFieldOf("impostor_radius", 64.0).forGetter(Infiltration::impostorRadius),
                Codec.INT.optionalFieldOf("cooldown", 1200).forGetter(Infiltration::cooldown),
                Codec.DOUBLE.optionalFieldOf("home_radius", 64.0).forGetter(Infiltration::homeRadius),
                Codec.FLOAT.optionalFieldOf("ambush_chance", 0.01f).forGetter(Infiltration::ambushChance),
                Codec.INT.optionalFieldOf("excuses_before_reveal", 4).forGetter(Infiltration::excusesBeforeReveal),
                Codec.FLOAT.optionalFieldOf("splinter_share", 0.15f).forGetter(Infiltration::splinterShare),
                Codec.INT.optionalFieldOf("blocked_after_unmasking", 72000)
                        .forGetter(Infiltration::blockedAfterUnmasking))
                .apply(i, Infiltration::new));
    }

    /** What gives them away: how near animals sense them, how near they let fire come, and how much worse they burn. */
    public record Tells(double animalRadius, double fireRadius, float fireDamage) {
        static final Codec<Tells> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("animal_radius", 7.0).forGetter(Tells::animalRadius),
                Codec.DOUBLE.optionalFieldOf("fire_radius", 6.0).forGetter(Tells::fireRadius),
                Codec.FLOAT.optionalFieldOf("fire_damage", 2.0f).forGetter(Tells::fireDamage))
                .apply(i, Tells::new));
    }

    /** The Osgood boxes: how near each other they work, how near a commander must stand for a treaty, the bang. */
    public record Boxes(double pairRadius, double commanderRadius, float explosion) {
        static final Codec<Boxes> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("pair_radius", 6.0).forGetter(Boxes::pairRadius),
                Codec.DOUBLE.optionalFieldOf("commander_radius", 16.0).forGetter(Boxes::commanderRadius),
                Codec.floatRange(0, 64).optionalFieldOf("explosion", 9.0f).forGetter(Boxes::explosion))
                .apply(i, Boxes::new));
    }

    /** The Skarasen: how far it follows the signal, how long a signal lasts, what share of a projectile hurts it. */
    public record Beast(double signalRadius, int signalTicks, float projectileShare, int calmTicks,
            int milkCooldown) {
        static final Codec<Beast> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("signal_radius", 96.0).forGetter(Beast::signalRadius),
                Codec.INT.optionalFieldOf("signal_ticks", 1200).forGetter(Beast::signalTicks),
                Codec.FLOAT.optionalFieldOf("projectile_share", 0.15f).forGetter(Beast::projectileShare),
                Codec.INT.optionalFieldOf("calm_ticks", 2400).forGetter(Beast::calmTicks),
                Codec.INT.optionalFieldOf("milk_cooldown", 600).forGetter(Beast::milkCooldown))
                .apply(i, Beast::new));
    }

    private static <T> T empty(Codec<T> codec) {
        return codec.parse(JsonOps.INSTANCE, new com.google.gson.JsonObject()).getOrThrow();
    }

    public static final Codec<ZygonRules> CODEC = RecordCodecBuilder.create(i -> i.group(
            Venom.CODEC.optionalFieldOf("venom", empty(Venom.CODEC)).forGetter(ZygonRules::venom),
            Print.CODEC.optionalFieldOf("print", empty(Print.CODEC)).forGetter(ZygonRules::print),
            Infiltration.CODEC.optionalFieldOf("infiltration", empty(Infiltration.CODEC))
                    .forGetter(ZygonRules::infiltration),
            Tells.CODEC.optionalFieldOf("tells", empty(Tells.CODEC)).forGetter(ZygonRules::tells),
            Boxes.CODEC.optionalFieldOf("osgood_boxes", empty(Boxes.CODEC)).forGetter(ZygonRules::boxes),
            Beast.CODEC.optionalFieldOf("skarasen", empty(Beast.CODEC)).forGetter(ZygonRules::skarasen),
            MerchantOffer.CODEC.listOf().optionalFieldOf("treaty_offers", List.of()).forGetter(ZygonRules::offers))
            .apply(i, ZygonRules::new));

    private static final ZygonRules DEFAULT = empty(CODEC);
    private static final ResourceLocation ID = TardisRB.id("default");

    static final CodecJsonLoader<ZygonRules> LOADER = new CodecJsonLoader<>("tardis/zygon/rules", CODEC);

    /** The rules in force ({@code tardis_rb:default}). */
    public static ZygonRules get() {
        return LOADER.entries().getOrDefault(ID, DEFAULT);
    }
}
