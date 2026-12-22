package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The Weeping Angels' numbers, from {@code data/<ns>/tardis/angel/*.json} (the file {@code tardis_rb:settings}, or the
 * last one a pack adds). Reloads with {@code /reload}. A range is what a starved angel has and what a fed one has;
 * the angels between get the share their hunger leaves them.
 */
public record AngelTuning(Sight sight, Eyes eyes, Image image, Body body, Touch touch, Hunger hunger, Tricks tricks,
        Hunts hunts, Gear gear, Drawing drawing) {

    /** A value from starved to fed. */
    public record Range(double starved, double fed) {
        static final Codec<Range> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("starved").forGetter(Range::starved),
                Codec.DOUBLE.fieldOf("fed").forGetter(Range::fed)).apply(i, Range::new));

        public double at(float fed) {
            return Mth.lerp(Mth.clamp(fed, 0, 1), starved, this.fed);
        }
    }

    /**
     * What counts as being seen.
     *
     * @param range blocks a player's look holds an angel from
     * @param darkLight light level (0-15) at the angel below which nobody can see it without night vision
     * @param darkReach blocks from which it is seen even in the dark
     * @param kinRange blocks from which another angel's uncovered eyes hold it
     * @param kinAngle degrees each side of where an angel faces that its eyes cover
     */
    public record Sight(double range, int darkLight, double darkReach, double kinRange, double kinAngle) {
        static final Sight DEFAULT = new Sight(64, 2, 2.5, 12, 50);
        static final Codec<Sight> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Sight::range),
                Codec.intRange(0, 15).optionalFieldOf("dark_light", DEFAULT.darkLight).forGetter(Sight::darkLight),
                Codec.DOUBLE.optionalFieldOf("dark_reach", DEFAULT.darkReach).forGetter(Sight::darkReach),
                Codec.DOUBLE.optionalFieldOf("kin_range", DEFAULT.kinRange).forGetter(Sight::kinRange),
                Codec.DOUBLE.optionalFieldOf("kin_angle", DEFAULT.kinAngle).forGetter(Sight::kinAngle))
                .apply(i, Sight::new));
    }

    /**
     * How long a player can keep looking.
     *
     * @param enabled off: nobody ever has to blink
     * @param range blocks within which looking at an angel (or a statue of one) dries the eyes
     * @param dryTicks ticks of looking until they are dry
     * @param restTicks ticks to recover fully while no angel is in view
     * @param closedTicks ticks to recover fully with both eyes shut
     * @param winkTicks ticks to recover fully with one eye shut, still looking
     * @param blinkTicks how long a blink you couldn't hold back lasts
     * @param afterBlink how wet the eyes are after one (0-1)
     */
    public record Eyes(boolean enabled, double range, int dryTicks, int restTicks, int closedTicks, int winkTicks,
            int blinkTicks, float afterBlink) {
        static final Eyes DEFAULT = new Eyes(true, 32, 240, 80, 16, 200, 8, 0.6F);
        static final Codec<Eyes> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Eyes::enabled),
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Eyes::range),
                Codec.intRange(1, 72_000).optionalFieldOf("dry_ticks", DEFAULT.dryTicks).forGetter(Eyes::dryTicks),
                Codec.intRange(1, 72_000).optionalFieldOf("rest_ticks", DEFAULT.restTicks).forGetter(Eyes::restTicks),
                Codec.intRange(1, 72_000).optionalFieldOf("closed_ticks", DEFAULT.closedTicks)
                        .forGetter(Eyes::closedTicks),
                Codec.intRange(1, 72_000).optionalFieldOf("wink_ticks", DEFAULT.winkTicks).forGetter(Eyes::winkTicks),
                Codec.intRange(1, 200).optionalFieldOf("blink_ticks", DEFAULT.blinkTicks).forGetter(Eyes::blinkTicks),
                Codec.floatRange(0.05F, 1).optionalFieldOf("after_blink", DEFAULT.afterBlink)
                        .forGetter(Eyes::afterBlink)).apply(i, Eyes::new));
    }

    /**
     * The angel in your eye: looking an uncovered one in the eyes from close by.
     *
     * @param range blocks from its face
     * @param angle degrees off its eyes that still count as looking into them
     * @param stareTicks ticks of it until the image has taken hold
     * @param countdownTicks ticks from then until the angel climbs out (counted down from ten)
     * @param starveTicks ticks with both eyes shut that starve a full image away
     * @param born how well fed the angel that climbs out is (0-1)
     */
    public record Image(boolean enabled, double range, double angle, int stareTicks, int countdownTicks,
            int starveTicks, float born) {
        static final Image DEFAULT = new Image(true, 5, 7, 80, 1200, 240, 0.4F);
        static final Codec<Image> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Image::enabled),
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Image::range),
                Codec.DOUBLE.optionalFieldOf("angle", DEFAULT.angle).forGetter(Image::angle),
                Codec.intRange(1, 72_000).optionalFieldOf("stare_ticks", DEFAULT.stareTicks)
                        .forGetter(Image::stareTicks),
                Codec.intRange(10, 720_000).optionalFieldOf("countdown_ticks", DEFAULT.countdownTicks)
                        .forGetter(Image::countdownTicks),
                Codec.intRange(1, 72_000).optionalFieldOf("starve_ticks", DEFAULT.starveTicks)
                        .forGetter(Image::starveTicks),
                Codec.floatRange(0, 1).optionalFieldOf("born", DEFAULT.born).forGetter(Image::born))
                .apply(i, Image::new));
    }

    /**
     * The angel itself.
     *
     * @param speed movement speed attribute (0.23 is a zombie; speed grows with its square)
     * @param health most health
     * @param wake blocks within which prey wakes a still one
     * @param hunt blocks within which an awake one follows prey
     * @param sleepAfter ticks without prey until it stands still again
     * @param commit blocks from prey at which it uncovers its eyes to take it
     * @param reach blocks between bodies at which it touches
     * @param chip a pickaxe's damage is multiplied by this
     * @param blast an explosion's damage is multiplied by this
     */
    public record Body(Range speed, Range health, Range wake, double hunt, int sleepAfter, double commit, double reach,
            float chip, float blast) {
        static final Body DEFAULT = new Body(new Range(0.36, 0.58), new Range(30, 80), new Range(10, 28), 48, 1200,
                4.5, 0.9, 1, 1.5F);
        static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Range.CODEC.optionalFieldOf("speed", DEFAULT.speed).forGetter(Body::speed),
                Range.CODEC.optionalFieldOf("health", DEFAULT.health).forGetter(Body::health),
                Range.CODEC.optionalFieldOf("wake", DEFAULT.wake).forGetter(Body::wake),
                Codec.DOUBLE.optionalFieldOf("hunt", DEFAULT.hunt).forGetter(Body::hunt),
                Codec.INT.optionalFieldOf("sleep_after", DEFAULT.sleepAfter).forGetter(Body::sleepAfter),
                Codec.DOUBLE.optionalFieldOf("commit", DEFAULT.commit).forGetter(Body::commit),
                Codec.DOUBLE.optionalFieldOf("reach", DEFAULT.reach).forGetter(Body::reach),
                Codec.FLOAT.optionalFieldOf("chip", DEFAULT.chip).forGetter(Body::chip),
                Codec.FLOAT.optionalFieldOf("blast", DEFAULT.blast).forGetter(Body::blast)).apply(i, Body::new));
    }

    /**
     * What its touch does.
     *
     * @param displace whether it throws people into the past (off: it always breaks necks)
     * @param days how many days back
     * @param minSpan the fewest ticks back worth going: a younger world has no past to go to
     * @param snap damage where there is no past to go to
     * @param pause ticks the angel stands still after a touch
     * @param grace ticks after coming through time in which nothing takes the traveller again
     * @param slowPath whether sleeping out the days in the past leads home
     * @param nightHunger food exhaustion a night of the slow path costs (4 is one point)
     */
    public record Touch(boolean displace, Range days, int minSpan, float snap, int pause, int grace,
            boolean slowPath, float nightHunger) {
        static final Touch DEFAULT = new Touch(true, new Range(1, 5), 2400, 14, 100, 160, true, 12);
        static final Codec<Touch> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("displace", DEFAULT.displace).forGetter(Touch::displace),
                Range.CODEC.optionalFieldOf("days", DEFAULT.days).forGetter(Touch::days),
                Codec.INT.optionalFieldOf("min_span", DEFAULT.minSpan).forGetter(Touch::minSpan),
                Codec.FLOAT.optionalFieldOf("snap", DEFAULT.snap).forGetter(Touch::snap),
                Codec.INT.optionalFieldOf("pause", DEFAULT.pause).forGetter(Touch::pause),
                Codec.INT.optionalFieldOf("grace", DEFAULT.grace).forGetter(Touch::grace),
                Codec.BOOL.optionalFieldOf("slow_path", DEFAULT.slowPath).forGetter(Touch::slowPath),
                Codec.FLOAT.optionalFieldOf("night_hunger", DEFAULT.nightHunger).forGetter(Touch::nightHunger))
                .apply(i, Touch::new));
    }

    /**
     * What feeds it (all of it as a share of being full, 0-1).
     *
     * @param perDay for each day a victim is thrown back
     * @param kill for a neck broken
     * @param prey for a villager or the like ({@code #tardis_rb:angel_prey}) taken
     * @param decayPerDay lost each day awake
     * @param cellRange blocks from which it drains charged cells people carry
     * @param cellPerSecond the time energy it takes from them a second
     * @param cellFull the time energy of tier 1 that would fill it (a tier up is worth twice as much)
     * @param tardisRange blocks from a TARDIS at which it drinks from it
     * @param tardisPerSecond the energy it takes from each of the TARDIS's stores a second
     * @param tardisFull the TARDIS energy that would fill it
     */
    public record Hunger(double perDay, double kill, double prey, double decayPerDay, double cellRange,
            long cellPerSecond, double cellFull, double tardisRange, long tardisPerSecond, double tardisFull) {
        static final Hunger DEFAULT = new Hunger(0.12, 0.1, 0.15, 0.05, 8, 20, 20_000, 7, 5, 5_000);
        static final Codec<Hunger> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("per_day", DEFAULT.perDay).forGetter(Hunger::perDay),
                Codec.DOUBLE.optionalFieldOf("kill", DEFAULT.kill).forGetter(Hunger::kill),
                Codec.DOUBLE.optionalFieldOf("prey", DEFAULT.prey).forGetter(Hunger::prey),
                Codec.DOUBLE.optionalFieldOf("decay_per_day", DEFAULT.decayPerDay).forGetter(Hunger::decayPerDay),
                Codec.DOUBLE.optionalFieldOf("cell_range", DEFAULT.cellRange).forGetter(Hunger::cellRange),
                Codec.LONG.optionalFieldOf("cell_per_second", DEFAULT.cellPerSecond).forGetter(Hunger::cellPerSecond),
                Codec.DOUBLE.optionalFieldOf("cell_full", DEFAULT.cellFull).forGetter(Hunger::cellFull),
                Codec.DOUBLE.optionalFieldOf("tardis_range", DEFAULT.tardisRange).forGetter(Hunger::tardisRange),
                Codec.LONG.optionalFieldOf("tardis_per_second", DEFAULT.tardisPerSecond)
                        .forGetter(Hunger::tardisPerSecond),
                Codec.DOUBLE.optionalFieldOf("tardis_full", DEFAULT.tardisFull).forGetter(Hunger::tardisFull))
                .apply(i, Hunger::new));
    }

    /**
     * Stolen light, stolen voices and new angels.
     *
     * @param lightTicks ticks between lights an unseen hunting angel puts out (0: never)
     * @param lightRadius blocks from it
     * @param voiceTicks ticks between calls in a stolen voice (0: never)
     * @param wakeStatuesAt how full an angel must be to wake a harmless statue (above 1: never)
     * @param wakeStatueCost what that costs it
     * @param wakeStatueRadius blocks from it
     * @param most the most angels round one place; more statues aren't woken, more angels aren't drawn
     */
    public record Tricks(int lightTicks, int lightRadius, int voiceTicks, double wakeStatuesAt, double wakeStatueCost,
            double wakeStatueRadius, int most) {
        static final Tricks DEFAULT = new Tricks(30, 6, 500, 0.9, 0.4, 8, 6);
        static final Codec<Tricks> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("light_ticks", DEFAULT.lightTicks).forGetter(Tricks::lightTicks),
                Codec.intRange(1, 12).optionalFieldOf("light_radius", DEFAULT.lightRadius)
                        .forGetter(Tricks::lightRadius),
                Codec.INT.optionalFieldOf("voice_ticks", DEFAULT.voiceTicks).forGetter(Tricks::voiceTicks),
                Codec.DOUBLE.optionalFieldOf("wake_statues_at", DEFAULT.wakeStatuesAt)
                        .forGetter(Tricks::wakeStatuesAt),
                Codec.DOUBLE.optionalFieldOf("wake_statue_cost", DEFAULT.wakeStatueCost)
                        .forGetter(Tricks::wakeStatueCost),
                Codec.DOUBLE.optionalFieldOf("wake_statue_radius", DEFAULT.wakeStatueRadius)
                        .forGetter(Tricks::wakeStatueRadius),
                Codec.INT.optionalFieldOf("most", DEFAULT.most).forGetter(Tricks::most)).apply(i, Tricks::new));
    }

    /**
     * Angels drawn to people with time about them, at night.
     *
     * @param every ticks between chances for each player (0: never)
     * @param chance the chance each time (0-1)
     * @param cells the time energy carried that draws them (0: carrying never does)
     * @param tardis blocks from a parked TARDIS that draw them (0: a TARDIS never does)
     * @param from the nearest they appear
     * @param to the farthest
     * @param fed how well fed they come
     */
    public record Hunts(int every, float chance, long cells, double tardis, int from, int to, float fed) {
        static final Hunts DEFAULT = new Hunts(6000, 0.15F, 500, 32, 28, 48, 0.15F);
        static final Codec<Hunts> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("every", DEFAULT.every).forGetter(Hunts::every),
                Codec.floatRange(0, 1).optionalFieldOf("chance", DEFAULT.chance).forGetter(Hunts::chance),
                Codec.LONG.optionalFieldOf("cells", DEFAULT.cells).forGetter(Hunts::cells),
                Codec.DOUBLE.optionalFieldOf("tardis", DEFAULT.tardis).forGetter(Hunts::tardis),
                Codec.INT.optionalFieldOf("from", DEFAULT.from).forGetter(Hunts::from),
                Codec.INT.optionalFieldOf("to", DEFAULT.to).forGetter(Hunts::to),
                Codec.floatRange(0, 1).optionalFieldOf("fed", DEFAULT.fed).forGetter(Hunts::fed))
                .apply(i, Hunts::new));
    }

    /**
     * What people make against them.
     *
     * @param mirror blocks from which a mirror holds an angel
     * @param mirrorWear ticks held up for each point of the mirror's durability
     * @param detector blocks from which the detector dings
     */
    public record Gear(double mirror, int mirrorWear, double detector) {
        static final Gear DEFAULT = new Gear(8, 20, 40);
        static final Codec<Gear> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("mirror", DEFAULT.mirror).forGetter(Gear::mirror),
                Codec.intRange(1, 72_000).optionalFieldOf("mirror_wear", DEFAULT.mirrorWear)
                        .forGetter(Gear::mirrorWear),
                Codec.doubleRange(1, 128).optionalFieldOf("detector", DEFAULT.detector).forGetter(Gear::detector))
                .apply(i, Gear::new));
    }

    /**
     * Drawings of angels.
     *
     * @param range blocks from which one can be drawn
     * @param drawTicks ticks it takes, looking at it all the while
     * @param growTicks ticks unseen until the angel climbs out of a drawing
     * @param born how well fed it comes (0-1)
     */
    public record Drawing(double range, int drawTicks, int growTicks, float born) {
        static final Drawing DEFAULT = new Drawing(16, 80, 6000, 0.15F);
        static final Codec<Drawing> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Drawing::range),
                Codec.intRange(1, 72_000).optionalFieldOf("draw_ticks", DEFAULT.drawTicks)
                        .forGetter(Drawing::drawTicks),
                Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("grow_ticks", DEFAULT.growTicks)
                        .forGetter(Drawing::growTicks),
                Codec.floatRange(0, 1).optionalFieldOf("born", DEFAULT.born).forGetter(Drawing::born))
                .apply(i, Drawing::new));
    }

    static final AngelTuning DEFAULT = new AngelTuning(Sight.DEFAULT, Eyes.DEFAULT, Image.DEFAULT, Body.DEFAULT,
            Touch.DEFAULT, Hunger.DEFAULT, Tricks.DEFAULT, Hunts.DEFAULT, Gear.DEFAULT,
            Drawing.DEFAULT);
    public static final Codec<AngelTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Sight.CODEC.optionalFieldOf("sight", Sight.DEFAULT).forGetter(AngelTuning::sight),
            Eyes.CODEC.optionalFieldOf("eyes", Eyes.DEFAULT).forGetter(AngelTuning::eyes),
            Image.CODEC.optionalFieldOf("image", Image.DEFAULT).forGetter(AngelTuning::image),
            Body.CODEC.optionalFieldOf("body", Body.DEFAULT).forGetter(AngelTuning::body),
            Touch.CODEC.optionalFieldOf("touch", Touch.DEFAULT).forGetter(AngelTuning::touch),
            Hunger.CODEC.optionalFieldOf("hunger", Hunger.DEFAULT).forGetter(AngelTuning::hunger),
            Tricks.CODEC.optionalFieldOf("tricks", Tricks.DEFAULT).forGetter(AngelTuning::tricks),
            Hunts.CODEC.optionalFieldOf("hunts", Hunts.DEFAULT).forGetter(AngelTuning::hunts),
            Gear.CODEC.optionalFieldOf("gear", Gear.DEFAULT).forGetter(AngelTuning::gear),
            Drawing.CODEC.optionalFieldOf("drawing", Drawing.DEFAULT).forGetter(AngelTuning::drawing))
            .apply(i, AngelTuning::new));

    private static final CodecJsonLoader<AngelTuning> LOADER = new CodecJsonLoader<>("tardis/angel", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static AngelTuning get() {
        AngelTuning t = LOADER.entries().get(TardisRB.id("settings"));
        return t != null ? t : LOADER.entries().values().stream().reduce((a, b) -> b).orElse(DEFAULT);
    }
}
