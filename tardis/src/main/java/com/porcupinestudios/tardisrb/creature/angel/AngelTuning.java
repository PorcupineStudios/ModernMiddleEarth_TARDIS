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
public record AngelTuning(Sight sight, Body body, Touch touch, Hunger hunger, Tricks tricks,
        Hunts hunts, Statue statue, Siphon siphon, double detector, Drawing drawing) {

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
     * @param kinRange blocks from which another angel's uncovered eyes hold it
     * @param kinAngle degrees each side of where an angel faces that its eyes cover
     */
    public record Sight(double range, double kinRange, double kinAngle) {
        static final Sight DEFAULT = new Sight(64, 12, 50);
        static final Codec<Sight> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Sight::range),
                Codec.DOUBLE.optionalFieldOf("kin_range", DEFAULT.kinRange).forGetter(Sight::kinRange),
                Codec.DOUBLE.optionalFieldOf("kin_angle", DEFAULT.kinAngle).forGetter(Sight::kinAngle))
                .apply(i, Sight::new));
    }

    /**
     * The angel itself.
     *
     * @param speed movement speed attribute (0.23 is a zombie; speed grows with its square)
     * @param wake blocks within which prey wakes a still one
     * @param hunt blocks within which an awake one follows prey
     * @param sleepAfter ticks without prey until it stands still again
     * @param commit blocks from prey at which it uncovers its eyes to take it
     * @param reach blocks between bodies at which it touches
     */
    public record Body(Range speed, Range wake, double hunt, int sleepAfter, double commit, double reach) {
        static final Body DEFAULT = new Body(new Range(0.36, 0.58), new Range(10, 28), 48, 1200, 4.5, 0.9);
        static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Range.CODEC.optionalFieldOf("speed", DEFAULT.speed).forGetter(Body::speed),
                Range.CODEC.optionalFieldOf("wake", DEFAULT.wake).forGetter(Body::wake),
                Codec.DOUBLE.optionalFieldOf("hunt", DEFAULT.hunt).forGetter(Body::hunt),
                Codec.INT.optionalFieldOf("sleep_after", DEFAULT.sleepAfter).forGetter(Body::sleepAfter),
                Codec.DOUBLE.optionalFieldOf("commit", DEFAULT.commit).forGetter(Body::commit),
                Codec.DOUBLE.optionalFieldOf("reach", DEFAULT.reach).forGetter(Body::reach)).apply(i, Body::new));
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
     * @param decayPerDay lost each day awake, or held by another angel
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
        static final Tricks DEFAULT = new Tricks(30, 6, 500, 0.98, 0.4, 8, 6);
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
     * The siphon, which draws an angel's time energy out while someone looks at it.
     *
     * @param range blocks it reaches
     * @param perSecond what it draws a second, as a share of a full angel (0-1)
     * @param capacity the tier 1 time energy it holds ({@link Hunger#cellFull} is a full angel's)
     */
    public record Siphon(double range, float perSecond, long capacity) {
        static final Siphon DEFAULT = new Siphon(10, 0.08F, 20_000);
        static final Codec<Siphon> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(Siphon::range),
                Codec.floatRange(0, 1).optionalFieldOf("per_second", DEFAULT.perSecond).forGetter(Siphon::perSecond),
                Codec.LONG.optionalFieldOf("capacity", DEFAULT.capacity).forGetter(Siphon::capacity))
                .apply(i, Siphon::new));
    }

    /**
     * Statues, and what makes angels of them. Energy is in units of a tier 1 cell's.
     *
     * @param energy what a statue takes until it wakes
     * @param pour the most units a click pours in from a cell
     * @param dust what a pinch of quantum dust is worth
     * @param soakPerSecond the energy it draws from each store of a TARDIS close by a second (0: never)
     */
    public record Statue(double energy, long pour, double dust, long soakPerSecond) {
        static final Statue DEFAULT = new Statue(6000, 1000, 500, 1);
        static final Codec<Statue> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(1, 1e12).optionalFieldOf("energy", DEFAULT.energy).forGetter(Statue::energy),
                Codec.LONG.optionalFieldOf("pour", DEFAULT.pour).forGetter(Statue::pour),
                Codec.DOUBLE.optionalFieldOf("dust", DEFAULT.dust).forGetter(Statue::dust),
                Codec.LONG.optionalFieldOf("soak_per_second", DEFAULT.soakPerSecond)
                        .forGetter(Statue::soakPerSecond)).apply(i, Statue::new));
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

    static final AngelTuning DEFAULT = new AngelTuning(Sight.DEFAULT, Body.DEFAULT,
            Touch.DEFAULT, Hunger.DEFAULT, Tricks.DEFAULT, Hunts.DEFAULT, Statue.DEFAULT, Siphon.DEFAULT,
            40, Drawing.DEFAULT);
    public static final Codec<AngelTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Sight.CODEC.optionalFieldOf("sight", Sight.DEFAULT).forGetter(AngelTuning::sight),
            Body.CODEC.optionalFieldOf("body", Body.DEFAULT).forGetter(AngelTuning::body),
            Touch.CODEC.optionalFieldOf("touch", Touch.DEFAULT).forGetter(AngelTuning::touch),
            Hunger.CODEC.optionalFieldOf("hunger", Hunger.DEFAULT).forGetter(AngelTuning::hunger),
            Tricks.CODEC.optionalFieldOf("tricks", Tricks.DEFAULT).forGetter(AngelTuning::tricks),
            Hunts.CODEC.optionalFieldOf("hunts", Hunts.DEFAULT).forGetter(AngelTuning::hunts),
            Statue.CODEC.optionalFieldOf("statue", Statue.DEFAULT).forGetter(AngelTuning::statue),
            Siphon.CODEC.optionalFieldOf("siphon", Siphon.DEFAULT).forGetter(AngelTuning::siphon),
            Codec.doubleRange(1, 128).optionalFieldOf("detector", 40.0).forGetter(AngelTuning::detector),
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
