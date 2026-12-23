package com.porcupinestudios.tardisrb.creature.sontaran;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;

/**
 * Every number of the Sontarans that isn't a rank's: {@code data/<ns>/tardis/sontaran/settings.json}, merged over all
 * namespaces, so a pack changes one number by shipping only that key.
 */
public record SontaranSettings(Vent vent, Helmet helmet, Squad squad, Honour honour, Duel duel, Blaster blaster, Grenade grenade,
        Baton baton, Sphere sphere, Vat vat, Suit suit, double emitterRadius, Map<String, Integer> barks) {

    /**
     * The probic vent. A blow counts when it comes from within {@code arc} degrees of straight behind and lands between
     * {@code low} and {@code high} (shares of the body's height). {@code front} multiplies every other blow.
     */
    public record Vent(float arc, float low, float high, float damage, float front, int stunTicks, int guardTicks) {
        static final Codec<Vent> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("arc").forGetter(Vent::arc), Codec.FLOAT.fieldOf("low").forGetter(Vent::low),
                Codec.FLOAT.fieldOf("high").forGetter(Vent::high), Codec.FLOAT.fieldOf("damage").forGetter(Vent::damage),
                Codec.FLOAT.fieldOf("front").forGetter(Vent::front),
                Codec.INT.fieldOf("stun_ticks").forGetter(Vent::stunTicks),
                Codec.INT.fieldOf("guard_ticks").forGetter(Vent::guardTicks)).apply(i, Vent::new));
    }

    /**
     * When faces are seen.
     *
     * @param after ticks a fight lasts before helmets go on
     * @param off ticks after a fight, or after its last wound, that one comes off
     * @param knocked ticks a blow to the vent leaves it off
     * @param bare the share of soldiers who fight bareheaded, as officers do
     */
    public record Helmet(int after, int off, int knocked, float bare) {
        static final Codec<Helmet> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("after").forGetter(Helmet::after), Codec.INT.fieldOf("off").forGetter(Helmet::off),
                Codec.INT.fieldOf("knocked").forGetter(Helmet::knocked),
                Codec.floatRange(0, 1).fieldOf("bare").forGetter(Helmet::bare)).apply(i, Helmet::new));
    }

    /** How squads think. Distances in blocks, times in ticks. */
    public record Squad(int thinkTicks, double range, double encircle, double ringRadius, double lineDistance,
            int coverTicks, float lastStand, int disarrayTicks, double cryRange, int cryTicks, int cryCooldown,
            int restTicks, float restHeal, int tendTicks, float tendHeal) {
        static final Codec<Squad> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 200).fieldOf("think_ticks").forGetter(Squad::thinkTicks),
                Codec.DOUBLE.fieldOf("range").forGetter(Squad::range),
                Codec.DOUBLE.fieldOf("encircle").forGetter(Squad::encircle),
                Codec.DOUBLE.fieldOf("ring_radius").forGetter(Squad::ringRadius),
                Codec.DOUBLE.fieldOf("line_distance").forGetter(Squad::lineDistance),
                Codec.INT.fieldOf("cover_ticks").forGetter(Squad::coverTicks),
                Codec.FLOAT.fieldOf("last_stand").forGetter(Squad::lastStand),
                Codec.INT.fieldOf("disarray_ticks").forGetter(Squad::disarrayTicks),
                Codec.DOUBLE.fieldOf("cry_range").forGetter(Squad::cryRange),
                Codec.INT.fieldOf("cry_ticks").forGetter(Squad::cryTicks),
                Codec.INT.fieldOf("cry_cooldown").forGetter(Squad::cryCooldown),
                Codec.INT.fieldOf("rest_ticks").forGetter(Squad::restTicks),
                Codec.FLOAT.fieldOf("rest_heal").forGetter(Squad::restHeal),
                Codec.INT.fieldOf("tend_ticks").forGetter(Squad::tendTicks),
                Codec.FLOAT.fieldOf("tend_heal").forGetter(Squad::tendHeal)).apply(i, Squad::new));
    }

    /** What the Empire thinks of a player, and what changes it. */
    public record Honour(int least, int most, int respectedAt, int ventBlow, int helpless, int duelWon, int duelLost,
            int duelBroken) {
        static final Codec<Honour> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("least").forGetter(Honour::least), Codec.INT.fieldOf("most").forGetter(Honour::most),
                Codec.INT.fieldOf("respected_at").forGetter(Honour::respectedAt),
                Codec.INT.fieldOf("vent_blow").forGetter(Honour::ventBlow),
                Codec.INT.fieldOf("helpless").forGetter(Honour::helpless),
                Codec.INT.fieldOf("duel_won").forGetter(Honour::duelWon),
                Codec.INT.fieldOf("duel_lost").forGetter(Honour::duelLost),
                Codec.INT.fieldOf("duel_broken").forGetter(Honour::duelBroken)).apply(i, Honour::new));
    }

    public record Duel(int authority, double ring, double leave, float yield, int withdrawTicks, int rageTicks) {
        static final Codec<Duel> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("authority").forGetter(Duel::authority),
                Codec.DOUBLE.fieldOf("ring").forGetter(Duel::ring), Codec.DOUBLE.fieldOf("leave").forGetter(Duel::leave),
                Codec.FLOAT.fieldOf("yield").forGetter(Duel::yield),
                Codec.INT.fieldOf("withdraw_ticks").forGetter(Duel::withdrawTicks),
                Codec.INT.fieldOf("rage_ticks").forGetter(Duel::rageTicks)).apply(i, Duel::new));
    }

    /** The blaster, in a soldier's hands and a player's. {@code spread} is a soldier's; a player shoots straight. */
    public record Blaster(float damage, float speed, float spread, int life, int cooldown, int burst, int pause,
            int charge, double range) {
        static final Codec<Blaster> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("damage").forGetter(Blaster::damage),
                Codec.floatRange(0.1f, 3.9f).fieldOf("speed").forGetter(Blaster::speed),
                Codec.FLOAT.fieldOf("spread").forGetter(Blaster::spread), Codec.INT.fieldOf("life").forGetter(Blaster::life),
                Codec.INT.fieldOf("cooldown").forGetter(Blaster::cooldown),
                Codec.INT.fieldOf("burst").forGetter(Blaster::burst), Codec.INT.fieldOf("pause").forGetter(Blaster::pause),
                Codec.INT.fieldOf("charge").forGetter(Blaster::charge),
                Codec.DOUBLE.fieldOf("range").forGetter(Blaster::range)).apply(i, Blaster::new));
    }

    public record Grenade(int fuse, float power, boolean breaksBlocks, int cooldown, double least, double most) {
        static final Codec<Grenade> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("fuse").forGetter(Grenade::fuse), Codec.FLOAT.fieldOf("power").forGetter(Grenade::power),
                Codec.BOOL.fieldOf("breaks_blocks").forGetter(Grenade::breaksBlocks),
                Codec.INT.fieldOf("cooldown").forGetter(Grenade::cooldown),
                Codec.DOUBLE.fieldOf("least_range").forGetter(Grenade::least),
                Codec.DOUBLE.fieldOf("most_range").forGetter(Grenade::most)).apply(i, Grenade::new));
    }

    /** The swagger stick: a hit weakens, and numbs the hand so what it holds can't be used for a moment. */
    public record Baton(int weakenTicks, int numbTicks, double commandRange) {
        static final Codec<Baton> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("weaken_ticks").forGetter(Baton::weakenTicks),
                Codec.INT.fieldOf("numb_ticks").forGetter(Baton::numbTicks),
                Codec.DOUBLE.fieldOf("command_range").forGetter(Baton::commandRange)).apply(i, Baton::new));
    }

    /** The scout sphere. {@code reportTicks} is for one dropped outside a campaign. */
    public record Sphere(float health, double fallSpeed, float impact, int openTicks, int reportTicks, double barRange) {
        static final Codec<Sphere> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("health").forGetter(Sphere::health),
                Codec.DOUBLE.fieldOf("fall_speed").forGetter(Sphere::fallSpeed),
                Codec.FLOAT.fieldOf("impact").forGetter(Sphere::impact),
                Codec.INT.fieldOf("open_ticks").forGetter(Sphere::openTicks),
                Codec.INT.fieldOf("report_ticks").forGetter(Sphere::reportTicks),
                Codec.DOUBLE.fieldOf("bar_range").forGetter(Sphere::barRange)).apply(i, Sphere::new));
    }

    /** Clone vats. {@code empireTicks} is how long the Empire's own take over a soldier. */
    public record Vat(int mostPaste, int mostCells, int mostLoyal, int empireTicks) {
        static final Codec<Vat> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("most_paste").forGetter(Vat::mostPaste),
                Codec.INT.fieldOf("most_cells").forGetter(Vat::mostCells),
                Codec.INT.fieldOf("most_loyal").forGetter(Vat::mostLoyal),
                Codec.INT.fieldOf("empire_ticks").forGetter(Vat::empireTicks)).apply(i, Vat::new));
    }

    /** Their armour on a player: what blows from the front and to the vent are multiplied by, how near it fools them. */
    public record Suit(float front, float vent, int slowTicks, double notice) {
        static final Codec<Suit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.fieldOf("front").forGetter(Suit::front), Codec.FLOAT.fieldOf("vent").forGetter(Suit::vent),
                Codec.INT.fieldOf("slow_ticks").forGetter(Suit::slowTicks),
                Codec.DOUBLE.fieldOf("notice").forGetter(Suit::notice)).apply(i, Suit::new));
    }

    public static final Codec<SontaranSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Vent.CODEC.fieldOf("vent").forGetter(SontaranSettings::vent),
            Helmet.CODEC.fieldOf("helmet").forGetter(SontaranSettings::helmet),
            Squad.CODEC.fieldOf("squad").forGetter(SontaranSettings::squad),
            Honour.CODEC.fieldOf("honour").forGetter(SontaranSettings::honour),
            Duel.CODEC.fieldOf("duel").forGetter(SontaranSettings::duel),
            Blaster.CODEC.fieldOf("blaster").forGetter(SontaranSettings::blaster),
            Grenade.CODEC.fieldOf("grenade").forGetter(SontaranSettings::grenade),
            Baton.CODEC.fieldOf("baton").forGetter(SontaranSettings::baton),
            Sphere.CODEC.fieldOf("sphere").forGetter(SontaranSettings::sphere),
            Vat.CODEC.fieldOf("vat").forGetter(SontaranSettings::vat),
            Suit.CODEC.fieldOf("suit").forGetter(SontaranSettings::suit),
            Codec.DOUBLE.fieldOf("emitter_radius").forGetter(SontaranSettings::emitterRadius),
            Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("barks").forGetter(SontaranSettings::barks)
    ).apply(i, SontaranSettings::new));
}
