package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/**
 * Loose numbers that belong to no single subsystem: the crash site, hops, the Create winder, interiors, damage,
 * research speed and the console's controls. Read from
 * {@code data/tardis_rb/tardis/tuning/main.json}; every field has a default, so a pack can override just one.
 */
public record Tuning(CrashSite crashSite, Hop hop, Winder winder, Interior interior, Damage damage,
        ResearchSpeed research, ConsoleTuning console, DoorTuning door, SpaceTuning space, FreeFlight flight,
        VortexTuning vortex, Alternator alternator, TimeTravelTuning timeTravel, EngineTuning engine,
        ArchitectTuning architect, EnergyTuning energy) {
    /**
     * Flying through the time vortex (Aaron 2026-11-09: dematerialising flies the box through the vortex dimension,
     * dodging obstacles, instead of the 1.7.10 button minigame). {@code enabled}: off = trips land at once.
     * {@code speed}: blocks per tick the box drifts along the tunnel; {@code radius}: how far from the tunnel's axis it
     * can go; {@code min_length} + {@code length_per_block} x the trip's distance (hops) or {@code jump_length}
     * (jumps to another dimension), capped at {@code max_length}: how long the tunnel is. Obstacles (lightning arcs straight across the tunnel, 1 to {@code arcs_per_section} at a
     * time, {@code arc_thickness} from their line hurts) every {@code obstacle_gap} blocks; a hit costs {@code hit_charge}; the
     * box's health in the tunnel and the crash are {@link VortexDamage} ({@code damage}). {@code bend}: how much the tunnel winds (1 the usual
     * bends, 0 straight; see {@code Vortex.bend}).
     */
    public record VortexTuning(boolean enabled, double speed, double radius, int minLength, double lengthPerBlock,
            int jumpLength, int maxLength, int obstacleGap, double arcThickness, int arcsPerSection, long hitCharge,
            VortexDamage damage, double bend, WormholeTuning wormholes) {
        static final VortexTuning DEFAULT = new VortexTuning(true, 0.7, 11, 160, 0.05, 480, 1200, 24, 0.35, 2, 10,
                VortexDamage.DEFAULT, 1, WormholeTuning.DEFAULT);
        static final Codec<VortexTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(VortexTuning::enabled),
                Codec.DOUBLE.optionalFieldOf("speed", DEFAULT.speed).forGetter(VortexTuning::speed),
                Codec.DOUBLE.optionalFieldOf("radius", DEFAULT.radius).forGetter(VortexTuning::radius),
                Codec.INT.optionalFieldOf("min_length", DEFAULT.minLength).forGetter(VortexTuning::minLength),
                Codec.DOUBLE.optionalFieldOf("length_per_block", DEFAULT.lengthPerBlock)
                        .forGetter(VortexTuning::lengthPerBlock),
                Codec.INT.optionalFieldOf("jump_length", DEFAULT.jumpLength).forGetter(VortexTuning::jumpLength),
                Codec.INT.optionalFieldOf("max_length", DEFAULT.maxLength).forGetter(VortexTuning::maxLength),
                Codec.INT.optionalFieldOf("obstacle_gap", DEFAULT.obstacleGap).forGetter(VortexTuning::obstacleGap),
                Codec.DOUBLE.optionalFieldOf("arc_thickness", DEFAULT.arcThickness).forGetter(VortexTuning::arcThickness),
                Codec.INT.optionalFieldOf("arcs_per_section", DEFAULT.arcsPerSection)
                        .forGetter(VortexTuning::arcsPerSection),
                Codec.LONG.optionalFieldOf("hit_charge", DEFAULT.hitCharge).forGetter(VortexTuning::hitCharge),
                VortexDamage.CODEC.optionalFieldOf("damage", DEFAULT.damage).forGetter(VortexTuning::damage),
                Codec.DOUBLE.optionalFieldOf("bend", DEFAULT.bend).forGetter(VortexTuning::bend),
                WormholeTuning.CODEC.optionalFieldOf("wormholes", DEFAULT.wormholes).forGetter(VortexTuning::wormholes))
                .apply(i, VortexTuning::new));
    }

    /**
     * Wormholes in the time vortex (Aaron 2026-11-09; {@code vortex/Wormholes}). After {@code first} blocks, every
     * {@code gap} blocks along the tunnel there is a {@code chance} of one: a disc (of radius {@code radius} before {@code shape} varies it) that pulls
     * the box toward its middle within {@code range} blocks, at up to {@code pull} blocks/tick² (less the
     * {@code pull_resist} stat, the stabilizers). Coming up to its disc catches the box: controls dead, it falls and keeps
     * going while it is dragged in (at most {@code suck_ticks}), and comes out of a rift, still falling and moving, over a random spot up to {@code spread} blocks from where its course
     * had reached, in the wormhole's dimension (picked by the {@code tardis/wormhole} weights), losing
     * {@code exit_damage} health; it hits the ground with a crater of power {@code exit_crater} (0 = none). With the
     * {@code wormhole_sight} stat (the scanner) at {@code name_level} the monitor names where the next one goes; at
     * {@code see_through_level} they are see-through portals. {@code respect_locks}: no wormhole leads to a
     * dimension whose destination file is still locked (or switched off) for that TARDIS.
     */
    public record WormholeTuning(int first, int gap, double chance, double radius, double pull, double range,
            int spread, int suckTicks, double exitDamage, double exitCrater, double nameLevel, double seeThroughLevel,
            boolean respectLocks, WormholeShape shape) {
        static final WormholeTuning DEFAULT = new WormholeTuning(80, 150, 0.7, 4, 0.1, 28, 400, 40, 5, 0, 1, 2, true,
                WormholeShape.DEFAULT);
        static final Codec<WormholeTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("first", DEFAULT.first).forGetter(WormholeTuning::first),
                Codec.INT.optionalFieldOf("gap", DEFAULT.gap).forGetter(WormholeTuning::gap),
                Codec.DOUBLE.optionalFieldOf("chance", DEFAULT.chance).forGetter(WormholeTuning::chance),
                Codec.DOUBLE.optionalFieldOf("radius", DEFAULT.radius).forGetter(WormholeTuning::radius),
                Codec.DOUBLE.optionalFieldOf("pull", DEFAULT.pull).forGetter(WormholeTuning::pull),
                Codec.DOUBLE.optionalFieldOf("range", DEFAULT.range).forGetter(WormholeTuning::range),
                Codec.INT.optionalFieldOf("spread", DEFAULT.spread).forGetter(WormholeTuning::spread),
                Codec.INT.optionalFieldOf("suck_ticks", DEFAULT.suckTicks).forGetter(WormholeTuning::suckTicks),
                Codec.DOUBLE.optionalFieldOf("exit_damage", DEFAULT.exitDamage).forGetter(WormholeTuning::exitDamage),
                Codec.DOUBLE.optionalFieldOf("exit_crater", DEFAULT.exitCrater).forGetter(WormholeTuning::exitCrater),
                Codec.DOUBLE.optionalFieldOf("name_level", DEFAULT.nameLevel).forGetter(WormholeTuning::nameLevel),
                Codec.DOUBLE.optionalFieldOf("see_through_level", DEFAULT.seeThroughLevel)
                        .forGetter(WormholeTuning::seeThroughLevel),
                Codec.BOOL.optionalFieldOf("respect_locks", DEFAULT.respectLocks).forGetter(WormholeTuning::respectLocks),
                WormholeShape.CODEC.optionalFieldOf("shape", DEFAULT.shape).forGetter(WormholeTuning::shape))
                .apply(i, WormholeTuning::new));
    }

    /**
     * How wormholes vary (Aaron 2026-11-10): each gets a random radius from {@code min_radius} to {@code max_radius}
     * (never so small the box can't fit through), and its pull and pull range are the tuned ones times
     * (radius / {@code radius}) ^ {@code pull_exponent}, so bigger ones pull harder from further. Its face turns from
     * facing the oncoming box by up to {@code max_yaw} degrees left/right and {@code max_pitch} up/down (90 = fully
     * sideways, never away from the box), and never toward the nearer tunnel wall.
     */
    public record WormholeShape(double minRadius, double maxRadius, double pullExponent, double maxYaw,
            double maxPitch) {
        static final WormholeShape DEFAULT = new WormholeShape(2, 7, 1, 90, 90);
        static final Codec<WormholeShape> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("min_radius", DEFAULT.minRadius).forGetter(WormholeShape::minRadius),
                Codec.DOUBLE.optionalFieldOf("max_radius", DEFAULT.maxRadius).forGetter(WormholeShape::maxRadius),
                Codec.DOUBLE.optionalFieldOf("pull_exponent", DEFAULT.pullExponent)
                        .forGetter(WormholeShape::pullExponent),
                Codec.doubleRange(0, 90).optionalFieldOf("max_yaw", DEFAULT.maxYaw).forGetter(WormholeShape::maxYaw),
                Codec.doubleRange(0, 90).optionalFieldOf("max_pitch", DEFAULT.maxPitch)
                        .forGetter(WormholeShape::maxPitch))
                .apply(i, WormholeShape::new));
    }

    /**
     * The box's health and crash landing (Aaron 2026-11-09). The most health it can have is {@code health} plus the
     * {@code health} stat (hull levels; {@code progression/Health}), and it lasts between trips. Hitting
     * a lightning arc costs {@code arc}, bumping the tunnel wall {@code wall}. Each point lost adds
     * {@code drift_per_damage} blocks of inaccuracy: how far off its course line the box lands. At 0 it crash lands:
     * it falls through the clouds and appears {@code crash_height} blocks over the spot that far along the line,
     * thrusters off, flying down at an angle at {@code crash_speed} (blocks per tick across), and hits the ground
     * with an explosion of power {@code crater} (0: no crater). It is left with {@code after_crash} health.
     */
    public record VortexDamage(double health, double arc, double wall, double driftPerDamage, int crashHeight,
            double crashSpeed, double crater, double afterCrash) {
        static final VortexDamage DEFAULT = new VortexDamage(50, 20, 5, 0.3, 40, 0.5, 3, 10);
        static final Codec<VortexDamage> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("health", DEFAULT.health).forGetter(VortexDamage::health),
                Codec.DOUBLE.optionalFieldOf("arc", DEFAULT.arc).forGetter(VortexDamage::arc),
                Codec.DOUBLE.optionalFieldOf("wall", DEFAULT.wall).forGetter(VortexDamage::wall),
                Codec.DOUBLE.optionalFieldOf("drift_per_damage", DEFAULT.driftPerDamage)
                        .forGetter(VortexDamage::driftPerDamage),
                Codec.intRange(0, 256).optionalFieldOf("crash_height", DEFAULT.crashHeight)
                        .forGetter(VortexDamage::crashHeight),
                Codec.DOUBLE.optionalFieldOf("crash_speed", DEFAULT.crashSpeed).forGetter(VortexDamage::crashSpeed),
                Codec.DOUBLE.optionalFieldOf("crater", DEFAULT.crater).forGetter(VortexDamage::crater),
                Codec.DOUBLE.optionalFieldOf("after_crash", DEFAULT.afterCrash).forGetter(VortexDamage::afterCrash))
                .apply(i, VortexDamage::new));
    }

    /**
     * The exterior as a loose box ({@code entity/TardisBody}, docs/free-flight-plan.md): {@code gravity} per tick
     * with the thrusters off, {@code drag} in the air and {@code ground_friction} per tick, {@code hover_damping} (how
     * much motion is kept per tick while the thrusters hold it), and where turning it back into a block may land:
     * within {@code landing_radius} blocks across and {@code landing_height} up or down of the box. Piloting:
     * {@code acceleration} and {@code max_speed} across (blocks per tick), {@code vertical_speed} for up/down,
     * {@code boost} (sprint multiplies the top speed), {@code spin} (degrees per tick the model turns while flown).
     */
    public record FreeFlight(double gravity, double drag, double groundFriction, double hoverDamping, int landingRadius,
            int landingHeight, Piloting piloting, Shock shock, Energy energy) {
        static final FreeFlight DEFAULT = new FreeFlight(0.08, 0.98, 0.6, 0.8, 2, 4, Piloting.DEFAULT, Shock.DEFAULT,
                Energy.DEFAULT);
        static final Codec<FreeFlight> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("gravity", DEFAULT.gravity).forGetter(FreeFlight::gravity),
                Codec.DOUBLE.optionalFieldOf("drag", DEFAULT.drag).forGetter(FreeFlight::drag),
                Codec.DOUBLE.optionalFieldOf("ground_friction", DEFAULT.groundFriction)
                        .forGetter(FreeFlight::groundFriction),
                Codec.DOUBLE.optionalFieldOf("hover_damping", DEFAULT.hoverDamping).forGetter(FreeFlight::hoverDamping),
                Codec.INT.optionalFieldOf("landing_radius", DEFAULT.landingRadius).forGetter(FreeFlight::landingRadius),
                Codec.INT.optionalFieldOf("landing_height", DEFAULT.landingHeight).forGetter(FreeFlight::landingHeight),
                Piloting.CODEC.optionalFieldOf("piloting", Piloting.DEFAULT).forGetter(FreeFlight::piloting),
                Shock.CODEC.optionalFieldOf("shock", Shock.DEFAULT).forGetter(FreeFlight::shock),
                Energy.CODEC.optionalFieldOf("energy", Energy.DEFAULT).forGetter(FreeFlight::energy))
                .apply(i, FreeFlight::new));
    }

    /**
     * Flying the box costs charge (Aaron 2026-11-19): {@code per_second} while piloted on the thrusters, plus
     * {@code boost_per_second} while boosting (going faster than {@code boost_over} x the top speed). Out of charge it
     * still flies, at {@code empty_speed} x the speed and without boost, and each tick with {@code drift_chance} a
     * {@code drift_push} (blocks per tick) shoves it a random way. {@code camera_height}: where the pilot's camera sits
     * over the block when the box is set down while piloting.
     */
    public record Energy(long perSecond, long boostPerSecond, double boostOver, double emptySpeed, double driftChance,
            double driftPush, double cameraHeight) {
        static final Energy DEFAULT = new Energy(1, 4, 1.1, 0.35, 0.02, 0.25, 2.6);
        static final Codec<Energy> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("per_second", DEFAULT.perSecond).forGetter(Energy::perSecond),
                Codec.LONG.optionalFieldOf("boost_per_second", DEFAULT.boostPerSecond).forGetter(Energy::boostPerSecond),
                Codec.DOUBLE.optionalFieldOf("boost_over", DEFAULT.boostOver).forGetter(Energy::boostOver),
                Codec.DOUBLE.optionalFieldOf("empty_speed", DEFAULT.emptySpeed).forGetter(Energy::emptySpeed),
                Codec.DOUBLE.optionalFieldOf("drift_chance", DEFAULT.driftChance).forGetter(Energy::driftChance),
                Codec.DOUBLE.optionalFieldOf("drift_push", DEFAULT.driftPush).forGetter(Energy::driftPush),
                Codec.DOUBLE.optionalFieldOf("camera_height", DEFAULT.cameraHeight).forGetter(Energy::cameraHeight))
                .apply(i, Energy::new));
    }

    /**
     * The electric shock when the loose box is hit (a lightning arc, the vortex wall, an attack; Aaron 2026-11-09):
     * {@code ticks} how long the lightning crawls over it, {@code bounce} how hard it is knocked away (blocks per
     * tick), {@code wobble} how far it rocks (degrees, dying away), {@code arcs} how many arcs hug it at once.
     */
    public record Shock(int ticks, double bounce, double wobble, int arcs) {
        static final Shock DEFAULT = new Shock(24, 0.45, 20, 7);
        static final Codec<Shock> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 200).optionalFieldOf("ticks", DEFAULT.ticks).forGetter(Shock::ticks),
                Codec.DOUBLE.optionalFieldOf("bounce", DEFAULT.bounce).forGetter(Shock::bounce),
                Codec.DOUBLE.optionalFieldOf("wobble", DEFAULT.wobble).forGetter(Shock::wobble),
                Codec.intRange(0, 32).optionalFieldOf("arcs", DEFAULT.arcs).forGetter(Shock::arcs))
                .apply(i, Shock::new));
    }

    public record Piloting(double acceleration, double maxSpeed, double verticalSpeed, double boost, double spin) {
        static final Piloting DEFAULT = new Piloting(0.06, 0.8, 0.35, 2.0, 4.0);
        static final Codec<Piloting> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("acceleration", DEFAULT.acceleration).forGetter(Piloting::acceleration),
                Codec.DOUBLE.optionalFieldOf("max_speed", DEFAULT.maxSpeed).forGetter(Piloting::maxSpeed),
                Codec.DOUBLE.optionalFieldOf("vertical_speed", DEFAULT.verticalSpeed).forGetter(Piloting::verticalSpeed),
                Codec.DOUBLE.optionalFieldOf("boost", DEFAULT.boost).forGetter(Piloting::boost),
                Codec.DOUBLE.optionalFieldOf("spin", DEFAULT.spin).forGetter(Piloting::spin))
                .apply(i, Piloting::new));
    }

    /** The wreck made once at the start dimension's spawn. {@code offset}: blocks east of the spawn point. */
    public record CrashSite(boolean enabled, int offset, String name, long startCharge) {
        static final CrashSite DEFAULT = new CrashSite(true, 8, "The Wreck", 0);
        static final Codec<CrashSite> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(CrashSite::enabled),
                Codec.INT.optionalFieldOf("offset", DEFAULT.offset).forGetter(CrashSite::offset),
                Codec.STRING.optionalFieldOf("name", DEFAULT.name).forGetter(CrashSite::name),
                Codec.LONG.optionalFieldOf("start_charge", DEFAULT.startCharge).forGetter(CrashSite::startCharge))
                .apply(i, CrashSite::new));
    }

    /**
     * Short hops in one dimension. Cost = max({@code min_charge}, distance x {@code charge_per_block}). The landing
     * search looks {@code landing_radius} blocks sideways and {@code landing_height} up and down for a dry, safe spot.
     */
    public record Hop(double chargePerBlock, long minCharge, int landingRadius, int landingHeight,
            int materialiseTicks) {
        static final Hop DEFAULT = new Hop(0.5, 5, 8, 24, 200);
        static final Codec<Hop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("charge_per_block", DEFAULT.chargePerBlock).forGetter(Hop::chargePerBlock),
                Codec.LONG.optionalFieldOf("min_charge", DEFAULT.minCharge).forGetter(Hop::minCharge),
                Codec.INT.optionalFieldOf("landing_radius", DEFAULT.landingRadius).forGetter(Hop::landingRadius),
                Codec.INT.optionalFieldOf("landing_height", DEFAULT.landingHeight).forGetter(Hop::landingHeight),
                // the (de)materialise fade, in ticks (Aaron 2026-11-16)
                Codec.INT.optionalFieldOf("materialise_ticks", DEFAULT.materialiseTicks)
                        .forGetter(Hop::materialiseTicks))
                .apply(i, Hop::new));
    }

    /**
     * The Create winder: charge per second = |RPM| x {@code charge_per_rpm_second}; {@code stress} is its stress
     * impact per RPM. It feeds the TARDIS whose exterior is within {@code link_range} blocks, or whose interior it is in.
     */
    public record Winder(double chargePerRpmSecond, double stress, int linkRange) {
        static final Winder DEFAULT = new Winder(0.05, 4.0, 2);
        static final Codec<Winder> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("charge_per_rpm_second", DEFAULT.chargePerRpmSecond)
                        .forGetter(Winder::chargePerRpmSecond),
                Codec.DOUBLE.optionalFieldOf("stress", DEFAULT.stress).forGetter(Winder::stress),
                Codec.INT.optionalFieldOf("link_range", DEFAULT.linkRange).forGetter(Winder::linkRange))
                .apply(i, Winder::new));
    }

    /**
     * Interiors in the shared dimension: plot n's origin is x = n x {@code plot_spacing}, z = 0, y = {@code floor_y}, the
     * floor in front of the console (Aaron 2026-11-04: the Capaldi console room). {@code room} is the console room's
     * structure template, placed with its corner at {@code room_offset} from the origin; {@code console} is where its
     * console stands and {@code spawn} where players appear. Added rooms grow out from the open ends of the room's
     * hallways ({@code room_anchors}, taken in turn), {@code room_step} blocks deeper each time, joined by an opening
     * the size of the hallway. (The repair basement is gone, Aaron 2026-11-04: the lower deck will take its place.)
     */
    public record Interior(int plotSpacing, int floorY, ResourceLocation room, BlockPos roomOffset, BlockPos console,
            BlockPos spawn, int roomStep, List<Anchor> roomAnchors, boolean consoleShell, boolean protectBuilt,
            Hull hull, RegenTuning regenerator, List<InteriorVersion> versions, ResourceLocation baseTheme) {
        static final Interior DEFAULT = new Interior(1024, 64,
                ResourceLocation.fromNamespaceAndPath("tardis_rb", "interior/console_room_capaldi"),
                new BlockPos(-15, -4, -15), BlockPos.ZERO, new BlockPos(0, 0, 6), 9,
                List.of(new Anchor(new BlockPos(-1, -3, -15), new BlockPos(2, -1, -15), Direction.NORTH),
                        new Anchor(new BlockPos(15, -3, -3), new BlockPos(15, -1, 0), Direction.EAST),
                        new Anchor(new BlockPos(-15, -3, -3), new BlockPos(-15, -1, 0), Direction.WEST)), true, false,
                Hull.DEFAULT, RegenTuning.DEFAULT, InteriorVersion.DEFAULTS,
                ResourceLocation.fromNamespaceAndPath("tardis_rb", "standard"));
        static final Codec<Interior> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(64, 1 << 16).optionalFieldOf("plot_spacing", DEFAULT.plotSpacing)
                        .forGetter(Interior::plotSpacing),
                Codec.INT.optionalFieldOf("floor_y", DEFAULT.floorY).forGetter(Interior::floorY),
                ResourceLocation.CODEC.optionalFieldOf("room", DEFAULT.room).forGetter(Interior::room),
                BlockPos.CODEC.optionalFieldOf("room_offset", DEFAULT.roomOffset).forGetter(Interior::roomOffset),
                BlockPos.CODEC.optionalFieldOf("console", DEFAULT.console).forGetter(Interior::console),
                BlockPos.CODEC.optionalFieldOf("spawn", DEFAULT.spawn).forGetter(Interior::spawn),
                Codec.intRange(1, 256).optionalFieldOf("room_step", DEFAULT.roomStep).forGetter(Interior::roomStep),
                Anchor.CODEC.listOf().optionalFieldOf("room_anchors", DEFAULT.roomAnchors)
                        .forGetter(Interior::roomAnchors),
                // whether the console draws the Capaldi room's arches and ceiling rings round it (2026-12-09: the
                // Create room has its own girders and ceiling, console_room_create, so it turns them off)
                Codec.BOOL.optionalFieldOf("console_shell", DEFAULT.consoleShell).forGetter(Interior::consoleShell),
                // whether the blocks the rooms were built with can't be broken (Kayla 2026-12-09, against looting;
                // interior/Protection)
                Codec.BOOL.optionalFieldOf("protect_built", DEFAULT.protectBuilt).forGetter(Interior::protectBuilt),
                // what shells, spur corridors and service ducts are built from (docs/plans/engine-room-and-rooms.md)
                Hull.CODEC.optionalFieldOf("hull", DEFAULT.hull).forGetter(Interior::hull),
                // rebuilding an interior in place round the players' own blocks (Kayla 2026-12-10, interior/Regenerator)
                RegenTuning.CODEC.optionalFieldOf("regenerator", DEFAULT.regenerator)
                        .forGetter(Interior::regenerator),
                // the console room versions the Regenerator rebuilds into (Kayla 2026-12-10: original, broken, create)
                InteriorVersion.CODEC.listOf().optionalFieldOf("versions", DEFAULT.versions)
                        .forGetter(Interior::versions),
                // the room theme templates and the hull are built in: its block slots are what other themes swap
                // (Kayla 2026-12-17, tardis/theme, interior/Themes)
                ResourceLocation.CODEC.optionalFieldOf("base_theme", DEFAULT.baseTheme)
                        .forGetter(Interior::baseTheme))
                .apply(i, Interior::new));

        /**
         * The open end of a hallway rooms grow from: its last cells ({@code min} to {@code max}, from the origin) and
         * the way it leads ({@code facing}).
         */
        public record Anchor(BlockPos min, BlockPos max, Direction facing) {
            static final Codec<Anchor> CODEC = RecordCodecBuilder.create(i -> i.group(
                    BlockPos.CODEC.fieldOf("min").forGetter(Anchor::min),
                    BlockPos.CODEC.fieldOf("max").forGetter(Anchor::max),
                    Direction.CODEC.fieldOf("facing").forGetter(Anchor::facing))
                    .apply(i, Anchor::new));
        }
    }

    /**
     * Damage from the world: an explosion within {@code explosion_radius} blocks of the police box knocks
     * {@code explosion_subsystem} down {@code explosion_levels} levels (0 = explosions do nothing).
     */
    public record Damage(ResourceLocation explosionSubsystem, int explosionLevels, double explosionRadius) {
        static final Damage DEFAULT = new Damage(ResourceLocation.fromNamespaceAndPath("tardis_rb", "hull"), 1, 4.0);
        static final Codec<Damage> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("explosion_subsystem", DEFAULT.explosionSubsystem)
                        .forGetter(Damage::explosionSubsystem),
                Codec.INT.optionalFieldOf("explosion_levels", DEFAULT.explosionLevels).forGetter(Damage::explosionLevels),
                Codec.DOUBLE.optionalFieldOf("explosion_radius", DEFAULT.explosionRadius)
                        .forGetter(Damage::explosionRadius))
                .apply(i, Damage::new));
    }

    /**
     * Researchers (colonists, through the shared API) working for the crew: each one makes running research go
     * {@code speed_per_researcher} times faster on top of normal, counting at most {@code max_researchers}.
     */
    public record ResearchSpeed(double speedPerResearcher, int maxResearchers) {
        static final ResearchSpeed DEFAULT = new ResearchSpeed(0.5, 4);
        static final Codec<ResearchSpeed> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("speed_per_researcher", DEFAULT.speedPerResearcher)
                        .forGetter(ResearchSpeed::speedPerResearcher),
                Codec.INT.optionalFieldOf("max_researchers", DEFAULT.maxResearchers)
                        .forGetter(ResearchSpeed::maxResearchers))
                .apply(i, ResearchSpeed::new));
    }

    /**
     * The console: {@code steps} are the sizes the step dial picks from for the coordinate buttons; {@code style} the
     * interior style every part takes when no style resolver answers ({@code console/ConsoleStyles}).
     */
    public record ConsoleTuning(List<Integer> steps, Coordinates coordinates, TimeTuning time, String style) {
        static final ConsoleTuning DEFAULT = new ConsoleTuning(List.of(1, 10, 100), Coordinates.DEFAULT,
                TimeTuning.DEFAULT, "tardis_rb:create");
        static final Codec<ConsoleTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 1 << 20).listOf().optionalFieldOf("steps", DEFAULT.steps)
                        .forGetter(ConsoleTuning::steps),
                Coordinates.CODEC.optionalFieldOf("coordinates", Coordinates.DEFAULT)
                        .forGetter(ConsoleTuning::coordinates),
                TimeTuning.CODEC.optionalFieldOf("time", TimeTuning.DEFAULT).forGetter(ConsoleTuning::time),
                Codec.STRING.optionalFieldOf("style", DEFAULT.style).forGetter(ConsoleTuning::style))
                .apply(i, ConsoleTuning::new));
    }

    /**
     * One unit the time controls count in: its name on the monitor and how long it is. With {@code clock} false,
     * {@code ticks} game ticks (1200 = a real minute); with {@code clock} true, that much of the world's clock (1000 = an
     * hour of the day, 24000 = a day), however many game ticks the days really last (Middle-earth's are 48000, and
     * may change with the seasons): "3 days ago" is three dawns back.
     */
    public record TimeUnit(String name, long ticks, boolean clock) {
        public TimeUnit(String name, long ticks) {
            this(name, ticks, false);
        }

        static final Codec<TimeUnit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(TimeUnit::name),
                Codec.LONG.fieldOf("ticks").forGetter(TimeUnit::ticks),
                Codec.BOOL.optionalFieldOf("clock", false).forGetter(TimeUnit::clock))
                .apply(i, TimeUnit::new));
    }

    /**
     * The target-time controls (Aaron, 2026-11-08: "12 minutes from the beginning of time, or 12 minutes ago"):
     * {@code digits} number drums (0-9 each, the first is the highest), counted in one of {@code units} (the unit dial).
     */
    public record TimeTuning(int digits, List<TimeUnit> units) {
        static final TimeTuning DEFAULT = new TimeTuning(3, List.of(new TimeUnit("minutes", 1200),
                new TimeUnit("hours", 1000, true), new TimeUnit("days", 24_000, true),
                new TimeUnit("years", 8_760_000, true)));
        static final Codec<TimeTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 9).optionalFieldOf("digits", DEFAULT.digits).forGetter(TimeTuning::digits),
                TimeUnit.CODEC.listOf().optionalFieldOf("units", DEFAULT.units).forGetter(TimeTuning::units))
                .apply(i, TimeTuning::new));
    }

    /**
     * One coordinate control (after the 1.7.10 console): its range ({@code cycle}: goes round instead of stopping);
     * it adds value x {@code times}, or value x {@code times} x {@code base}^(slot {@code power}'s value + 1) when it
     * has a power slot (-1 = none).
     */
    public record Slot(int min, int max, boolean cycle, int times, int base, int power) {
        static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("min").forGetter(Slot::min),
                Codec.INT.fieldOf("max").forGetter(Slot::max),
                Codec.BOOL.optionalFieldOf("cycle", false).forGetter(Slot::cycle),
                Codec.INT.optionalFieldOf("times", 1).forGetter(Slot::times),
                Codec.INT.optionalFieldOf("base", 1).forGetter(Slot::base),
                Codec.INT.optionalFieldOf("power", -1).forGetter(Slot::power))
                .apply(i, Slot::new));

        static Slot lever(int times, int base, int power) {
            return new Slot(-6, 6, false, times, base, power);
        }
    }

    /**
     * The console's coordinate controls: the X and Z slots ({@code xz}, the same for both), the Y digits ({@code y},
     * plus {@code y_offset}), and how many memory slots there are.
     */
    public record Coordinates(List<Slot> xz, List<Slot> y, int yOffset, int memorySlots) {
        static final Coordinates DEFAULT = new Coordinates(
                List.of(Slot.lever(1, 4, 4), Slot.lever(1, 2, 5), Slot.lever(6, 1, -1), Slot.lever(1, 1, -1),
                        new Slot(0, 7, true, 0, 1, -1), new Slot(0, 7, true, 0, 1, -1), Slot.lever(71, 1, -1)),
                List.of(new Slot(0, 3, false, 64, 1, -1), new Slot(0, 3, false, 16, 1, -1),
                        new Slot(0, 3, false, 4, 1, -1), new Slot(0, 3, false, 1, 1, -1)),
                -64, 20);
        static final Codec<Coordinates> CODEC = RecordCodecBuilder.create(i -> i.group(
                Slot.CODEC.listOf().optionalFieldOf("xz", DEFAULT.xz).forGetter(Coordinates::xz),
                Slot.CODEC.listOf().optionalFieldOf("y", DEFAULT.y).forGetter(Coordinates::y),
                Codec.INT.optionalFieldOf("y_offset", DEFAULT.yOffset).forGetter(Coordinates::yOffset),
                Codec.intRange(0, 64).optionalFieldOf("memory_slots", DEFAULT.memorySlots)
                        .forGetter(Coordinates::memorySlots))
                .apply(i, Coordinates::new));
    }

    /**
     * The see-through door (Immersive Portals): the interior door's lower block ({@code interior_door}, from the console
     * room's corner) and the way it faces into the room ({@code interior_facing}); the opening's {@code width} and
     * {@code height}; and how far in front of each door face the portal plane stands ({@code offset}; negative is
     * inside the block: the open door is a hollow shell with a 1 px frame, and the portal sits just behind the frame,
     * in line with the doorway, Aaron 2026-11-03); {@code bottom}: how high above the door block's floor the opening
     * starts. The opening matches the police box model's doorway (0.75 x 1.625 from 0.125 up, the doors' outer face
     * 1 px in), so no portal shows past the frame at steep angles (Aaron 2026-11-04); {@code close_ticks}: how long the doors take to swing shut before
     * the portals go (match the model's {@code door_swing.ticks}, Aaron 2026-11-04).
     */
    public record DoorTuning(BlockPos interiorDoor, Direction interiorFacing, double width, double height,
            double offset, double bottom, int closeTicks, Windows windows) {
        static final DoorTuning DEFAULT = new DoorTuning(new BlockPos(0, 0, 8), Direction.NORTH, 0.75, 1.625, -0.0625,
                0.125, 8, Windows.DEFAULT);
        static final Codec<DoorTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.optionalFieldOf("interior_door", DEFAULT.interiorDoor).forGetter(DoorTuning::interiorDoor),
                Direction.CODEC.optionalFieldOf("interior_facing", DEFAULT.interiorFacing)
                        .forGetter(DoorTuning::interiorFacing),
                Codec.doubleRange(0.1, 4).optionalFieldOf("width", DEFAULT.width).forGetter(DoorTuning::width),
                Codec.doubleRange(0.1, 4).optionalFieldOf("height", DEFAULT.height).forGetter(DoorTuning::height),
                Codec.doubleRange(-0.5, 0.5).optionalFieldOf("offset", DEFAULT.offset).forGetter(DoorTuning::offset),
                Codec.doubleRange(0, 1).optionalFieldOf("bottom", DEFAULT.bottom).forGetter(DoorTuning::bottom),
                Codec.intRange(0, 200).optionalFieldOf("close_ticks", DEFAULT.closeTicks)
                        .forGetter(DoorTuning::closeTicks),
                Windows.CODEC.optionalFieldOf("windows", DEFAULT.windows).forGetter(DoorTuning::windows))
                .apply(i, DoorTuning::new));

        /**
         * Exterior windows (Kayla 2026-12-09, door/Windows): while the box stands landed, every {@code exterior_window}
         * in the console room (at most {@code max}) shows the world outside the box on the matching side, from
         * {@code height} above the box's floor and {@code out} from its middle; the box has two windows a side, so a
         * window left or right of its wall's middle looks out from {@code spread} to that side. The view fills the
         * picture but for a {@code frame} (blocks) round it, set {@code depth} into the block. Checked every
         * {@code check_ticks}. Off unless {@code enabled}.
         */
        public record Windows(boolean enabled, double height, double out, double spread, double frame, double depth,
                int max, int checkTicks) {
            static final Windows DEFAULT = new Windows(false, 1.9, 0.55, 0.25, 0.125, 0.1875, 16, 20);
            static final Codec<Windows> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(Windows::enabled),
                    Codec.doubleRange(0, 4).optionalFieldOf("height", DEFAULT.height).forGetter(Windows::height),
                    Codec.doubleRange(0, 4).optionalFieldOf("out", DEFAULT.out).forGetter(Windows::out),
                    Codec.doubleRange(0, 2).optionalFieldOf("spread", DEFAULT.spread).forGetter(Windows::spread),
                    Codec.doubleRange(0, 1).optionalFieldOf("frame", DEFAULT.frame).forGetter(Windows::frame),
                    Codec.doubleRange(0, 1).optionalFieldOf("depth", DEFAULT.depth).forGetter(Windows::depth),
                    Codec.intRange(0, 256).optionalFieldOf("max", DEFAULT.max).forGetter(Windows::max),
                    Codec.intRange(1, 1200).optionalFieldOf("check_ticks", DEFAULT.checkTicks)
                            .forGetter(Windows::checkTicks))
                    .apply(i, Windows::new));
        }
    }

    /**
     * Space: {@code gravity} is the share of normal gravity in space dimensions (0.15 = 15%); sky links are checked
     * every {@code check_ticks}; coming down from space you fall slowly for {@code landing_slow_fall} seconds. Seam
     * portals (see-through planet edges) are put up for players within {@code seam_view} blocks of an edge, in pieces
     * {@code seam_segment} blocks long, and taken down {@code seam_linger} ticks after nobody needs them. Globe maps of
     * planets without a picture are sampled for at most {@code map_budget_ms} milliseconds a tick.
     */
    public record SpaceTuning(double gravity, int checkTicks, int landingSlowFall, int seamView, int seamSegment,
            int seamLinger, double mapBudgetMs, Motion motion, Chunks chunks, Stations stations) {
        public static final SpaceTuning DEFAULT = new SpaceTuning(0.15, 5, 30, 160, 64, 200, 2.0, Motion.DEFAULT,
                Chunks.DEFAULT, Stations.DEFAULT);
        public static final Codec<SpaceTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).optionalFieldOf("gravity", DEFAULT.gravity).forGetter(SpaceTuning::gravity),
                Codec.intRange(1, 200).optionalFieldOf("check_ticks", DEFAULT.checkTicks)
                        .forGetter(SpaceTuning::checkTicks),
                Codec.intRange(0, 600).optionalFieldOf("landing_slow_fall", DEFAULT.landingSlowFall)
                        .forGetter(SpaceTuning::landingSlowFall),
                Codec.intRange(0, 1024).optionalFieldOf("seam_view", DEFAULT.seamView)
                        .forGetter(SpaceTuning::seamView),
                Codec.intRange(16, 1024).optionalFieldOf("seam_segment", DEFAULT.seamSegment)
                        .forGetter(SpaceTuning::seamSegment),
                Codec.intRange(0, 72000).optionalFieldOf("seam_linger", DEFAULT.seamLinger)
                        .forGetter(SpaceTuning::seamLinger),
                Codec.doubleRange(0, 50).optionalFieldOf("map_budget_ms", DEFAULT.mapBudgetMs)
                        .forGetter(SpaceTuning::mapBudgetMs),
                Motion.CODEC.optionalFieldOf("motion", Motion.DEFAULT).forGetter(SpaceTuning::motion),
                Chunks.CODEC.optionalFieldOf("chunks", Chunks.DEFAULT).forGetter(SpaceTuning::chunks),
                Stations.CODEC.optionalFieldOf("stations", Stations.DEFAULT).forGetter(SpaceTuning::stations))
                .apply(i, SpaceTuning::new));
    }

    /**
     * Space stations are Create: Aeronautics (Sable) ships (Aaron 2026-11-15; compat/sable). Standing on or in one, a
     * player's down is the ship's own down, at {@code deck_gravity} times normal gravity (1.0).
     */
    public record Stations(double deckGravity) {
        public static final Stations DEFAULT = new Stations(1.0);
        public static final Codec<Stations> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 10).optionalFieldOf("deck_gravity", DEFAULT.deckGravity)
                        .forGetter(Stations::deckGravity))
                .apply(i, Stations::new));
    }

    /**
     * Sparse space ({@code space/SpaceContent}, Aaron 2026-11-15: almost all of space is empty, so only store and load
     * where something is). With {@code sparse} on, space chunks that hold nothing are never saved, and players there
     * load no chunks the vanilla way: only those within {@code near_radius} of a player who isn't flying fast (to
     * build, mine and fight in; ticking), and chunks that hold something within view distance (ticking within
     * simulation distance).
     */
    public record Chunks(boolean sparse, int nearRadius) {
        public static final Chunks DEFAULT = new Chunks(true, 3);
        public static final Codec<Chunks> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("sparse", DEFAULT.sparse).forGetter(Chunks::sparse),
                Codec.intRange(0, 16).optionalFieldOf("near_radius", DEFAULT.nearRadius)
                        .forGetter(Chunks::nearRadius))
                .apply(i, Chunks::new));
    }

    /**
     * Moving in space ({@code space/Orbits}). Gravity over a planet is {@code gravity} (share of normal) just above the
     * clouds and falls with the square of the distance from the planet's centre. Going sideways at
     * {@code orbit_speed} (blocks a tick in space, at the layer floor; slower higher up, as real orbits are) cancels it:
     * you orbit. Without air there is no drag ({@code drag_free}); jump and sneak push up and down by {@code thrust};
     * sprint + forward in the air speeds you along your look by {@code boost} a tick, sprint + back slows you by as
     * much (Aaron 2026-11-04: navigate space faster); nothing goes faster than {@code max_speed} blocks a tick (the
     * server's "moved too quickly" check is off for players in space, whose levels are empty). Floating in
     * a solar system, a player's view and body lean to the true pull ({@code free_tilt}), turning {@code tilt_speed}
     * of the way each tick; standing on blocks they stay six-way. A player faster than {@code chunk_skip_speed}
     * blocks a tick loads no chunks until slower than half that ({@code space/SpaceChunks}; 0 = always load).
     * In a solar system only one body pulls at a time, the focus (Aaron 2026-11-15, for performance): the nearest ball
     * within {@code focus_range} times its entry radius, else the sun ({@code StarSystem#focus}).
     * Aeronautics ships (compat/sable, Sable loaded): {@code ship_align} turns a ship's up toward the focus away from its
     * centre, as a spring ({@code ship_align_strength}, rad/s² per radian) with damping ({@code ship_align_damping}, per
     * second); the defaults (9, 6) are critically damped and settle in about 1.5 seconds. Yaw stays free.
     * Outer Wilds style (Aaron 2026-11-15): a body pulls only inside its gravity radius, fading over the outer
     * {@code gravity_edge} share; floating, a player turns freely in all three axes (mouse, roll keys) and {@code air_thrust}
     * (blocks a tick per tick) pushes along their own forward, right and up; their frame only eases upright on the
     * ground or a deck, while holding the align key, or within {@code auto_align_altitude} blocks over a surface. The roll keys turn {@code roll_speed} degrees a tick.
     */
    public record Motion(double orbitSpeed, double thrust, double maxSpeed, boolean dragFree, boolean freeTilt,
            double tiltSpeed, double boost, double chunkSkipSpeed, double focusRange, boolean shipAlign,
            double shipAlignStrength, double shipAlignDamping, double gravityEdge, double airThrust,
            double autoAlignAltitude, double rollSpeed) {
        public static final Motion DEFAULT =
                new Motion(2.5, 0.02, 40.0, true, true, 0.12, 0.25, 4.0, 6.0, true, 9.0, 6.0, 0.1, 0.01, 24.0, 3.0);
        public static final Codec<Motion> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 64).optionalFieldOf("orbit_speed", DEFAULT.orbitSpeed)
                        .forGetter(Motion::orbitSpeed),
                Codec.doubleRange(0, 1).optionalFieldOf("thrust", DEFAULT.thrust).forGetter(Motion::thrust),
                Codec.doubleRange(0.1, 200).optionalFieldOf("max_speed", DEFAULT.maxSpeed).forGetter(Motion::maxSpeed),
                Codec.BOOL.optionalFieldOf("drag_free", DEFAULT.dragFree).forGetter(Motion::dragFree),
                Codec.BOOL.optionalFieldOf("free_tilt", DEFAULT.freeTilt).forGetter(Motion::freeTilt),
                Codec.doubleRange(0.01, 1).optionalFieldOf("tilt_speed", DEFAULT.tiltSpeed)
                        .forGetter(Motion::tiltSpeed),
                Codec.doubleRange(0, 10).optionalFieldOf("boost", DEFAULT.boost).forGetter(Motion::boost),
                Codec.doubleRange(0, 200).optionalFieldOf("chunk_skip_speed", DEFAULT.chunkSkipSpeed)
                        .forGetter(Motion::chunkSkipSpeed),
                Codec.doubleRange(1, 1000).optionalFieldOf("focus_range", DEFAULT.focusRange)
                        .forGetter(Motion::focusRange),
                Codec.BOOL.optionalFieldOf("ship_align", DEFAULT.shipAlign).forGetter(Motion::shipAlign),
                Codec.doubleRange(0, 100).optionalFieldOf("ship_align_strength", DEFAULT.shipAlignStrength)
                        .forGetter(Motion::shipAlignStrength),
                Codec.doubleRange(0, 100).optionalFieldOf("ship_align_damping", DEFAULT.shipAlignDamping)
                        .forGetter(Motion::shipAlignDamping),
                Codec.doubleRange(0, 1).optionalFieldOf("gravity_edge", DEFAULT.gravityEdge)
                        .forGetter(Motion::gravityEdge),
                Codec.doubleRange(0, 1).optionalFieldOf("air_thrust", DEFAULT.airThrust).forGetter(Motion::airThrust),
                Codec.doubleRange(0, 1000).optionalFieldOf("auto_align_altitude", DEFAULT.autoAlignAltitude)
                        .forGetter(Motion::autoAlignAltitude),
                Codec.doubleRange(0, 45).optionalFieldOf("roll_speed", DEFAULT.rollSpeed)
                        .forGetter(Motion::rollSpeed))
                .apply(i, Motion::new));
    }

    public static final Tuning DEFAULT = new Tuning(CrashSite.DEFAULT, Hop.DEFAULT, Winder.DEFAULT, Interior.DEFAULT,
            Damage.DEFAULT, ResearchSpeed.DEFAULT, ConsoleTuning.DEFAULT, DoorTuning.DEFAULT, SpaceTuning.DEFAULT,
            FreeFlight.DEFAULT, VortexTuning.DEFAULT, Alternator.DEFAULT, TimeTravelTuning.DEFAULT, EngineTuning.DEFAULT,
            ArchitectTuning.DEFAULT, EnergyTuning.DEFAULT);

    public static final Codec<Tuning> CODEC = RecordCodecBuilder.create(i -> i.group(
            CrashSite.CODEC.optionalFieldOf("crash_site", CrashSite.DEFAULT).forGetter(Tuning::crashSite),
            Hop.CODEC.optionalFieldOf("hop", Hop.DEFAULT).forGetter(Tuning::hop),
            Winder.CODEC.optionalFieldOf("winder", Winder.DEFAULT).forGetter(Tuning::winder),
            Interior.CODEC.optionalFieldOf("interior", Interior.DEFAULT).forGetter(Tuning::interior),
            Damage.CODEC.optionalFieldOf("damage", Damage.DEFAULT).forGetter(Tuning::damage),
            ResearchSpeed.CODEC.optionalFieldOf("research", ResearchSpeed.DEFAULT).forGetter(Tuning::research),
            ConsoleTuning.CODEC.optionalFieldOf("console", ConsoleTuning.DEFAULT).forGetter(Tuning::console),
            DoorTuning.CODEC.optionalFieldOf("door", DoorTuning.DEFAULT).forGetter(Tuning::door),
            SpaceTuning.CODEC.optionalFieldOf("space", SpaceTuning.DEFAULT).forGetter(Tuning::space),
            FreeFlight.CODEC.optionalFieldOf("flight", FreeFlight.DEFAULT).forGetter(Tuning::flight),
            VortexTuning.CODEC.optionalFieldOf("vortex", VortexTuning.DEFAULT).forGetter(Tuning::vortex),
            Alternator.CODEC.optionalFieldOf("alternator", Alternator.DEFAULT).forGetter(Tuning::alternator),
            TimeTravelTuning.CODEC.optionalFieldOf("time_travel", TimeTravelTuning.DEFAULT)
                    .forGetter(Tuning::timeTravel),
            EngineTuning.CODEC.optionalFieldOf("engine", EngineTuning.DEFAULT).forGetter(Tuning::engine),
            ArchitectTuning.CODEC.optionalFieldOf("architect", ArchitectTuning.DEFAULT).forGetter(Tuning::architect),
            EnergyTuning.CODEC.optionalFieldOf("energy", EnergyTuning.DEFAULT).forGetter(Tuning::energy))
            .apply(i, Tuning::new));

    /**
     * Time travel ({@code time/TimeTravel}): a target less than {@code present_within} ticks ago is the present (the
     * TARDIS brings its travellers home). A trip into the past burns time energy of {@code fuel_tier} (half-life
     * energy: Treelight in the LOTR port) from the pilot's cells: {@code fuel_base} + {@code fuel_per_day} x days back,
     * at most {@code fuel_max}. 0 = free.
     */
    public record TimeTravelTuning(long presentWithin, int fuelTier, long fuelBase, long fuelPerDay, long fuelMax,
            DeepTime deep) {
        static final TimeTravelTuning DEFAULT = new TimeTravelTuning(100, 3, 0, 0, 0, DeepTime.DEFAULT);
        static final Codec<TimeTravelTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("present_within", DEFAULT.presentWithin)
                        .forGetter(TimeTravelTuning::presentWithin),
                Codec.intRange(1, 64).optionalFieldOf("fuel_tier", DEFAULT.fuelTier).forGetter(TimeTravelTuning::fuelTier),
                Codec.LONG.optionalFieldOf("fuel_base", DEFAULT.fuelBase).forGetter(TimeTravelTuning::fuelBase),
                Codec.LONG.optionalFieldOf("fuel_per_day", DEFAULT.fuelPerDay).forGetter(TimeTravelTuning::fuelPerDay),
                Codec.LONG.optionalFieldOf("fuel_max", DEFAULT.fuelMax).forGetter(TimeTravelTuning::fuelMax),
                DeepTime.CODEC.optionalFieldOf("deep_time", DeepTime.DEFAULT).forGetter(TimeTravelTuning::deep))
                .apply(i, TimeTravelTuning::new));

        /** The fuel for a trip {@code back} ticks into the past. */
        public long fuel(long back) {
            long f = fuelBase + fuelPerDay * Math.max(0, back) / 24_000;
            return fuelMax > 0 ? Math.min(fuelMax, f) : f;
        }
    }

    /**
     * Deep time: moments before the world's first tick, once the {@code tardis_rb:deep_time} feature opens. At most
     * {@code limit} ticks before it. Besides the usual fuel back to the first tick, a trip burns {@code fuel_base} +
     * {@code fuel_per_day} x days before it (at most {@code fuel_max}) of {@code fuel_tier} (4: Song in the LOTR port).
     */
    public record DeepTime(long limit, int fuelTier, long fuelBase, long fuelPerDay, long fuelMax) {
        static final DeepTime DEFAULT = new DeepTime(0, 4, 0, 0, 0);
        static final Codec<DeepTime> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.optionalFieldOf("limit", DEFAULT.limit).forGetter(DeepTime::limit),
                Codec.intRange(1, 64).optionalFieldOf("fuel_tier", DEFAULT.fuelTier).forGetter(DeepTime::fuelTier),
                Codec.LONG.optionalFieldOf("fuel_base", DEFAULT.fuelBase).forGetter(DeepTime::fuelBase),
                Codec.LONG.optionalFieldOf("fuel_per_day", DEFAULT.fuelPerDay).forGetter(DeepTime::fuelPerDay),
                Codec.LONG.optionalFieldOf("fuel_max", DEFAULT.fuelMax).forGetter(DeepTime::fuelMax))
                .apply(i, DeepTime::new));

        /** The deep fuel for a moment {@code before} ticks before the first. */
        public long fuel(long before) {
            long f = fuelBase + fuelPerDay * Math.max(0, before) / 24_000;
            return fuelMax > 0 ? Math.min(fuelMax, f) : f;
        }
    }

    /**
     * The Artron Alternator (Aaron 2026-11-19: the Create wind-up gear rig over the police box): charge per second =
     * |RPM| x {@code charge_per_rpm_second} into the TARDIS whose box stands at most {@code reach} blocks under it;
     * {@code stress} is its stress impact per RPM.
     */
    public record Alternator(double chargePerRpmSecond, double stress, int reach) {
        static final Alternator DEFAULT = new Alternator(0.2, 8.0, 3);
        static final Codec<Alternator> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.optionalFieldOf("charge_per_rpm_second", DEFAULT.chargePerRpmSecond)
                        .forGetter(Alternator::chargePerRpmSecond),
                Codec.DOUBLE.optionalFieldOf("stress", DEFAULT.stress).forGetter(Alternator::stress),
                Codec.intRange(1, 8).optionalFieldOf("reach", DEFAULT.reach).forGetter(Alternator::reach))
                .apply(i, Alternator::new));
    }

    /**
     * The TARDIS engine, the furnace-boiler under the Create room's console (engine/EngineBlockEntity; plan
     * docs/plans/engine-room-and-rooms.md). Fuel burns for its furnace burn time x {@code burn_time}; while it burns
     * the firebox heats by {@code heat_per_tick} up to {@code max_heat}, and cools by {@code cool_per_tick} when it
     * doesn't. Above {@code boil_heat} water boils: {@code steam_per_heat} mB of steam a tick for each degree over it,
     * a mB of water for each mB of steam. The drum holds {@code water_capacity} and {@code steam_capacity} mB. Steam
     * goes first to the TARDIS's charge: up to {@code charge_steam_per_tick} mB a tick, {@code charge_per_bucket}
     * charge for each 1000 mB; what is left stays for the steam outlet. The drive input takes
     * {@code drive_in_stress} SU per RPM and charges the TARDIS {@code drive_in_charge_per_rpm_second} per RPM a
     * second; the drive output turns at {@code drive_out_rpm} with {@code drive_out_capacity} SU per RPM while it can
     * take {@code drive_out_steam_per_tick} mB of steam a tick. Off unless {@code enabled}.
     */
    public record EngineTuning(boolean enabled, double burnTime, double heatPerTick, double maxHeat, double coolPerTick,
            double boilHeat, double steamPerHeat, int waterCapacity, int steamCapacity, int chargeSteamPerTick,
            double chargePerBucket, double driveInStress, double driveInChargePerRpmSecond, int driveOutRpm,
            double driveOutCapacity, int driveOutSteamPerTick) {
        public static final EngineTuning DEFAULT = new EngineTuning(false, 1.0, 1.0, 1000, 0.5, 100, 0.02, 8000, 8000,
                10, 20, 16, 0.1, 64, 64, 5);
        static final Codec<EngineTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("enabled", DEFAULT.enabled).forGetter(EngineTuning::enabled),
                Codec.doubleRange(0, 100).optionalFieldOf("burn_time", DEFAULT.burnTime).forGetter(EngineTuning::burnTime),
                Codec.doubleRange(0, 1000).optionalFieldOf("heat_per_tick", DEFAULT.heatPerTick)
                        .forGetter(EngineTuning::heatPerTick),
                Codec.doubleRange(1, 1e6).optionalFieldOf("max_heat", DEFAULT.maxHeat).forGetter(EngineTuning::maxHeat),
                Codec.doubleRange(0, 1000).optionalFieldOf("cool_per_tick", DEFAULT.coolPerTick)
                        .forGetter(EngineTuning::coolPerTick),
                Codec.doubleRange(0, 1e6).optionalFieldOf("boil_heat", DEFAULT.boilHeat).forGetter(EngineTuning::boilHeat),
                Codec.doubleRange(0, 100).optionalFieldOf("steam_per_heat", DEFAULT.steamPerHeat)
                        .forGetter(EngineTuning::steamPerHeat),
                Codec.intRange(1, 1 << 24).optionalFieldOf("water_capacity", DEFAULT.waterCapacity)
                        .forGetter(EngineTuning::waterCapacity),
                Codec.intRange(1, 1 << 24).optionalFieldOf("steam_capacity", DEFAULT.steamCapacity)
                        .forGetter(EngineTuning::steamCapacity),
                Codec.intRange(0, 1 << 20).optionalFieldOf("charge_steam_per_tick", DEFAULT.chargeSteamPerTick)
                        .forGetter(EngineTuning::chargeSteamPerTick),
                Codec.doubleRange(0, 1e6).optionalFieldOf("charge_per_bucket", DEFAULT.chargePerBucket)
                        .forGetter(EngineTuning::chargePerBucket),
                Codec.doubleRange(0, 1e6).optionalFieldOf("drive_in_stress", DEFAULT.driveInStress)
                        .forGetter(EngineTuning::driveInStress),
                Codec.doubleRange(0, 1e6).optionalFieldOf("drive_in_charge_per_rpm_second",
                        DEFAULT.driveInChargePerRpmSecond).forGetter(EngineTuning::driveInChargePerRpmSecond),
                Codec.intRange(0, 256).optionalFieldOf("drive_out_rpm", DEFAULT.driveOutRpm)
                        .forGetter(EngineTuning::driveOutRpm),
                Codec.doubleRange(0, 1e6).optionalFieldOf("drive_out_capacity", DEFAULT.driveOutCapacity)
                        .forGetter(EngineTuning::driveOutCapacity),
                Codec.intRange(0, 1 << 20).optionalFieldOf("drive_out_steam_per_tick", DEFAULT.driveOutSteamPerTick)
                        .forGetter(EngineTuning::driveOutSteamPerTick))
                .apply(i, EngineTuning::new));
    }
}
