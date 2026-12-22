package com.porcupinestudios.stormlight.spren;

import com.google.gson.JsonObject;
import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Nature spren: the small spren drawn to the world itself, which show Roshar is alive (docs/plans/roshar-regions/
 * nature-spren.md). Canon: lifespren, tiny glowing green motes, gather round healthy plants; windspren, ribbons of light,
 * ride the wind (they can change shape; ribbons are their usual look); rainspren, blue and candle-like with a single eye
 * near the top, ankle-high, stand on the ground in the rain. Only the
 * looks are drawn here (particles, client/NatureSprenFx); which spren a spot draws is {@link #pick}, kept pure so a
 * GameTest can check it. Riverspren, eel-like, swim in rivers and the Purelake; and (not a spren) steam rises off the
 * Horneater Peaks' warm crater lakes. Numbers come from {@code assets/stormlight_archive/spren/nature.json}.
 */
public final class NatureSpren {
    private NatureSpren() {
    }

    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, StormlightArchive.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LIFESPREN =
            PARTICLES.register("lifespren", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> WINDSPREN =
            PARTICLES.register("windspren", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> RAINSPREN =
            PARTICLES.register("rainspren", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> RIVERSPREN =
            PARTICLES.register("riverspren", () -> new SimpleParticleType(false));
    /** Luckspren: the mandras that bond great beasts, seen as tiny blue arrowhead fish darting round them. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LUCKSPREN =
            PARTICLES.register("luckspren", () -> new SimpleParticleType(false));
    /** Flamespren: little dancing figures of light in fires that keep changing shape (canon, Coppermind). */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FLAMESPREN =
            PARTICLES.register("flamespren", () -> new SimpleParticleType(false));
    /** Cusicesh, Kasitor's great spren (spren/Cusicesh): the soft blue light of its body, and its changing face. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CUSICESH =
            PARTICLES.register("cusicesh", () -> new SimpleParticleType(true));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> CUSICESH_FACE =
            PARTICLES.register("cusicesh_face", () -> new SimpleParticleType(true));
    /** Not a spren: steam off the Horneater Peaks' warm crater lakes. */
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> STEAM =
            PARTICLES.register("warm_steam", () -> new SimpleParticleType(false));

    /** Biomes whose water is warm and steams (the Horneater Peaks' crater lakes; data tag written by the export). */
    public static final TagKey<net.minecraft.world.level.biome.Biome> WARM_WATER =
            TagKey.create(Registries.BIOME, StormlightArchive.id("warm_water"));

    /**
     * Beasts luckspren swarm round (data tag): canon (Coppermind: Mandra), mandras bond greatshells and other creatures
     * lighter than they look (chasmfiends, skyeels, larkins) so they don't crush themselves, and are seen in the
     * Physical Realm as luckspren.
     */
    public static final TagKey<net.minecraft.world.entity.EntityType<?>> LUCKSPREN_HOSTS =
            TagKey.create(Registries.ENTITY_TYPE, StormlightArchive.id("luckspren_hosts"));

    /** Whether luckspren swarm round this creature. */
    public static boolean lucksprenHost(net.minecraft.world.entity.Entity e) {
        return e.getType().is(LUCKSPREN_HOSTS) && e.isAlive();
    }

    /** Plants lifespren gather round (data tag, written by the export: Roshar's plants and every leaf block). */
    public static final TagKey<Block> LIFESPREN_PLANTS = TagKey.create(Registries.BLOCK, StormlightArchive.id("lifespren_plants"));

    public static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
    }

    public enum Kind { LIFE, WIND, RAIN, RIVER, STEAM, FLAME }

    /** Fires flamespren dance in (data tag, written by the export): a spot in one, or over one. Lit ones only. */
    /** What towns are built of (data tag): lifespren thin out where these lie (our reading of canon's wild lifespren). */
    public static final TagKey<Block> TOWN_BLOCKS = TagKey.create(Registries.BLOCK, StormlightArchive.id("town_blocks"));
    public static final TagKey<Block> FLAMESPREN_FIRES = TagKey.create(Registries.BLOCK, StormlightArchive.id("flamespren_fires"));

    /**
     * What the spot is like: sky over it, its sky light (0-15), the wind's speed there (m/s), rain falling on it, and
     * where a highstorm is: ticks since its front passed (negative while it is still coming), NaN when none is known.
     */
    public record Conditions(boolean openSky, int skyLight, double windSpeed, boolean raining, double stormTicks,
            boolean warmWater) {
        public Conditions(boolean openSky, int skyLight, double windSpeed, boolean raining, double stormTicks) {
            this(openSky, skyLight, windSpeed, raining, stormTicks, false);
        }

        public Conditions(boolean openSky, int skyLight, double windSpeed, boolean raining) {
            this(openSky, skyLight, windSpeed, raining, Double.NaN, false);
        }
    }

    /**
     * How often each spren shows (chance per sampled spot), how many spots the client samples round the player each
     * tick and how far out, the sky light lifespren need (0 by default: canon ties them to living things, not to the
     * day; a pack can raise it), and the wind windspren need. Highstorms: windspren crowd the front (canon: they gather
     * most at a highstorm's leading edge), from {@code frontLeadTicks} before it arrives until the wall has passed, so
     * many more and in any wind; lifespren gather on the plants after a storm (canon), {@code afterStormLifeBoost} times
     * as often for {@code afterStormTicks} once the storm itself ({@code riddensTicks} after the front) is over.
     */
    public record Settings(int samples, int radius, double lifeChance, int lifeMinSkyLight, double windChance,
            double windMinSpeed, double rainChance, int frontLeadTicks, int wallTicks, double frontWindBoost,
            int riddensTicks, int afterStormTicks, double afterStormLifeBoost, double riverChance, double steamChance,
            double flameChance, double puddleBoost, int flameSamples, int flameRadius, double windLeafShare,
            double windFigureShare, double townLifeFactor) {
        public static final Settings DEFAULT = new Settings(16, 12, 0.25, 0, 0.004, 6, 0.03, 600, 100, 40, 3100, 2400, 3,
                0.08, 0.2, 0.6, 4, 48, 6, 0.3, 0.1, 0.25);

        public Settings(int samples, int radius, double lifeChance, int lifeMinSkyLight, double windChance,
                double windMinSpeed, double rainChance, int frontLeadTicks, int wallTicks, double frontWindBoost,
                int riddensTicks, int afterStormTicks, double afterStormLifeBoost, double riverChance, double steamChance) {
            this(samples, radius, lifeChance, lifeMinSkyLight, windChance, windMinSpeed, rainChance, frontLeadTicks,
                    wallTicks, frontWindBoost, riddensTicks, afterStormTicks, afterStormLifeBoost, riverChance,
                    steamChance, DEFAULT.flameChance(), DEFAULT.puddleBoost(), DEFAULT.flameSamples(), DEFAULT.flameRadius(),
                    DEFAULT.windLeafShare(), DEFAULT.windFigureShare(), DEFAULT.townLifeFactor());
        }

        public static Settings of(JsonObject o) {
            Settings d = DEFAULT;
            return new Settings(Math.max(0, GsonHelper.getAsInt(o, "samples_per_tick", d.samples())),
                    Math.max(2, GsonHelper.getAsInt(o, "radius", d.radius())),
                    GsonHelper.getAsDouble(o, "lifespren_chance", d.lifeChance()),
                    GsonHelper.getAsInt(o, "lifespren_min_sky_light", d.lifeMinSkyLight()),
                    GsonHelper.getAsDouble(o, "windspren_chance", d.windChance()),
                    GsonHelper.getAsDouble(o, "windspren_min_wind", d.windMinSpeed()),
                    GsonHelper.getAsDouble(o, "rainspren_chance", d.rainChance()),
                    Math.max(0, GsonHelper.getAsInt(o, "storm_front_lead_ticks", d.frontLeadTicks())),
                    Math.max(0, GsonHelper.getAsInt(o, "storm_wall_ticks", d.wallTicks())),
                    GsonHelper.getAsDouble(o, "storm_front_windspren_boost", d.frontWindBoost()),
                    Math.max(0, GsonHelper.getAsInt(o, "storm_riddens_ticks", d.riddensTicks())),
                    Math.max(0, GsonHelper.getAsInt(o, "after_storm_ticks", d.afterStormTicks())),
                    GsonHelper.getAsDouble(o, "after_storm_lifespren_boost", d.afterStormLifeBoost()),
                    GsonHelper.getAsDouble(o, "riverspren_chance", d.riverChance()),
                    GsonHelper.getAsDouble(o, "warm_steam_chance", d.steamChance()),
                    GsonHelper.getAsDouble(o, "flamespren_chance", d.flameChance()),
                    GsonHelper.getAsDouble(o, "rainspren_puddle_boost", d.puddleBoost()),
                    Math.max(0, GsonHelper.getAsInt(o, "flamespren_samples_per_tick", d.flameSamples())),
                    Math.max(1, GsonHelper.getAsInt(o, "flamespren_radius", d.flameRadius())),
                    GsonHelper.getAsDouble(o, "windspren_leaf_share", d.windLeafShare()),
                    GsonHelper.getAsDouble(o, "windspren_figure_share", d.windFigureShare()),
                    GsonHelper.getAsDouble(o, "town_lifespren_factor", d.townLifeFactor()));
        }
    }

    /**
     * Which spren the empty spot {@code p} draws, or null. {@code roll} is a random number in [0, 1). Rainspren stand on
     * open ground in the rain; lifespren hover over or beside a plant (in enough sky light) when no rain falls; windspren ride a
     * strong wind under open sky, more often the stronger it blows.
     */
    public static Kind pick(BlockGetter level, BlockPos p, double roll, Settings s, Conditions c) {
        BlockState here = level.getBlockState(p);
        BlockPos below = p.below();
        // riverspren (canon: eel-like, common in rivers and the Purelake, TWoK Interlude 1) swim just under the surface
        if (here.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
            return level.getBlockState(p.above()).isAir() && roll < s.riverChance() ? Kind.RIVER : null;
        }
        // flamespren (canon: they dance in fires) in a fire or just over a lit campfire, candle or lava
        if (fire(here) || (here.isAir() && fire(level.getBlockState(below)))) {
            return roll < s.flameChance() ? Kind.FLAME : null;
        }
        if (!here.isAir()) {
            return null;
        }
        if (c.warmWater() && level.getFluidState(below).is(net.minecraft.tags.FluidTags.WATER) && roll < s.steamChance()) {
            return Kind.STEAM;
        }
        if (c.raining() && c.openSky()) {
            // rainspren stand on the ground, and gather where water lies (puddles, pools, the edge of a lake)
            boolean wet = puddle(level, below);
            boolean ground = wet || level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
            if (ground && roll < s.rainChance() * (wet ? s.puddleBoost() : 1)) {
                return Kind.RAIN;
            }
            return null;
        }
        boolean front = !Double.isNaN(c.stormTicks()) && c.stormTicks() >= -s.frontLeadTicks() && c.stormTicks() <= s.wallTicks();
        boolean after = !Double.isNaN(c.stormTicks()) && c.stormTicks() >= s.riddensTicks()
                && c.stormTicks() <= s.riddensTicks() + s.afterStormTicks();
        if (front && c.openSky()) {
            return roll < s.windChance() * s.frontWindBoost() ? Kind.WIND : null;
        }
        if (c.skyLight() >= s.lifeMinSkyLight() && nearPlant(level, p)
                && roll < s.lifeChance() * (after ? s.afterStormLifeBoost() : 1) * (built(level, p) ? s.townLifeFactor() : 1)) {
            return Kind.LIFE;
        }
        if (c.openSky() && c.windSpeed() >= s.windMinSpeed()
                && roll < s.windChance() * Math.min(4, c.windSpeed() / s.windMinSpeed())) {
            return Kind.WIND;
        }
        return null;
    }

    /** Whether a flamespren shows at the spot: in a fire or just over one, by the flame chance. */
    public static boolean flameAt(BlockGetter level, BlockPos p, double roll, Settings s) {
        BlockState here = level.getBlockState(p);
        return (fire(here) || (here.isAir() && fire(level.getBlockState(p.below())))) && roll < s.flameChance();
    }

    /** Water at {@code ground}, or beside it on the same level: a puddle or a pool's edge. */
    static boolean puddle(BlockGetter level, BlockPos ground) {
        if (level.getFluidState(ground).is(net.minecraft.tags.FluidTags.WATER)) {
            return true;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getFluidState(ground.relative(d)).is(net.minecraft.tags.FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /** A burning block flamespren dance in (a campfire or candle only when lit). */
    static boolean fire(BlockState s) {
        if (!s.is(FLAMESPREN_FIRES)) {
            return false;
        }
        return !s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                || s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT);
    }

    /** Built ground under the spot or beside it (block tag {@code town_blocks}): lifespren are fewer in towns. */
    static boolean built(BlockGetter level, BlockPos p) {
        if (level.getBlockState(p.below()).is(TOWN_BLOCKS)) {
            return true;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(p.relative(d)).is(TOWN_BLOCKS) || level.getBlockState(p.relative(d).below()).is(TOWN_BLOCKS)) {
                return true;
            }
        }
        return false;
    }

    /** A plant under the spot or beside it. */
    static boolean nearPlant(BlockGetter level, BlockPos p) {
        if (plant(level.getBlockState(p.below()))) {
            return true;
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (plant(level.getBlockState(p.relative(d)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean plant(BlockState s) {
        return s.is(LIFESPREN_PLANTS) || s.is(BlockTags.LEAVES);
    }
}
