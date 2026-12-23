package com.porcupinestudios.ringbearer.api.provider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** Everything mods registered through {@link RegisterProvidersEvent}, and the questions answered from it. */
public final class Providers {
    private static List<CrashSiteProvider> crashSites = List.of();
    private static List<com.porcupinestudios.ringbearer.api.world.StartWorld> startWorlds = List.of();
    private static List<ResearcherProvider> researchers = List.of();
    private static List<PlanetProvider> planets = List.of();
    private static List<TimeProvider> times = List.of();
    private static List<WindProvider> winds = List.of();
    private static List<TemperatureProvider> temperatures = List.of();
    private static List<TownsProvider> towns = List.of();
    private static List<RoadProvider> roads = List.of();
    private static List<SeasonProvider> seasons = List.of();
    private static List<DayModelProvider> dayModels = List.of();
    private static List<com.porcupinestudios.ringbearer.api.time.TimeLayer> timeLayers = List.of();
    private static List<java.util.function.Predicate<ResourceKey<Level>>> unrecorded = List.of();
    private static List<com.porcupinestudios.ringbearer.api.paradox.ParadoxRule> paradoxRules = List.of();
    private static List<PastProvider> pasts = List.of();
    private static List<java.util.function.Predicate<net.minecraft.world.entity.Entity>> recordedEntities = List.of();
    private static java.util.Map<net.minecraft.resources.ResourceLocation, com.porcupinestudios.ringbearer.api.age.TimelineClock> timelineClocks = java.util.Map.of();
    private static List<MapProvider> maps = List.of();
    private static List<com.porcupinestudios.ringbearer.api.people.PeopleProvider> people = List.of();

    private Providers() {}

