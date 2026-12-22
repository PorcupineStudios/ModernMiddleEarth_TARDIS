package com.porcupinestudios.tardisrb.creature.vashta;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The numbers of the Vashta Nerada, from {@code data/<ns>/tardis/vashta/*.json} (the file {@code tardis_rb:settings},
 * or the last one a pack adds). Reloads with {@code /reload}. The defaults here only fill in keys a pack leaves out.
 */
public record VashtaTuning(Light light, Swarm swarm, Latch latch, Suit suit, Hive hive, Treaty treaty, Gear gear) {
    /**
     * What light means to them.
     *
     * @param shade the brightest light level (0-15) that still counts as shadow: they can be there
     * @param burn the light level from which light eats them away
     * @param held share of a held light's level that counts at the holder, falling by one a block
     */
    public record Light(int shade, int burn, double held) {
        static final Light DEFAULT = new Light(4, 8, 0.5);
        static final Codec<Light> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 15).optionalFieldOf("shade", DEFAULT.shade).forGetter(Light::shade),
                Codec.intRange(0, 16).optionalFieldOf("burn", DEFAULT.burn).forGetter(Light::burn),
                Codec.doubleRange(0, 2).optionalFieldOf("held", DEFAULT.held).forGetter(Light::held))
                .apply(i, Light::new));
    }

    /**
     * A swarm. Its mass is its health, its reach and its hunger.
     *
     * @param mass a new swarm's mass
     * @param maxMass the most one swarm holds
     * @param splitMass from this mass it splits in two
     * @param reach blocks of radius per square root of mass
     * @param burnRate mass lost a second, per light level over {@code light.shade}, once it burns
     * @param starveRate mass lost a second when it hasn't fed
     * @param bite damage of one bite, before mass ({@code bite + bite_per_mass * mass})
     * @param bitePerMass more damage a point of mass
     * @param biteTicks ticks between bites
     * @param feedGain mass gained per point of a victim's full health
     * @param meatGain mass gained per item of meat
     * @param fullTicks ticks it stays full after an item of meat (it hunts nothing while full)
     * @param sense blocks it senses flesh from
     * @param snuffMass from this mass it puts lights out
     * @param snuffTicks ticks between lights
     * @param gloom light levels a point of mass dims its own reach by, so a big one feeds where a small one can't
     */
    public record Swarm(float mass, float maxMass, float splitMass, float reach, float burnRate, float starveRate,
            float bite, float bitePerMass, int biteTicks, float feedGain, float meatGain, int fullTicks, double sense,
            float snuffMass, int snuffTicks, float gloom) {
        static final Swarm DEFAULT = new Swarm(6, 40, 24, 0.55F, 0.35F, 0.004F, 2, 0.25F, 8, 0.12F, 0.4F, 160, 24, 14, 120, 0.12F);
        static final Codec<Swarm> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("mass", DEFAULT.mass).forGetter(Swarm::mass),
                Codec.FLOAT.optionalFieldOf("max_mass", DEFAULT.maxMass).forGetter(Swarm::maxMass),
                Codec.FLOAT.optionalFieldOf("split_mass", DEFAULT.splitMass).forGetter(Swarm::splitMass),
                Codec.FLOAT.optionalFieldOf("reach", DEFAULT.reach).forGetter(Swarm::reach),
                Codec.FLOAT.optionalFieldOf("burn_rate", DEFAULT.burnRate).forGetter(Swarm::burnRate),
                Codec.FLOAT.optionalFieldOf("starve_rate", DEFAULT.starveRate).forGetter(Swarm::starveRate),
                Codec.FLOAT.optionalFieldOf("bite", DEFAULT.bite).forGetter(Swarm::bite),
                Codec.FLOAT.optionalFieldOf("bite_per_mass", DEFAULT.bitePerMass).forGetter(Swarm::bitePerMass),
                Codec.intRange(1, 200).optionalFieldOf("bite_ticks", DEFAULT.biteTicks).forGetter(Swarm::biteTicks),
                Codec.FLOAT.optionalFieldOf("feed_gain", DEFAULT.feedGain).forGetter(Swarm::feedGain),
                Codec.FLOAT.optionalFieldOf("meat_gain", DEFAULT.meatGain).forGetter(Swarm::meatGain),
                Codec.intRange(0, 72_000).optionalFieldOf("full_ticks", DEFAULT.fullTicks).forGetter(Swarm::fullTicks),
                Codec.doubleRange(1, 64).optionalFieldOf("sense", DEFAULT.sense).forGetter(Swarm::sense),
                Codec.FLOAT.optionalFieldOf("snuff_mass", DEFAULT.snuffMass).forGetter(Swarm::snuffMass),
                Codec.intRange(1, 72_000).optionalFieldOf("snuff_ticks", DEFAULT.snuffTicks).forGetter(Swarm::snuffTicks),
                Codec.FLOAT.optionalFieldOf("gloom", DEFAULT.gloom).forGetter(Swarm::gloom))
                .apply(i, Swarm::new));
    }

    /**
     * The extra shadow on a player.
     *
     * @param contact ticks in a swarm's reach before part of it comes along
     * @param mass the mass that comes along
     * @param patience ticks in the dark, in all, before it feeds
     * @param meatPatience ticks of patience an item of meat thrown to it gives back
     * @param starveLight light level that starves it
     * @param starve ticks of that light, in all, until it lets go
     * @param bite damage of each bite once it feeds
     * @param biteTicks ticks between those bites
     * @param suitPatience how much slower patience runs in a whole expedition suit
     * @param suitWear suit durability a bite costs instead of health, while the suit is whole
     */
    public record Latch(int contact, float mass, int patience, int meatPatience, int starveLight, int starve,
            float bite, int biteTicks, double suitPatience, int suitWear) {
        static final Latch DEFAULT = new Latch(30, 4, 700, 160, 11, 1200, 4, 10, 4, 6);
        static final Codec<Latch> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 72_000).optionalFieldOf("contact", DEFAULT.contact).forGetter(Latch::contact),
                Codec.FLOAT.optionalFieldOf("mass", DEFAULT.mass).forGetter(Latch::mass),
                Codec.intRange(1, 720_000).optionalFieldOf("patience", DEFAULT.patience).forGetter(Latch::patience),
                Codec.INT.optionalFieldOf("meat_patience", DEFAULT.meatPatience).forGetter(Latch::meatPatience),
                Codec.intRange(0, 15).optionalFieldOf("starve_light", DEFAULT.starveLight).forGetter(Latch::starveLight),
                Codec.intRange(1, 720_000).optionalFieldOf("starve", DEFAULT.starve).forGetter(Latch::starve),
                Codec.FLOAT.optionalFieldOf("bite", DEFAULT.bite).forGetter(Latch::bite),
                Codec.intRange(1, 200).optionalFieldOf("bite_ticks", DEFAULT.biteTicks).forGetter(Latch::biteTicks),
                Codec.doubleRange(1, 1000).optionalFieldOf("suit_patience", DEFAULT.suitPatience)
                        .forGetter(Latch::suitPatience),
                Codec.intRange(0, 10_000).optionalFieldOf("suit_wear", DEFAULT.suitWear).forGetter(Latch::suitWear))
                .apply(i, Latch::new));
    }

    /**
     * The walking suit.
     *
     * @param enabled whether the armoured dead get up
     * @param health its health
     * @param reach blocks from the suit the shadow at its feet feeds in
     * @param speakTicks about how often it speaks
     * @param fadeTicks ticks until the last words have worn away and the swarm speaks for itself
     * @param echoChat whether it repeats what a player really said last in public chat (kept only in memory)
     */
    public record Suit(boolean enabled, double health, double reach, int speakTicks, int fadeTicks, boolean echoChat) {
        static final Suit DEFAULT = new Suit(true, 40, 1.8, 160, 6000, true);
        static final Codec<Suit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Suit::enabled),
                Codec.doubleRange(1, 1024).optionalFieldOf("health", DEFAULT.health).forGetter(Suit::health),
                Codec.doubleRange(0, 16).optionalFieldOf("reach", DEFAULT.reach).forGetter(Suit::reach),
                Codec.intRange(1, 72_000).optionalFieldOf("speak_ticks", DEFAULT.speakTicks).forGetter(Suit::speakTicks),
                Codec.intRange(1, 720_000).optionalFieldOf("fade_ticks", DEFAULT.fadeTicks).forGetter(Suit::fadeTicks),
                Codec.BOOL.optionalFieldOf("echo_chat", DEFAULT.echoChat).forGetter(Suit::echoChat))
                .apply(i, Suit::new));
    }

    /**
     * Where they live and how many come out.
     *
     * @param cell blocks: each square of this size may hold one hive
     * @param chance share of squares that do, where the centre is in the right kind of forest
     * @param radius how far a hive's ground reaches from its centre
     * @param shelves bookshelves in the dark that make a library a hive (0: never)
     * @param shelfRange blocks round a player that count
     * @param every ticks between a hive sending out a swarm near a player
     * @param most swarms near a player at once
     * @param near the closest they come out, in blocks
     * @param far the farthest
     * @param angerFade anger (0-100) lost a day
     * @param angerPerLog anger per log felled on a hive's ground
     */
    public record Hive(int cell, double chance, int radius, int shelves, int shelfRange, int every, int most, int near,
            int far, double angerFade, double angerPerLog) {
        static final Hive DEFAULT = new Hive(192, 0.6, 72, 40, 8, 300, 4, 12, 28, 20, 0.5);
        static final Codec<Hive> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(16, 4096).optionalFieldOf("cell", DEFAULT.cell).forGetter(Hive::cell),
                Codec.doubleRange(0, 1).optionalFieldOf("chance", DEFAULT.chance).forGetter(Hive::chance),
                Codec.intRange(1, 2048).optionalFieldOf("radius", DEFAULT.radius).forGetter(Hive::radius),
                Codec.intRange(0, 4096).optionalFieldOf("shelves", DEFAULT.shelves).forGetter(Hive::shelves),
                Codec.intRange(1, 12).optionalFieldOf("shelf_range", DEFAULT.shelfRange).forGetter(Hive::shelfRange),
                Codec.intRange(20, 72_000).optionalFieldOf("every", DEFAULT.every).forGetter(Hive::every),
                Codec.intRange(0, 64).optionalFieldOf("most", DEFAULT.most).forGetter(Hive::most),
                Codec.intRange(1, 64).optionalFieldOf("near", DEFAULT.near).forGetter(Hive::near),
                Codec.intRange(2, 96).optionalFieldOf("far", DEFAULT.far).forGetter(Hive::far),
                Codec.DOUBLE.optionalFieldOf("anger_fade", DEFAULT.angerFade).forGetter(Hive::angerFade),
                Codec.DOUBLE.optionalFieldOf("anger_per_log", DEFAULT.angerPerLog).forGetter(Hive::angerPerLog))
                .apply(i, Hive::new));
    }

    /**
     * Talking to a hive.
     *
     * @param passage ticks of safe passage it grants
     * @param feared mass a player must have burned before the hive gives way to a threat
     * @param offering items of meat an offering takes
     * @param offeringCalm anger an offering takes away
     * @param offeringPassage ticks of safe passage a calm hive gives for an offering
     * @param pledgeAnger the most anger at which it still accepts a pledge
     * @param logs logs a pledged player may fell a day before the pledge is broken
     * @param company blocks round the speaker whose players share the safe passage
     */
    public record Treaty(int passage, float feared, int offering, double offeringCalm, int offeringPassage,
            double pledgeAnger, int logs, double company) {
        static final Treaty DEFAULT = new Treaty(24_000, 60, 16, 30, 12_000, 10, 4, 24);
        static final Codec<Treaty> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 10_000_000).optionalFieldOf("passage", DEFAULT.passage).forGetter(Treaty::passage),
                Codec.FLOAT.optionalFieldOf("feared", DEFAULT.feared).forGetter(Treaty::feared),
                Codec.intRange(1, 2304).optionalFieldOf("offering", DEFAULT.offering).forGetter(Treaty::offering),
                Codec.DOUBLE.optionalFieldOf("offering_calm", DEFAULT.offeringCalm).forGetter(Treaty::offeringCalm),
                Codec.intRange(0, 10_000_000).optionalFieldOf("offering_passage", DEFAULT.offeringPassage)
                        .forGetter(Treaty::offeringPassage),
                Codec.DOUBLE.optionalFieldOf("pledge_anger", DEFAULT.pledgeAnger).forGetter(Treaty::pledgeAnger),
                Codec.intRange(0, 100_000).optionalFieldOf("logs", DEFAULT.logs).forGetter(Treaty::logs),
                Codec.doubleRange(0, 256).optionalFieldOf("company", DEFAULT.company).forGetter(Treaty::company))
                .apply(i, Treaty::new));
    }

    /**
     * The gear.
     *
     * @param torchRange blocks the photon torch's beam reaches
     * @param torchCone cosine of the beam's half angle
     * @param torchBurn mass it burns off a second
     * @param torchCharge ticks of daylight that give back one point of charge
     * @param counterRange blocks the shadow counter hears a swarm from
     * @param jarMass the most mass a containment jar holds
     */
    public record Gear(double torchRange, double torchCone, float torchBurn, int torchCharge, double counterRange,
            float jarMass) {
        static final Gear DEFAULT = new Gear(18, 0.95, 5, 4, 40, 8);
        static final Codec<Gear> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 64).optionalFieldOf("torch_range", DEFAULT.torchRange).forGetter(Gear::torchRange),
                Codec.doubleRange(0, 1).optionalFieldOf("torch_cone", DEFAULT.torchCone).forGetter(Gear::torchCone),
                Codec.FLOAT.optionalFieldOf("torch_burn", DEFAULT.torchBurn).forGetter(Gear::torchBurn),
                Codec.intRange(1, 72_000).optionalFieldOf("torch_charge", DEFAULT.torchCharge)
                        .forGetter(Gear::torchCharge),
                Codec.doubleRange(1, 128).optionalFieldOf("counter_range", DEFAULT.counterRange)
                        .forGetter(Gear::counterRange),
                Codec.FLOAT.optionalFieldOf("jar_mass", DEFAULT.jarMass).forGetter(Gear::jarMass))
                .apply(i, Gear::new));
    }

    public static final VashtaTuning DEFAULT = new VashtaTuning(Light.DEFAULT, Swarm.DEFAULT, Latch.DEFAULT,
            Suit.DEFAULT, Hive.DEFAULT, Treaty.DEFAULT, Gear.DEFAULT);

    public static final Codec<VashtaTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Light.CODEC.optionalFieldOf("light", Light.DEFAULT).forGetter(VashtaTuning::light),
            Swarm.CODEC.optionalFieldOf("swarm", Swarm.DEFAULT).forGetter(VashtaTuning::swarm),
            Latch.CODEC.optionalFieldOf("latch", Latch.DEFAULT).forGetter(VashtaTuning::latch),
            Suit.CODEC.optionalFieldOf("suit", Suit.DEFAULT).forGetter(VashtaTuning::suit),
            Hive.CODEC.optionalFieldOf("hive", Hive.DEFAULT).forGetter(VashtaTuning::hive),
            Treaty.CODEC.optionalFieldOf("treaty", Treaty.DEFAULT).forGetter(VashtaTuning::treaty),
            Gear.CODEC.optionalFieldOf("gear", Gear.DEFAULT).forGetter(VashtaTuning::gear))
            .apply(i, VashtaTuning::new));

    private static final CodecJsonLoader<VashtaTuning> LOADER = new CodecJsonLoader<>("tardis/vashta", CODEC);

    /** On a client of another machine's server: that server's numbers ({@link VashtaNet.Numbers}). */
    static volatile VashtaTuning remote = DEFAULT;

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static VashtaTuning get() {
        VashtaTuning t = LOADER.entries().get(TardisRB.id("settings"));
        return t != null ? t : LOADER.entries().values().stream().reduce((a, b) -> b).orElse(remote);
    }
}
