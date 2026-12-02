package com.porcupinestudios.tardisrb.time.gear;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The numbers of the personal time gear (the Chrono-Glasses and the Time Watch), from
 * {@code data/<ns>/tardis/time_gear/*.json} (the file {@code tardis_rb:settings}, or the last one a pack adds).
 * Reloads with {@code /reload}. A piece whose {@code enabled} is false does nothing.
 */
public record GearTuning(Glasses glasses, Watch watch, Timeline timeline, Transit transit) {
    /**
     * Chrono-Glasses: worn, they show the past round the wearer as it was at a playhead that plays, pauses, rewinds
     * and fast-forwards.
     *
     * @param radius chunks round the wearer that show the past
     * @param loadPerTick chunks worked out per tick when the view starts or the wearer walks on
     * @param stepTicks ticks between moving the playhead (it moves {@code speed * stepTicks} at a time)
     * @param refreshTicks ticks between taking in the present's own new changes
     * @param speeds the playhead's speeds (ticks of the past per tick), slowest rewind to fastest forward; 0 pauses
     * @param ghosts whether the recorded creatures and players of the moment show as ghosts
     * @param ghostRadius blocks round the wearer that ghosts show in
     * @param ghostEvery ticks between ghost updates
     */
    public record Glasses(boolean enabled, int radius, int loadPerTick, int stepTicks, int refreshTicks,
            List<Integer> speeds, boolean ghosts, double ghostRadius, int ghostEvery) {
        static final Glasses DEFAULT = new Glasses(true, 4, 6, 4, 20, List.of(-1200, -240, -60, -10, -1, 0, 1, 10,
                60, 240, 1200), true, 48, 5);
        static final Codec<Glasses> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Glasses::enabled),
                Codec.intRange(0, 12).optionalFieldOf("radius", DEFAULT.radius).forGetter(Glasses::radius),
                Codec.intRange(1, 64).optionalFieldOf("load_per_tick", DEFAULT.loadPerTick)
                        .forGetter(Glasses::loadPerTick),
                Codec.intRange(1, 200).optionalFieldOf("step_ticks", DEFAULT.stepTicks).forGetter(Glasses::stepTicks),
                Codec.intRange(1, 1200).optionalFieldOf("refresh_ticks", DEFAULT.refreshTicks)
                        .forGetter(Glasses::refreshTicks),
                Codec.INT.listOf().optionalFieldOf("speeds", DEFAULT.speeds).forGetter(Glasses::speeds),
                Codec.BOOL.optionalFieldOf("ghosts", DEFAULT.ghosts).forGetter(Glasses::ghosts),
                Codec.DOUBLE.optionalFieldOf("ghost_radius", DEFAULT.ghostRadius).forGetter(Glasses::ghostRadius),
                Codec.intRange(1, 200).optionalFieldOf("ghost_every", DEFAULT.ghostEvery)
                        .forGetter(Glasses::ghostEvery))
                .apply(i, Glasses::new));

        /** The index of normal play (speed 1), or the middle. */
        public int playIndex() {
            int i = speeds.indexOf(1);
            return i >= 0 ? i : speeds.size() / 2;
        }
    }

    /**
     * The Time Watch: one traveller jumps through time on their own, without a TARDIS. Rougher and dearer than the
     * box: the time energy of a TARDIS trip ({@code time_travel.fuel_*}) times {@code fuel_multiplier}.
     *
     * @param maxBack how far back it reaches, in ticks (0: as far as the recorder goes)
     * @param deepTime whether it can go before the world's first tick
     * @param fuelMultiplier its fuel against a TARDIS trip's
     * @param cooldown ticks before it can jump again
     * @param escapeStage the highest paradox stage it still gets you out of (0 steady ... 4 collapse coming); above
     *     it the past holds on and only a TARDIS gets you out
     * @param nausea ticks of nausea on arrival
     * @param damage damage on arrival (a rough ride)
     * @param scatter blocks the landing can be off by, sideways
     */
    public record Watch(boolean enabled, long maxBack, boolean deepTime, double fuelMultiplier, int cooldown,
            int escapeStage, int nausea, float damage, int scatter) {
        static final Watch DEFAULT = new Watch(true, 24_000L * 30, false, 2, 200, 2, 120, 2, 6);
        static final Codec<Watch> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Watch::enabled),
                Codec.LONG.optionalFieldOf("max_back", DEFAULT.maxBack).forGetter(Watch::maxBack),
                Codec.BOOL.optionalFieldOf("deep_time", DEFAULT.deepTime).forGetter(Watch::deepTime),
                Codec.DOUBLE.optionalFieldOf("fuel_multiplier", DEFAULT.fuelMultiplier)
                        .forGetter(Watch::fuelMultiplier),
                Codec.intRange(0, 72_000).optionalFieldOf("cooldown", DEFAULT.cooldown).forGetter(Watch::cooldown),
                Codec.intRange(0, 5).optionalFieldOf("escape_stage", DEFAULT.escapeStage)
                        .forGetter(Watch::escapeStage),
                Codec.intRange(0, 6000).optionalFieldOf("nausea", DEFAULT.nausea).forGetter(Watch::nausea),
                Codec.floatRange(0, 1000).optionalFieldOf("damage", DEFAULT.damage).forGetter(Watch::damage),
                Codec.intRange(0, 64).optionalFieldOf("scatter", DEFAULT.scatter).forGetter(Watch::scatter))
                .apply(i, Watch::new));
    }

    /**
     * The timeline screen.
     *
     * @param mergeGap stretches with nobody online and nobody travelling longer than this (ticks) are squeezed
     * @param maxDays how many days of day marks it sends at most (the newest)
     * @param marksPerPlayer how many markers one player may keep
     */
    public record Timeline(long mergeGap, int maxDays, int marksPerPlayer) {
        static final Timeline DEFAULT = new Timeline(2400, 2048, 64);
        static final Codec<Timeline> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("merge_gap", DEFAULT.mergeGap).forGetter(Timeline::mergeGap),
                Codec.intRange(1, 100_000).optionalFieldOf("max_days", DEFAULT.maxDays).forGetter(Timeline::maxDays),
                Codec.intRange(0, 10_000).optionalFieldOf("marks_per_player", DEFAULT.marksPerPlayer)
                        .forGetter(Timeline::marksPerPlayer))
                .apply(i, Timeline::new));
    }

    /**
     * The passage through time on foot (the Time Watch): the place the traveller lands in is made while they travel,
     * so they never sit at a loading screen. Where the recorder holds the way, they watch the world round them play
     * backwards (forwards going home) to the moment ({@code rewind}); otherwise (deep time, no record) they fall
     * through the vortex.
     *
     * @param minTicks the shortest the fall through the vortex into the past lasts (the clock unwinds, then the vortex)
     * @param homeTicks the shortest the fall through the vortex back to the present lasts
     * @param maxTicks the longest it waits for the landing place; then it lands anyway
     * @param radius chunks round the landing spot made before landing (0: only its own)
     * @param rewind the timelapse
     */
    public record Transit(int minTicks, int homeTicks, int maxTicks, int radius, Rewind rewind) {
        static final Transit DEFAULT = new Transit(70, 45, 600, 2, Rewind.DEFAULT);
        static final Codec<Transit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 1200).optionalFieldOf("min_ticks", DEFAULT.minTicks).forGetter(Transit::minTicks),
                Codec.intRange(0, 1200).optionalFieldOf("home_ticks", DEFAULT.homeTicks)
                        .forGetter(Transit::homeTicks),
                Codec.intRange(1, 6000).optionalFieldOf("max_ticks", DEFAULT.maxTicks).forGetter(Transit::maxTicks),
                Codec.intRange(0, 8).optionalFieldOf("radius", DEFAULT.radius).forGetter(Transit::radius),
                Rewind.CODEC.optionalFieldOf("rewind", Rewind.DEFAULT).forGetter(Transit::rewind))
                .apply(i, Transit::new));

        /** The shortest a passage lasts: back into the past or home, as a timelapse or through the vortex. */
        public int ticks(boolean back, boolean timelapse) {
            if (timelapse) {
                return back ? rewind.ticks() : rewind.homeTicks();
            }
            return back ? minTicks : homeTicks;
        }
    }

    /**
     * The timelapse on the way through time (Kayla 2026-12-02: "playing the deltas in reverse in a timelapse with the
     * time overlay on top"): the recorder's changes round the traveller play backwards to the moment they go to
     * (forwards to the present going home), the sky turning with them, the creatures that were there as ghosts, under
     * the Chrono-Glasses' playhead readout. The playhead starts slow, speeds up and slows into the moment; it covers
     * time on a curve squeezed towards the present by {@code scale}, so recent changes are seen undone as well as old.
     *
     * @param enabled false: always the vortex
     * @param ticks how long the rewind into the past lasts
     * @param homeTicks how long the replay to the present lasts
     * @param radius chunks round the traveller whose past is shown
     * @param loadPerTick chunks worked out per tick as it starts
     * @param scale ticks: how strongly the playhead's curve favours recent time (small: more; large: more even)
     * @param sunCycles the most days and nights the sky turns through (more would flicker); a longer span spins
     *     the sun this many times and lands on the moment's hour
     * @param fog whether fog closes in to the edge of what is shown
     * @param flashTicks ticks of the flash that covers the step into the other world
     */
    public record Rewind(boolean enabled, int ticks, int homeTicks, int radius, int loadPerTick, long scale,
            int sunCycles, boolean fog, int flashTicks) {
        static final Rewind DEFAULT = new Rewind(true, 130, 90, 4, 40, 1200, 2, true, 5);
        static final Codec<Rewind> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Rewind::enabled),
                Codec.intRange(1, 1200).optionalFieldOf("ticks", DEFAULT.ticks).forGetter(Rewind::ticks),
                Codec.intRange(1, 1200).optionalFieldOf("home_ticks", DEFAULT.homeTicks).forGetter(Rewind::homeTicks),
                Codec.intRange(0, 12).optionalFieldOf("radius", DEFAULT.radius).forGetter(Rewind::radius),
                Codec.intRange(1, 289).optionalFieldOf("load_per_tick", DEFAULT.loadPerTick)
                        .forGetter(Rewind::loadPerTick),
                Codec.LONG.optionalFieldOf("scale", DEFAULT.scale).forGetter(Rewind::scale),
                Codec.intRange(0, 16).optionalFieldOf("sun_cycles", DEFAULT.sunCycles).forGetter(Rewind::sunCycles),
                Codec.BOOL.optionalFieldOf("fog", DEFAULT.fog).forGetter(Rewind::fog),
                Codec.intRange(0, 40).optionalFieldOf("flash_ticks", DEFAULT.flashTicks)
                        .forGetter(Rewind::flashTicks))
                .apply(i, Rewind::new));
    }

    public static final GearTuning DEFAULT = new GearTuning(Glasses.DEFAULT, Watch.DEFAULT, Timeline.DEFAULT,
            Transit.DEFAULT);

    public static final Codec<GearTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Glasses.CODEC.optionalFieldOf("glasses", Glasses.DEFAULT).forGetter(GearTuning::glasses),
            Watch.CODEC.optionalFieldOf("watch", Watch.DEFAULT).forGetter(GearTuning::watch),
            Timeline.CODEC.optionalFieldOf("timeline", Timeline.DEFAULT).forGetter(GearTuning::timeline),
            Transit.CODEC.optionalFieldOf("transit", Transit.DEFAULT).forGetter(GearTuning::transit))
            .apply(i, GearTuning::new));

    private static final CodecJsonLoader<GearTuning> LOADER = new CodecJsonLoader<>("tardis/time_gear", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static GearTuning get() {
        GearTuning t = LOADER.entries().get(TardisRB.id("settings"));
        return t != null ? t : LOADER.entries().values().stream().reduce((a, b) -> b).orElse(DEFAULT);
    }
}
