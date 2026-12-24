package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * The Silurians' numbers, {@code data/tardis_rb/tardis/silurian/settings/main.json}. Every group and field has a
 * default, so a pack can override just one.
 */
public record SilurianSettings(Heat heat, Noise noise, Venom venom, Eye eye, Ray ray, Snare snare, Trust trust) {

    /**
     * Body heat in degrees C. {@code torpid}/{@code rouse}: folds up under the first, gets up over the second;
     * {@code full}: at its fastest from here up. {@code rate}: share of the gap to the surroundings closed each second.
     * {@code perLight}: degrees per level of block light; {@code sun}: under the open sky by day; {@code ground}: the
     * temperature under the ground; {@code water}, {@code snow}: change while in them; {@code snowball}: one hit.
     */
    public record Heat(float torpid, float rouse, float full, float rate, float perLight, float sun, float ground,
            float water, float snow, float snowball, float slowest, float fastest) {
        static final Heat DEFAULT = new Heat(4, 9, 28, 0.08F, 1.2F, 6, 16, -10, -30, 5, 0.55F, 1.25F);
        static final Codec<Heat> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("torpid", DEFAULT.torpid).forGetter(Heat::torpid),
                Codec.FLOAT.optionalFieldOf("rouse", DEFAULT.rouse).forGetter(Heat::rouse),
                Codec.FLOAT.optionalFieldOf("full", DEFAULT.full).forGetter(Heat::full),
                Codec.FLOAT.optionalFieldOf("rate", DEFAULT.rate).forGetter(Heat::rate),
                Codec.FLOAT.optionalFieldOf("per_light", DEFAULT.perLight).forGetter(Heat::perLight),
                Codec.FLOAT.optionalFieldOf("sun", DEFAULT.sun).forGetter(Heat::sun),
                Codec.FLOAT.optionalFieldOf("ground", DEFAULT.ground).forGetter(Heat::ground),
                Codec.FLOAT.optionalFieldOf("water", DEFAULT.water).forGetter(Heat::water),
                Codec.FLOAT.optionalFieldOf("snow", DEFAULT.snow).forGetter(Heat::snow),
                Codec.FLOAT.optionalFieldOf("snowball", DEFAULT.snowball).forGetter(Heat::snowball),
                Codec.FLOAT.optionalFieldOf("slowest", DEFAULT.slowest).forGetter(Heat::slowest),
                Codec.FLOAT.optionalFieldOf("fastest", DEFAULT.fastest).forGetter(Heat::fastest)
        ).apply(i, Heat::new));
    }

    /**
     * What a shelter hears. {@code weights}: how loud each game event is; {@code radius}: how far it hears (loudness
     * falls to nothing at that distance); {@code halfLife}: ticks for the noise it remembers to halve; {@code stir} and
     * {@code wake}: the two lines; {@code sleepDays}: how long it is deaf after an elder calls the sleep;
     * {@code maxOut}: the most Silurians a shelter has out of their pods.
     */
    public record Noise(Map<ResourceLocation, Float> weights, int radius, int halfLife, float stir, float wake,
            float sleepDays, int maxOut) {
        static final Noise DEFAULT = new Noise(Map.of(ResourceLocation.withDefaultNamespace("block_destroy"), 1F,
                ResourceLocation.withDefaultNamespace("explode"), 40F), 48, 6000, 40, 100, 7, 14);
        static final Codec<Noise> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.FLOAT).optionalFieldOf("weights", DEFAULT.weights)
                        .forGetter(Noise::weights),
                Codec.INT.optionalFieldOf("radius", DEFAULT.radius).forGetter(Noise::radius),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("half_life", DEFAULT.halfLife)
                        .forGetter(Noise::halfLife),
                Codec.FLOAT.optionalFieldOf("stir", DEFAULT.stir).forGetter(Noise::stir),
                Codec.FLOAT.optionalFieldOf("wake", DEFAULT.wake).forGetter(Noise::wake),
                Codec.FLOAT.optionalFieldOf("sleep_days", DEFAULT.sleepDays).forGetter(Noise::sleepDays),
                Codec.INT.optionalFieldOf("max_out", DEFAULT.maxOut).forGetter(Noise::maxOut)
        ).apply(i, Noise::new));
    }

    /**
     * {@code duration}: ticks from the sting to the end, in three equal stages; {@code interval} and {@code damage}:
     * hurt in the second stage (double in the third). {@code floor}: the venom alone never takes health under this.
     * {@code bloodHot}/{@code bloodCold}: where Silurian blood starts to help and to hinder.
     */
    public record Venom(int duration, int interval, float damage, float floor, float bloodHot, float bloodCold) {
        static final Venom DEFAULT = new Venom(3600, 60, 1, 1, 24, 8);
        static final Codec<Venom> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(3, Integer.MAX_VALUE).optionalFieldOf("duration", DEFAULT.duration)
                        .forGetter(Venom::duration),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("interval", DEFAULT.interval)
                        .forGetter(Venom::interval),
                Codec.FLOAT.optionalFieldOf("damage", DEFAULT.damage).forGetter(Venom::damage),
                Codec.FLOAT.optionalFieldOf("floor", DEFAULT.floor).forGetter(Venom::floor),
                Codec.FLOAT.optionalFieldOf("blood_hot", DEFAULT.bloodHot).forGetter(Venom::bloodHot),
                Codec.FLOAT.optionalFieldOf("blood_cold", DEFAULT.bloodCold).forGetter(Venom::bloodCold)
        ).apply(i, Venom::new));
    }

    /**
     * The third eye. {@code range}; {@code angle}: how near the middle of your view it must be (cosine) to hold you;
     * {@code gaze}: ticks of looking before you are held; {@code cooldown}; {@code revive}: ticks to rouse a torpid one.
     */
    public record Eye(double range, double angle, int gaze, int cooldown, int revive) {
        static final Eye DEFAULT = new Eye(12, 0.94, 30, 120, 60);
        static final Codec<Eye> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Eye::range),
                Codec.DOUBLE.optionalFieldOf("angle", DEFAULT.angle).forGetter(Eye::angle),
                Codec.INT.optionalFieldOf("gaze", DEFAULT.gaze).forGetter(Eye::gaze),
                Codec.INT.optionalFieldOf("cooldown", DEFAULT.cooldown).forGetter(Eye::cooldown),
                Codec.INT.optionalFieldOf("revive", DEFAULT.revive).forGetter(Eye::revive)
        ).apply(i, Eye::new));
    }

    /**
     * Heat rays. {@code aim}: ticks a warrior aims (it stops following you {@code lock} ticks before it fires);
     * {@code shots}: a full charge in a player's hand; {@code warm}: refills over this many degrees, one shot every
     * {@code refill} ticks, faster the hotter it is.
     */
    public record Ray(double range, float damage, int burn, int aim, int lock, int cooldown, int shots, float warm,
            int refill) {
        static final Ray DEFAULT = new Ray(20, 6, 3, 28, 7, 70, 16, 18, 80);
        static final Codec<Ray> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Ray::range),
                Codec.FLOAT.optionalFieldOf("damage", DEFAULT.damage).forGetter(Ray::damage),
                Codec.INT.optionalFieldOf("burn", DEFAULT.burn).forGetter(Ray::burn),
                Codec.INT.optionalFieldOf("aim", DEFAULT.aim).forGetter(Ray::aim),
                Codec.INT.optionalFieldOf("lock", DEFAULT.lock).forGetter(Ray::lock),
                Codec.INT.optionalFieldOf("cooldown", DEFAULT.cooldown).forGetter(Ray::cooldown),
                Codec.intRange(1, 10000).optionalFieldOf("shots", DEFAULT.shots).forGetter(Ray::shots),
                Codec.FLOAT.optionalFieldOf("warm", DEFAULT.warm).forGetter(Ray::warm),
                Codec.intRange(1, 100000).optionalFieldOf("refill", DEFAULT.refill).forGetter(Ray::refill)
        ).apply(i, Ray::new));
    }

    /**
     * The ground taking people. {@code interval}: ticks between tries while a shelter is awake; {@code chance} of each;
     * {@code depth}: at least this far over the core; {@code time}: ticks to get out; {@code hits}: blows that break it;
     * {@code respite}: ticks before the same player is tried again.
     */
    public record Snare(int interval, float chance, int depth, int time, int hits, int respite) {
        static final Snare DEFAULT = new Snare(200, 0.35F, 14, 90, 6, 3600);
        static final Codec<Snare> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 1000000).optionalFieldOf("interval", DEFAULT.interval).forGetter(Snare::interval),
                Codec.FLOAT.optionalFieldOf("chance", DEFAULT.chance).forGetter(Snare::chance),
                Codec.INT.optionalFieldOf("depth", DEFAULT.depth).forGetter(Snare::depth),
                Codec.INT.optionalFieldOf("time", DEFAULT.time).forGetter(Snare::time),
                Codec.INT.optionalFieldOf("hits", DEFAULT.hits).forGetter(Snare::hits),
                Codec.INT.optionalFieldOf("respite", DEFAULT.respite).forGetter(Snare::respite)
        ).apply(i, Snare::new));
    }

    /**
     * What a shelter thinks of a player, -100 to 100. {@code hit}, {@code kill}, {@code prisoner} (brought home),
     * {@code rude} (forcing a pod): changes; {@code gifts}: what an item is worth; {@code giftsPerDay}: the most that
     * gifts can add in a day; {@code healPerDay}: how fast a grudge fades. {@code safe}: not attacked from here up;
     * {@code sleep}, {@code trade}, {@code treaty}, {@code swear}: what each needs; {@code guards}: sworn guards a player can have;
     * {@code grudge}: ticks after hurting one in which a parley or a mask fools nobody.
     */
    public record Trust(int hit, int kill, int prisoner, int rude, Map<ResourceLocation, Integer> gifts,
            int giftsPerDay, int healPerDay, int safe, int sleep, int trade, int treaty, int swear, int guards, int grudge) {
        static final Trust DEFAULT = new Trust(-4, -25, 30, -10, Map.of(), 25, 4, 25, 0, 10, 40, 70, 2, 1200);
        static final Codec<Trust> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("hit", DEFAULT.hit).forGetter(Trust::hit),
                Codec.INT.optionalFieldOf("kill", DEFAULT.kill).forGetter(Trust::kill),
                Codec.INT.optionalFieldOf("prisoner", DEFAULT.prisoner).forGetter(Trust::prisoner),
                Codec.INT.optionalFieldOf("rude", DEFAULT.rude).forGetter(Trust::rude),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("gifts", DEFAULT.gifts)
                        .forGetter(Trust::gifts),
                Codec.INT.optionalFieldOf("gifts_per_day", DEFAULT.giftsPerDay).forGetter(Trust::giftsPerDay),
                Codec.INT.optionalFieldOf("heal_per_day", DEFAULT.healPerDay).forGetter(Trust::healPerDay),
                Codec.INT.optionalFieldOf("safe", DEFAULT.safe).forGetter(Trust::safe),
                Codec.INT.optionalFieldOf("sleep", DEFAULT.sleep).forGetter(Trust::sleep),
                Codec.INT.optionalFieldOf("trade", DEFAULT.trade).forGetter(Trust::trade),
                Codec.INT.optionalFieldOf("treaty", DEFAULT.treaty).forGetter(Trust::treaty),
                Codec.INT.optionalFieldOf("swear", DEFAULT.swear).forGetter(Trust::swear),
                Codec.INT.optionalFieldOf("guards", DEFAULT.guards).forGetter(Trust::guards),
                Codec.INT.optionalFieldOf("grudge", DEFAULT.grudge).forGetter(Trust::grudge)
        ).apply(i, Trust::new));
    }

    public static final SilurianSettings DEFAULT = new SilurianSettings(Heat.DEFAULT, Noise.DEFAULT, Venom.DEFAULT,
            Eye.DEFAULT, Ray.DEFAULT, Snare.DEFAULT, Trust.DEFAULT);

    public static final Codec<SilurianSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Heat.CODEC.optionalFieldOf("heat", Heat.DEFAULT).forGetter(SilurianSettings::heat),
            Noise.CODEC.optionalFieldOf("noise", Noise.DEFAULT).forGetter(SilurianSettings::noise),
            Venom.CODEC.optionalFieldOf("venom", Venom.DEFAULT).forGetter(SilurianSettings::venom),
            Eye.CODEC.optionalFieldOf("eye", Eye.DEFAULT).forGetter(SilurianSettings::eye),
            Ray.CODEC.optionalFieldOf("ray", Ray.DEFAULT).forGetter(SilurianSettings::ray),
            Snare.CODEC.optionalFieldOf("snare", Snare.DEFAULT).forGetter(SilurianSettings::snare),
            Trust.CODEC.optionalFieldOf("trust", Trust.DEFAULT).forGetter(SilurianSettings::trust)
    ).apply(i, SilurianSettings::new));
}
