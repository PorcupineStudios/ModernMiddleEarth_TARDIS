package com.porcupinestudios.tardisrb.time;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.data.CodecJsonLoader;
import com.porcupinestudios.tardisrb.TardisRB;
import java.util.List;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The numbers of past worlds and of paradox's consequences, from {@code data/<ns>/tardis/past/*.json} (the file
 * {@code tardis_rb:settings}, or the last one a pack adds). Reloads with {@code /reload}.
 *
 * @param enabled past worlds at all: off, a traveller stays in the present's levels and only sees the moment
 * @param timeless dimensions (ids, or {@code #namespace:tag} of dimension types) that have no past: going there from
 *     a past goes to the dimension itself (the TARDIS interior, the vortex and space are always timeless)
 * @param dueEvery ticks between bringing a past's loaded chunks up to its moment (changes coming due)
 * @param stages where on the meter each stage starts
 * @param effects what each stage does
 * @param escape how hard leaving an unstable past is
 */
public record PastTuning(boolean enabled, List<String> timeless, int dueEvery, Stages stages, Effects effects,
        Escape escape, Creatures creatures, Tools tools) {
    /**
     * The creatures of a past (the entity recorder's, {@code PastEntities}): looked for every {@code every} ticks within
     * {@code radius} blocks of each player; a copy further than {@code teleport} blocks from its record is put there,
     * nearer it walks. {@code blocked_spawns}: spawn reasons refused in a past (natural spawning, spawners...), since
     * its creatures are the recorded ones.
     */
    public record Creatures(boolean enabled, int every, double radius, double teleport, List<String> blockedSpawns) {
        static final Creatures DEFAULT = new Creatures(true, 20, 64, 8, List.of("NATURAL", "CHUNK_GENERATION",
                "SPAWNER", "STRUCTURE", "PATROL", "EVENT", "REINFORCEMENT", "JOCKEY", "TRIAL_SPAWNER"));
        static final Codec<Creatures> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Creatures::enabled),
                Codec.INT.optionalFieldOf("every", DEFAULT.every).forGetter(Creatures::every),
                Codec.DOUBLE.optionalFieldOf("radius", DEFAULT.radius).forGetter(Creatures::radius),
                Codec.DOUBLE.optionalFieldOf("teleport", DEFAULT.teleport).forGetter(Creatures::teleport),
                Codec.STRING.listOf().optionalFieldOf("blocked_spawns", DEFAULT.blockedSpawns)
                        .forGetter(Creatures::blockedSpawns))
                .apply(i, Creatures::new));
    }

    /**
     * Help against paradox, at a price. Damper: a carried damper takes {@code damper_share} of each action's points
     * and wears {@code damper_wear} durability per point it takes. Escape Capacitor: skips the spin-up out of an
     * unstable past, burning {@code capacitor_energy} time energy of {@code capacitor_tier} from the pilot's cells
     * (the vortex run is not skipped).
     */
    public record Tools(double damperShare, double damperWear, int capacitorTier, long capacitorEnergy) {
        static final Tools DEFAULT = new Tools(0.5, 10, 3, 3000);
        static final Codec<Tools> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).optionalFieldOf("damper_share", DEFAULT.damperShare)
                        .forGetter(Tools::damperShare),
                Codec.DOUBLE.optionalFieldOf("damper_wear", DEFAULT.damperWear).forGetter(Tools::damperWear),
                Codec.intRange(1, 64).optionalFieldOf("capacitor_tier", DEFAULT.capacitorTier)
                        .forGetter(Tools::capacitorTier),
                Codec.LONG.optionalFieldOf("capacitor_energy", DEFAULT.capacitorEnergy)
                        .forGetter(Tools::capacitorEnergy))
                .apply(i, Tools::new));
    }

    /** The meter values the stages start at (Steady below {@code unease}; collapse at the meter's max). */
    public record Stages(double unease, double fraying, double unravelling, double collapseComing) {
        static final Stages DEFAULT = new Stages(20, 40, 60, 80);
        static final Codec<Stages> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("unease", DEFAULT.unease).forGetter(Stages::unease),
                Codec.DOUBLE.optionalFieldOf("fraying", DEFAULT.fraying).forGetter(Stages::fraying),
                Codec.DOUBLE.optionalFieldOf("unravelling", DEFAULT.unravelling).forGetter(Stages::unravelling),
                Codec.DOUBLE.optionalFieldOf("collapse_coming", DEFAULT.collapseComing)
                        .forGetter(Stages::collapseComing))
                .apply(i, Stages::new));
    }

    /**
     * Per-second chances (per player) and sizes of the stages' effects.
     *
     * @param sound Unease: sound drops out / a wrong sound plays
     * @param flicker Fraying on: blocks round a player show their present state for a moment
     * @param flickerRadius how far round the player blocks flicker
     * @param stutter Fraying on: the player is pulled back to where they were {@code stutterTicks} ago
     * @param echo Fraying: a hostile echo appears near the player ({@code echoes}, living {@code echoLife} ticks)
     * @param echoUnravelling the echo chance from Unravelling on
     * @param swap Unravelling on: a patch of terrain ({@code swapRadius}) swaps to the present's blocks
     * @param eraseColumns Collapse coming: columns erased to the void per second, from the edge inward
     * @param eraseFar how far from the crew the erasing starts at {@code collapse_coming}
     * @param eraseNear how close it has come at the meter's max
     * @param backlash Collapse coming: damage per paradox point, through armour, on each paradoxical action
     * @param creep from Unravelling on, the meter rises by itself this much per second
     */
    public record Effects(double sound, double flicker, int flickerRadius, double stutter, int stutterTicks,
            double echo, double echoUnravelling, List<String> echoes, int echoLife, double swap, int swapRadius,
            int eraseColumns, int eraseFar, int eraseNear, double backlash, double creep) {
        static final Effects DEFAULT = new Effects(0.06, 0.08, 6, 0.03, 40, 0.02, 0.06, List.of("minecraft:vex"),
                1200, 0.02, 3, 6, 160, 12, 0.5, 0.02);
        static final Codec<Effects> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("sound", DEFAULT.sound).forGetter(Effects::sound),
                Codec.DOUBLE.optionalFieldOf("flicker", DEFAULT.flicker).forGetter(Effects::flicker),
                Codec.INT.optionalFieldOf("flicker_radius", DEFAULT.flickerRadius).forGetter(Effects::flickerRadius),
                Codec.DOUBLE.optionalFieldOf("stutter", DEFAULT.stutter).forGetter(Effects::stutter),
                Codec.INT.optionalFieldOf("stutter_ticks", DEFAULT.stutterTicks).forGetter(Effects::stutterTicks),
                Codec.DOUBLE.optionalFieldOf("echo", DEFAULT.echo).forGetter(Effects::echo),
                Codec.DOUBLE.optionalFieldOf("echo_unravelling", DEFAULT.echoUnravelling)
                        .forGetter(Effects::echoUnravelling),
                Codec.STRING.listOf().optionalFieldOf("echoes", DEFAULT.echoes).forGetter(Effects::echoes),
                Codec.INT.optionalFieldOf("echo_life", DEFAULT.echoLife).forGetter(Effects::echoLife),
                Codec.DOUBLE.optionalFieldOf("swap", DEFAULT.swap).forGetter(Effects::swap),
                Codec.INT.optionalFieldOf("swap_radius", DEFAULT.swapRadius).forGetter(Effects::swapRadius),
                Codec.INT.optionalFieldOf("erase_columns", DEFAULT.eraseColumns).forGetter(Effects::eraseColumns),
                Codec.INT.optionalFieldOf("erase_far", DEFAULT.eraseFar).forGetter(Effects::eraseFar),
                Codec.INT.optionalFieldOf("erase_near", DEFAULT.eraseNear).forGetter(Effects::eraseNear),
                Codec.DOUBLE.optionalFieldOf("backlash", DEFAULT.backlash).forGetter(Effects::backlash),
                Codec.DOUBLE.optionalFieldOf("creep", DEFAULT.creep).forGetter(Effects::creep))
                .apply(i, Effects::new));
    }

    /**
     * Leaving an unstable past.
     *
     * @param spinUpFrom the meter from which taking off needs a spin-up
     * @param spinUpMin seconds of spin-up at {@code spinUpFrom}
     * @param spinUpMax seconds at the meter's max
     * @param spinUpRise meter points added per second of spin-up
     * @param arcs extra arcs per section in the vortex at a full meter (scaled by the meter, from 0)
     * @param arcDamage extra arc and wall damage at a full meter (1 = double)
     * @param gapShrink how much closer together obstacles come at a full meter (0.5 = half the gap)
     * @param wallFrom the meter from which a collapse wall chases the box down the tunnel
     * @param wallSpeed blocks per tick of the wall at {@code wallFrom}
     * @param wallSpeedMax blocks per tick at the meter's max
     * @param wallBehind how far behind the box the wall starts
     * @param crashSpread a box the wall catches crash-lands up to this many ticks either side of its target moment
     */
    public record Escape(double spinUpFrom, double spinUpMin, double spinUpMax, double spinUpRise, double arcs,
            double arcDamage, double gapShrink, double wallFrom, double wallSpeed, double wallSpeedMax,
            double wallBehind, long crashSpread) {
        static final Escape DEFAULT = new Escape(60, 5, 20, 0.4, 3, 1.5, 0.5, 80, 0.3, 0.55, 48, 24_000);
        static final Codec<Escape> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("spin_up_from", DEFAULT.spinUpFrom).forGetter(Escape::spinUpFrom),
                Codec.DOUBLE.optionalFieldOf("spin_up_min", DEFAULT.spinUpMin).forGetter(Escape::spinUpMin),
                Codec.DOUBLE.optionalFieldOf("spin_up_max", DEFAULT.spinUpMax).forGetter(Escape::spinUpMax),
                Codec.DOUBLE.optionalFieldOf("spin_up_rise", DEFAULT.spinUpRise).forGetter(Escape::spinUpRise),
                Codec.DOUBLE.optionalFieldOf("arcs", DEFAULT.arcs).forGetter(Escape::arcs),
                Codec.DOUBLE.optionalFieldOf("arc_damage", DEFAULT.arcDamage).forGetter(Escape::arcDamage),
                Codec.DOUBLE.optionalFieldOf("gap_shrink", DEFAULT.gapShrink).forGetter(Escape::gapShrink),
                Codec.DOUBLE.optionalFieldOf("wall_from", DEFAULT.wallFrom).forGetter(Escape::wallFrom),
                Codec.DOUBLE.optionalFieldOf("wall_speed", DEFAULT.wallSpeed).forGetter(Escape::wallSpeed),
                Codec.DOUBLE.optionalFieldOf("wall_speed_max", DEFAULT.wallSpeedMax).forGetter(Escape::wallSpeedMax),
                Codec.DOUBLE.optionalFieldOf("wall_behind", DEFAULT.wallBehind).forGetter(Escape::wallBehind),
                Codec.LONG.optionalFieldOf("crash_spread", DEFAULT.crashSpread).forGetter(Escape::crashSpread))
                .apply(i, Escape::new));

        /** Spin-up seconds at a meter value (0 below {@code spinUpFrom}). */
        public double spinUp(double meter, double max) {
            if (meter < spinUpFrom) {
                return 0;
            }
            double f = (meter - spinUpFrom) / Math.max(1e-6, max - spinUpFrom);
            return spinUpMin + (spinUpMax - spinUpMin) * Math.min(1, f);
        }

        /** The collapse wall's speed at a meter value (0: no wall). */
        public double wall(double meter, double max) {
            if (meter < wallFrom) {
                return 0;
            }
            double f = (meter - wallFrom) / Math.max(1e-6, max - wallFrom);
            return wallSpeed + (wallSpeedMax - wallSpeed) * Math.min(1, f);
        }
    }

    public static final PastTuning DEFAULT = new PastTuning(true, List.of(), 20, Stages.DEFAULT, Effects.DEFAULT,
            Escape.DEFAULT, Creatures.DEFAULT, Tools.DEFAULT);

    public static final Codec<PastTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(PastTuning::enabled),
            Codec.STRING.listOf().optionalFieldOf("timeless", DEFAULT.timeless).forGetter(PastTuning::timeless),
            Codec.INT.optionalFieldOf("due_every", DEFAULT.dueEvery).forGetter(PastTuning::dueEvery),
            Stages.CODEC.optionalFieldOf("stages", Stages.DEFAULT).forGetter(PastTuning::stages),
            Effects.CODEC.optionalFieldOf("effects", Effects.DEFAULT).forGetter(PastTuning::effects),
            Escape.CODEC.optionalFieldOf("escape", Escape.DEFAULT).forGetter(PastTuning::escape),
            Creatures.CODEC.optionalFieldOf("creatures", Creatures.DEFAULT).forGetter(PastTuning::creatures),
            Tools.CODEC.optionalFieldOf("tools", Tools.DEFAULT).forGetter(PastTuning::tools))
            .apply(i, PastTuning::new));

    private static final CodecJsonLoader<PastTuning> LOADER = new CodecJsonLoader<>("tardis/past", CODEC);

    static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(LOADER));
    }

    public static PastTuning get() {
        PastTuning t = LOADER.entries().get(TardisRB.id("settings"));
        return t != null ? t : LOADER.entries().values().stream().reduce((a, b) -> b).orElse(DEFAULT);
    }
}