    /** Mods whose people live as data ({@link com.porcupinestudios.ringbearer.api.people.People} asks them). */
    public static List<com.porcupinestudios.ringbearer.api.people.PeopleProvider> people() {
        return people;
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            Builder builder = new Builder();
            ModLoader.postEvent(new RegisterProvidersEvent(builder));
            crashSites = List.copyOf(builder.crashSites);
            startWorlds = List.copyOf(builder.startWorlds);
            researchers = List.copyOf(builder.researchers);
            planets = List.copyOf(builder.planets);
            times = List.copyOf(builder.times);
            winds = List.copyOf(builder.winds);
            temperatures = List.copyOf(builder.temperatures);
            roads = List.copyOf(builder.roads);
            towns = List.copyOf(builder.towns);
            seasons = List.copyOf(builder.seasons);
            dayModels = List.copyOf(builder.dayModels);
            List<com.porcupinestudios.ringbearer.api.time.TimeLayer> layers = new ArrayList<>(builder.timeLayers);
            layers.addAll(com.porcupinestudios.ringbearer.api.time.TimeLayers.builtIn());
            layers.sort(java.util.Comparator.comparingInt(com.porcupinestudios.ringbearer.api.time.TimeLayer::order));
            timeLayers = List.copyOf(layers);
            unrecorded = List.copyOf(builder.unrecorded);
            List<com.porcupinestudios.ringbearer.api.paradox.ParadoxRule> rules = new ArrayList<>(
                    com.porcupinestudios.ringbearer.api.paradox.BlockRules.rules());
            rules.addAll(com.porcupinestudios.ringbearer.api.paradox.EntityRules.rules());
            rules.addAll(com.porcupinestudios.ringbearer.api.paradox.Echoes.rules());
            rules.addAll(builder.paradoxRules);
            paradoxRules = List.copyOf(rules);
            pasts = List.copyOf(builder.pasts);
            recordedEntities = List.copyOf(builder.recordedEntities);
            timelineClocks = java.util.Map.copyOf(builder.timelineClocks);
            maps = List.copyOf(builder.maps);
            people = List.copyOf(builder.people);
        }));
    }

    /**
     * The dimension this world starts in (where the TARDIS wreck lands): the first crash-site provider with an answer,
     * else the start world ({@link com.porcupinestudios.ringbearer.api.world.Worlds#start}).
     */
    public static ResourceKey<Level> startDimension(MinecraftServer server) {
        for (CrashSiteProvider provider : crashSites) {
            Optional<ResourceKey<Level>> dim = provider.startDimension(server);
            if (dim.isPresent()) {
                return dim.get();
            }
        }
        return com.porcupinestudios.ringbearer.api.world.Worlds.start(server);
    }

    /** The worlds players can start in, in registration order ({@link RegisterProvidersEvent#startWorld}). */
    public static List<com.porcupinestudios.ringbearer.api.world.StartWorld> startWorlds() {
        return startWorlds;
    }

    /** Researchers working for any of these players, added up over every provider (each player counted once). */
    public static int researchers(MinecraftServer server, Collection<UUID> players) {
        int total = 0;
        for (UUID player : new LinkedHashSet<>(players)) {
            for (ResearcherProvider provider : researchers) {
                total += Math.max(0, provider.researchers(server, player));
            }
        }
        return total;
    }

    /** What this dimension looks like as a planet: the first provider with an answer, if any. */
    public static Optional<PlanetSurface> planet(ServerLevel level) {
        for (PlanetProvider provider : planets) {
            Optional<PlanetSurface> planet = provider.planet(level);
            if (planet.isPresent()) {
                return planet;
            }
        }
        return Optional.empty();
    }

    /** The tick a player is visiting (time travel): the first provider with an answer; empty = the present. */
    public static java.util.OptionalLong timeOf(net.minecraft.server.level.ServerPlayer player) {
        for (TimeProvider provider : times) {
            java.util.OptionalLong t = provider.timeOf(player);
            if (t.isPresent()) {
                return t;
            }
        }
        return java.util.OptionalLong.empty();
    }

    /** How this world's days and years run: the first provider with an answer, else {@link
     * com.porcupinestudios.ringbearer.api.time.DayModel#VANILLA}. */
    public static com.porcupinestudios.ringbearer.api.time.DayModel dayModel(MinecraftServer server) {
        for (DayModelProvider provider : dayModels) {
            Optional<com.porcupinestudios.ringbearer.api.time.DayModel> m = provider.model(server);
            if (m.isPresent()) {
                return m.get();
            }
        }
        return com.porcupinestudios.ringbearer.api.time.DayModel.VANILLA;
    }

    /** Whether the block recorder records a dimension (no mod excluded it). */
    public static boolean recorded(ResourceKey<Level> dimension) {
        for (var test : unrecorded) {
            if (test.test(dimension)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Where in the past a player is (which crew's stay in which moment, and the past of which dimension): the first
     * provider with an answer; empty = the present, or a moment that is only seen, not stood in.
     */
    public static Optional<com.porcupinestudios.ringbearer.api.paradox.Past> pastOf(
            net.minecraft.server.level.ServerPlayer player) {
        for (PastProvider provider : pasts) {
            Optional<com.porcupinestudios.ringbearer.api.paradox.Past> p = provider.pastOf(player);
            if (p.isPresent()) {
                return p;
            }
        }
        return Optional.empty();
    }

    /** A timeline's clock registered in code ({@code age/TimelineClock}), if a mod gave one. */
    public static Optional<com.porcupinestudios.ringbearer.api.age.TimelineClock> timelineClock(
            net.minecraft.resources.ResourceLocation timeline) {
        return Optional.ofNullable(timelineClocks.get(timeline));
    }

    /** Whether a mod asked the entity recorder to keep an entity that isn't living ({@code record/EntityLog}). */
    public static boolean recordedEntity(net.minecraft.world.entity.Entity entity) {
        for (var test : recordedEntities) {
            if (test.test(entity)) {
                return true;
            }
        }
        return false;
    }

    /** The paradox rules: the built-in block rules, then every mod's, in registration order. */
    public static List<com.porcupinestudios.ringbearer.api.paradox.ParadoxRule> paradoxRules() {
        return paradoxRules;
    }

    /** Every time layer, the built-in ones included, in the order they run. */
    public static List<com.porcupinestudios.ringbearer.api.time.TimeLayer> timeLayers() {
        return timeLayers;
    }

    /** The season at a place: the first provider with an answer, else {@link Season#NONE} (no seasons). */
    public static Season season(Level level, double x, double z) {
        for (SeasonProvider provider : seasons) {
            Optional<Season> season = provider.season(level, x, z);
            if (season.isPresent()) {
                return season.get();
            }
        }
        return Season.NONE;
    }

    /**
     * The best road within {@code radius} blocks of a block column (0: none): the best answer of the
     * {@link RoadProvider}s. Server side.
     */
    public static int road(net.minecraft.server.level.ServerLevel level, int x, int z, int radius) {
        int best = 0;
        for (RoadProvider p : roads) {
            java.util.OptionalInt r = p.road(level, x, z, radius);
            if (r.isPresent()) {
                best = Math.max(best, r.getAsInt());
            }
        }
        return best;
    }

    /** The town nearest a place, its centre within {@code range} blocks, over every {@link TownsProvider}. */
    public static Optional<TownsProvider.Town> town(net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos, double range) {
        TownsProvider.Town best = null;
        for (TownsProvider p : towns) {
            TownsProvider.Town t = p.town(level, pos, range).orElse(null);
            if (t != null && (best == null || t.centre().distSqr(pos) < best.centre().distSqr(pos))) {
                best = t;
            }
        }
        return Optional.ofNullable(best);
    }

    /** A made-up newcomer's body for a town ({@link TownsProvider#stranger}), from whichever mod knows the town. */
    public static Optional<net.minecraft.world.entity.LivingEntity> stranger(
            net.minecraft.server.level.ServerLevel level, TownsProvider.Town town,
            net.minecraft.util.RandomSource random) {
        for (TownsProvider p : towns) {
            Optional<net.minecraft.world.entity.LivingEntity> made = p.stranger(level, town, random);
            if (made.isPresent()) {
                return made;
            }
        }
        return Optional.empty();
    }

    /** Tells every {@link RoadProvider} something travelled this route (each point standing for {@code radius}). */
    public static void travelled(net.minecraft.server.level.ServerLevel level,
            List<net.minecraft.core.BlockPos> route, int radius) {
        for (RoadProvider p : roads) {
            p.travelled(level, route, radius);
        }
    }

    /**
     * The wind at a place (m/s at 10 m over the ground; {@link Wind#atHeight} for a mast, {@link Wind#gust} for
     * gusts): the first provider with an answer, else a default for any world: a light breeze turning slowly with
     * the hours, stronger in rain and in thunder. Works on both sides.
     */
    public static Wind wind(Level level, double x, double y, double z) {
        for (WindProvider provider : winds) {
            Optional<Wind> w = provider.wind(level, x, y, z);
            if (w.isPresent()) {
                return w.get();
            }
        }
        double rain = level.getRainLevel(1);
        double thunder = level.getThunderLevel(1);
        double speed = 3 + 6 * rain + 6 * thunder;
        double a = level.getGameTime() / 24000.0 * 2 * Math.PI / 3 + Math.sin(level.getGameTime() / 7000.0);
        return new Wind(Math.cos(a) * speed, Math.sin(a) * speed, 0.25 + 0.3 * rain, 0.03);
    }

    /**
     * The air temperature at a place in degrees Celsius, out in the open: the first provider with an answer (a
     * finite number), else the biome's temperature on the scale the LOTR port uses outside Middle-earth (base
     * temperature x 22 - 3: plains 14, desert 41, snowy plains -3), less 0.6 for every 100 blocks above y 64.
     */
    public static double temperature(Level level, net.minecraft.core.BlockPos pos) {
        for (TemperatureProvider provider : temperatures) {
            java.util.OptionalDouble t = provider.temperature(level, pos);
            if (t.isPresent() && Double.isFinite(t.getAsDouble())) {
                return t.getAsDouble();
            }
        }
        double base = level.getBiome(pos).value().getBaseTemperature() * 22 - 3;
        return base - Math.max(0, pos.getY() - 64) * 0.006;
    }

    /** Every registered world map, in registration order. */
    public static List<MapProvider> maps() {
        return maps;
    }

    /**
     * The map the map key opens for a player: the first that fits {@link MapProvider.Fit#HERE}, else the first that
     * fits {@link MapProvider.Fit#ANYWHERE}, else none.
     */
    public static Optional<MapProvider> mapFor(net.minecraft.server.level.ServerPlayer player) {
        return mapFor(maps, player);
    }

    /** The same choice among the given maps (tests). */
    public static Optional<MapProvider> mapFor(List<MapProvider> candidates, net.minecraft.server.level.ServerPlayer player) {
        MapProvider anywhere = null;
        for (MapProvider m : candidates) {
            MapProvider.Fit fit = m.fit(player);
            if (fit == MapProvider.Fit.HERE) {
                return Optional.of(m);
            }
            if (fit == MapProvider.Fit.ANYWHERE && anywhere == null) {
                anywhere = m;
            }
        }
        return Optional.ofNullable(anywhere);
    }

    static final class Builder {
        final List<MapProvider> maps = new ArrayList<>();
        final List<CrashSiteProvider> crashSites = new ArrayList<>();
        final List<com.porcupinestudios.ringbearer.api.world.StartWorld> startWorlds = new ArrayList<>();
        final List<ResearcherProvider> researchers = new ArrayList<>();
        final List<PlanetProvider> planets = new ArrayList<>();
        final List<TimeProvider> times = new ArrayList<>();
        final List<WindProvider> winds = new ArrayList<>();
        final List<TemperatureProvider> temperatures = new ArrayList<>();
        final List<TownsProvider> towns = new ArrayList<>();
        final List<RoadProvider> roads = new ArrayList<>();
        final List<com.porcupinestudios.ringbearer.api.people.PeopleProvider> people = new ArrayList<>();
        final List<SeasonProvider> seasons = new ArrayList<>();
        final List<DayModelProvider> dayModels = new ArrayList<>();
        final List<com.porcupinestudios.ringbearer.api.time.TimeLayer> timeLayers = new ArrayList<>();
        final List<java.util.function.Predicate<ResourceKey<Level>>> unrecorded = new ArrayList<>();
        final List<com.porcupinestudios.ringbearer.api.paradox.ParadoxRule> paradoxRules = new ArrayList<>();
        final List<PastProvider> pasts = new ArrayList<>();
        final List<java.util.function.Predicate<net.minecraft.world.entity.Entity>> recordedEntities = new ArrayList<>();
        final java.util.Map<net.minecraft.resources.ResourceLocation, com.porcupinestudios.ringbearer.api.age.TimelineClock> timelineClocks =
                new java.util.LinkedHashMap<>();
    }
}
