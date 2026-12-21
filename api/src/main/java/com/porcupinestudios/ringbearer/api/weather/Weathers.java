package com.porcupinestudios.ringbearer.api.weather;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.List;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Runs the weather model for every world registered on it ({@link #register(WeatherWorld)}: Middle-earth, Roshar;
 * {@code api/docs/weather.md}): builds it when the level loads (the terrain grid and first wind solve on a background
 * thread), steps it every {@code step_ticks} off the server thread, keeps it in the save ({@link WeatherData}),
 * sends each player the weather where they stand every second, and throws lightning under thunderstorms. The
 * gameplay hooks (rain at a block, snow and cauldrons, no world-wide weather cycle) are in {@code mixin/WeatherMixin}
 * and read {@link #at}. Commands are each mod's (the LOTR port's {@code /lotr_weather}), through {@link #command}.
 */
public final class Weathers {
    /**
     * Run after vanilla's precipitation tick at a column of any level (snow and cauldrons): the LOTR port's snow cover
     * ({@code season/SnowCover}). Add at mod construction.
     */
    public static final List<java.util.function.BiConsumer<ServerLevel, BlockPos>> AFTER_PRECIPITATION =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Storm walls sent by commands, per level (from the history log: replays and time travel see them too). */
    private static final Map<ResourceKey<Level>, List<StormWalls.Forced>> FORCED = new ConcurrentHashMap<>();
    /** The worlds on the model, by level. */
    private static final Map<ResourceKey<Level>, WeatherWorld> WORLDS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, WeatherSim> SIMS = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Boolean> BUSY = new ConcurrentHashMap<>();
    /** Where each level's weather runs start (time travel rebuilds any tick from them). */
    private static final Map<ResourceKey<Level>, WeatherRuns> RUNS = new ConcurrentHashMap<>();
    /**
     * Commands given on the server thread, waiting for the stepping thread to hand them to the live model (and the
     * run spinning up beside it), so both see them at the same step.
     */
    private static final Map<ResourceKey<Level>, java.util.Queue<WeatherSim.Command>> INBOX = new ConcurrentHashMap<>();
    /** The run spinning up to take over at the next run boundary, per level (null outside the spin-up). */
    private static final Map<ResourceKey<Level>, WeatherSim> NEXT = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, WeatherData> DATA = new ConcurrentHashMap<>();
    /** The weather of the moment each time traveller is in (rebuilt from its run), and those being worked out. */
    private static final Map<java.util.UUID, WeatherSim> PAST = new ConcurrentHashMap<>();
    private static final Map<java.util.UUID, Boolean> PAST_BUSY = new ConcurrentHashMap<>();
    /** Players who have the climate map (the seasons' colours). */
    private static final java.util.Set<java.util.UUID> CLIMATE_SENT = ConcurrentHashMap.newKeySet();

    /** History entries for weather commands (storms put in, cleared, the Darkness), replayed at the same tick. */
    public static final ResourceLocation COMMAND = RingBearerApi.id("weather_command");
    /** The same, logged before the model moved into the API (worlds from before 2026-12-10). */
    static final ResourceLocation LEGACY_COMMAND = ResourceLocation.fromNamespaceAndPath("lotr_port", "weather_command");

    private Weathers() {}

    /**
     * Puts a world on the model (a mod's constructor). Its settings file is read from {@code data/<ns>/weather/};
     * the model is built when the level loads.
     */
    public static void register(WeatherWorld world) {
        WORLDS.put(world.dimension(), world);
    }

    /** The registered world of a level, or null. */
    public static WeatherWorld world(Level level) {
        return WORLDS.get(level.dimension());
    }

    /** A level's weather settings (the defaults where the model doesn't run). */
    public static WeatherSettings settings(Level level) {
        WeatherWorld w = WORLDS.get(level.dimension());
        return w == null ? WeatherSettings.DEFAULT : w.settingsNow();
    }

    /** Called by the API's constructor. */
    public static void init(net.neoforged.bus.api.IEventBus modBus) {
        WeatherNet.register(modBus);
        modBus.addListener((com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent e) -> e.wind(Weathers::wind));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new WeatherSettings.Loader()));
        NeoForge.EVENT_BUS.addListener(Weathers::load);
        NeoForge.EVENT_BUS.addListener(Weathers::unload);
        NeoForge.EVENT_BUS.addListener(Weathers::tick);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) ->
                CLIMATE_SENT.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) ->
                CLIMATE_SENT.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(Weathers::rewind);
        // a time traveller's weather is rebuilt for their new moment by the weather time layer (time/LotrTimeLayers);
        // their date and season come with the shared clock's per-player time (ringbearer_api time/PlayerClock)
        WeatherNet.mapSource = player -> {
            WeatherSim sim = sim(player.level());
            return sim == null ? null : windMap(sim.snapshot(), 2);
        };
    }

    /** The storms whose clouds could be in sight from a place (their fronts reach within {@code sight_km}). */
    public static List<WeatherNet.StormView> stormsInSight(WeatherSim.Snapshot snap, double x, double z) {
        WeatherSettings s = snap.t().settings();
        double sight = s.sightKm * 1000 / s.metresPerBlock;
        List<WeatherNet.StormView> out = new java.util.ArrayList<>();
        for (Storm st : snap.storms()) {
            if (Math.hypot(st.x - x, st.z - z) - 1.6 * st.radius < sight) {
                out.add(WeatherNet.StormView.of(st));
            }
        }
        return out;
    }

    /** The wind map for the map screen: every {@code step}-th cell's wind, rain, ash and fog, and every storm. */
    public static WeatherNet.WindMap windMap(WeatherSim.Snapshot snap, int step) {
        Terrain t = snap.t();
        int nx = (t.nx + step - 1) / step;
        int nz = (t.nz + step - 1) / step;
        short[] u = new short[nx * nz];
        short[] v = new short[nx * nz];
        byte[] rain = new byte[nx * nz];
        byte[] ash = new byte[nx * nz];
        byte[] fog = new byte[nx * nz];
        for (int j = 0; j < nz; j++) {
            for (int i = 0; i < nx; i++) {
                int c = t.at(i * step, j * step);
                int k = j * nx + i;
                u[k] = (short) Math.clamp(Math.round(snap.u()[c] * 100), Short.MIN_VALUE, Short.MAX_VALUE);
                v[k] = (short) Math.clamp(Math.round(snap.v()[c] * 100), Short.MIN_VALUE, Short.MAX_VALUE);
                rain[k] = (byte) Math.clamp(Math.round(snap.rain()[c] * 10), 0, 255);
                ash[k] = (byte) Math.clamp(Math.round(snap.ash()[c] * 100), 0, 255);
                fog[k] = (byte) Math.clamp(Math.round(snap.fog()[c] * 255), 0, 255);
            }
        }
        List<WeatherNet.StormView> storms = new java.util.ArrayList<>();
        for (Storm st : snap.storms()) {
            storms.add(WeatherNet.StormView.of(st));
        }
        return new WeatherNet.WindMap(nx, nz, (float) (t.x0 + t.cell / 2.0), (float) (t.z0 + t.cell / 2.0),
                t.cell * step, u, v, rain, ash, fog, storms);
    }

    /** Whether this level's weather is the model's (a registered world, its mod's option on). */
    public static boolean simulated(Level level) {
        if (!(level instanceof ServerLevel sl)) {
            return false;
        }
        WeatherWorld w = WORLDS.get(sl.dimension());
        return w != null && w.enabled().getAsBoolean() && sl.getServer().getLevel(w.dimension()) == sl;
    }

    /** The model for a level, or null (not Middle-earth, or still being built). */
    public static WeatherSim sim(Level level) {
        return SIMS.get(level.dimension());
    }

    /** The weather at a place in a simulated level (clear while the model is being built). */
    public static LocalWeather at(Level level, double x, double y, double z) {
        WeatherSim sim = sim(level);
        if (sim == null) {
            return LocalWeather.CLEAR;
        }
        double[] m = sim.t.map.toModel(x, z);
        return withWalls(level, sim, traits(level, x, y, z, inWorld(sim.t.map, x, z,
                LocalWeather.at(sim.snapshot(), m[0], y, m[1], sim.t.map.seaLevel(), level.getGameTime()))), x, z,
                level.getGameTime());
    }

    /** The model's weather at a world column with its wind turned as the world lies there ({@link WeatherMap#toWorldVector}). */
    static LocalWeather inWorld(WeatherMap map, double x, double z, LocalWeather w) {
        if (w == LocalWeather.CLEAR || (w.windU() == 0 && w.windV() == 0)) {
            return w;
        }
        double[] v = map.toWorldVector(x, z, w.windU(), w.windV());
        if (v[0] == w.windU() && v[1] == w.windV()) {
            return w;
        }
        return new LocalWeather(w.rain(), w.thunder(), (float) v[0], (float) v[1], w.cloud(), w.temperature(), w.dust(),
                w.ash(), w.fog(), w.blizzard());
    }

    /** The land's own weather near the ground ({@code biome_weather}): forests' still air, marsh fog, plains' wind. */
    public static LocalWeather traits(Level level, double x, double y, double z, LocalWeather w) {
        WeatherSim live = sim(level);
        var map = (live != null ? live.t.settings() : settings(level)).biomeWeather;
        if (map.isEmpty() || w == LocalWeather.CLEAR) {
            return w;
        }
        var key = level.getBiome(BlockPos.containing(x, y, z)).unwrapKey();
        if (key.isEmpty()) {
            return w;
        }
        String path = key.get().location().getPath();
        for (var e : map.entrySet()) {
            String k = e.getKey();
            if (k.endsWith("*") ? path.startsWith(k.substring(0, k.length() - 1)) : path.equals(k)) {
                double[] v = e.getValue();
                return new LocalWeather(w.rain(), w.thunder(), (float) (w.windU() * v[0]), (float) (w.windV() * v[0]),
                        w.cloud(), w.temperature(), w.dust(), w.ash(), (float) Math.min(1, w.fog() + v[1]), w.blizzard());
            }
        }
        return w;
    }

    /**
     * Whether thick ash hides the sun over a column ({@code ash_shade} or more: the Darkness out of Mordor, or near
     * Orodruin's plume): orcs and trolls go abroad by day there, and the dark's creatures spawn (cheap).
     */
    public static boolean sunHidden(Level level, double x, double z) {
        WeatherSim sim = level.isClientSide() ? null : sim(level);
        if (sim == null) {
            return false;
        }
        double[] m = sim.t.map.toModel(x, z);
        return sunHidden(sim.snapshot(), m[0], m[1]);
    }

    /** {@link #sunHidden(Level, double, double)} on a snapshot of the model. */
    public static boolean sunHidden(WeatherSim.Snapshot snap, double x, double z) {
        return snap.t().sample(snap.ash(), x, z) >= snap.t().settings().ashShade;
    }

    /** Whether it rains at a column of a simulated level (cheap: for checks every tick). */
    public static boolean rainingAt(Level level, double x, double z) {
        WeatherSim sim = sim(level);
        if (sim == null) {
            return false;
        }
        double[] m = sim.t.map.toModel(x, z);
        if (LocalWeather.raining(sim.snapshot(), m[0], m[1], level.getGameTime())) {
            return true;
        }
        StormWalls.Settings w = sim.t.settings().stormWalls;
        if (w == null) {
            return false;
        }
        StormWalls.Passage p = stormWall(level, x, z);
        return p != null && StormWalls.apply(w, p, LocalWeather.CLEAR).raining(sim.t.settings());
    }

    /**
     * The storm wall (a highstorm) over a place now, with the land's shelter: the one whose storm is on here, else
     * the next coming within sight (intensity 0), else null. Null too where the world has no storm walls.
     */
    public static StormWalls.Passage stormWall(Level level, double x, double z) {
        return stormWall(level, x, z, level.getGameTime());
    }

    /** {@link #stormWall(Level, double, double)} at game tick {@code t} (a time traveller's moment). */
    public static StormWalls.Passage stormWall(Level level, double x, double z, double t) {
        List<StormWalls.Passage> all = stormWalls(level, x, z, t);
        return all.isEmpty() ? null : all.get(0);
    }

    /**
     * The storm walls at a place at game tick {@code t}, with the land's shelter: the one whose storm is on here (if
     * any) first, then the next coming within sight. Empty where there are none.
     */
    public static List<StormWalls.Passage> stormWalls(Level level, double x, double z, double t) {
        WeatherSim sim = sim(level);
        if (sim == null || sim.t.settings().stormWalls == null) {
            return List.of();
        }
        double[] m = sim.t.map.toModel(x, z);
        List<StormWalls.Passage> all = StormWalls.at(sim.t.settings(), sim.t.map, sim.seed(), m[0], m[1], t,
                FORCED.getOrDefault(level.dimension(), List.of()));
        if (all.isEmpty()) {
            return all;
        }
        var key = level.getBiome(BlockPos.containing(x, sim.t.map.seaLevel(), z)).unwrapKey();
        double shelter = key.isEmpty() ? 1 : sim.t.settings().stormWalls.shelterOf(key.get().location().getPath());
        return shelter == 1 ? all : all.stream().map(p -> p.scaled(shelter)).toList();
    }

    /** The weather with any storm wall over the place laid on it (cheap when the world has none). */
    static LocalWeather withWalls(Level level, WeatherSim sim, LocalWeather w, double x, double z, double t) {
        StormWalls.Settings ws = sim.t.settings().stormWalls;
        if (ws == null) {
            return w;
        }
        StormWalls.Passage p = stormWall(level, x, z, t);
        return p == null ? w : StormWalls.apply(ws, p, w);
    }

    /**
     * The client's last wind from the server (m/s east, south, then gustiness), set by client setup; null when the
     * model doesn't drive the weather there. Common code never names the client class.
     */
    public static volatile java.util.function.Supplier<float[]> clientWind = () -> null;

    /**
     * The shared API's wind ({@link com.porcupinestudios.ringbearer.api.provider.Providers#wind}) in Middle-earth: on
     * the server the model's wind at that place (gustier in storms, the ground's roughness from the water under it);
     * on the client the wind where the player is (what the server last sent).
     */
    public static java.util.Optional<com.porcupinestudios.ringbearer.api.provider.Wind> wind(Level level, double x,
            double y, double z) {
        if (level instanceof ServerLevel) {
            WeatherSim sim = sim(level);
            if (sim == null) {
                return java.util.Optional.empty();
            }
            LocalWeather w = at(level, x, y, z);
            double[] m = sim.t.map.toModel(x, z);
            float water = sim.t.sample(sim.t.water, m[0], m[1]);
            double gust = Math.min(1, 0.2 + 0.5 * w.thunder() + 0.05 * Math.min(4, w.rain()));
            return java.util.Optional.of(new com.porcupinestudios.ringbearer.api.provider.Wind(w.windU(), w.windV(),
                    gust, water > 0.5 ? 0.0002 : 0.05));
        }
        float[] c = clientWind.get();
        return c == null ? java.util.Optional.empty()
                : java.util.Optional.of(new com.porcupinestudios.ringbearer.api.provider.Wind(c[0], c[1], c[2], 0.05));
    }

    /** Builds the model of a level's registered world, with the level's biomes (their temperature and dryness). */
    public static WeatherSim build(Level level, long seed) {
        WeatherWorld world = WORLDS.get(level.dimension());
        return build(level, world.map().get(), world.settings(), seed);
    }

    /** Builds a model for a map with these settings and the level's biomes (their temperature and dryness). */
    public static WeatherSim build(Level level, WeatherMap map, ResourceLocation settings, long seed) {
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        List<ResourceLocation> entries = map.biomes();
        float[] temp = new float[Math.max(256, entries.size())];
        boolean[] dry = new boolean[temp.length];
        float[] wet = new float[temp.length];
        WeatherSettings s = WeatherSettings.get(settings);
        for (int i = 0; i < entries.size(); i++) {
            ResourceLocation id = entries.get(i);
            Biome b = registry.get(id);
            temp[i] = b == null ? 0.8f : b.getBaseTemperature();
            double c = WeatherSettings.byBiome(s.biomeTemperature, id.getPath(), Double.NaN);
            if (!Double.isNaN(c)) {
                temp[i] = s.vanillaTemperature(c);
            }
            dry[i] = b != null && !b.hasPrecipitation();
            wet[i] = b == null ? 0.5f : b.hasPrecipitation() ? b.getModifiedClimateSettings().downfall() : 0;
        }
        Terrain t = new Terrain(map, settings, temp, dry, wet);
        return new WeatherSim(t, seed);
    }

    private static void load(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !simulated(level)) {
            return;
        }
        WeatherWorld world = WORLDS.get(level.dimension());
        if (world.map().get() == null) {
            RingBearerApi.LOG.error("[weather] {} has no map: no simulated weather there", world.name());
            return;
        }
        WeatherSettings ws = world.settingsNow();
        loadForced(level, Long.MAX_VALUE);
        WeatherData data = level.getDataStorage().computeIfAbsent(WeatherData.FACTORY, world.file());
        WeatherRuns runs = level.getDataStorage().computeIfAbsent(WeatherRuns.FACTORY, world.file() + "_runs");
        RUNS.put(level.dimension(), runs);
        DATA.put(level.dimension(), data);
        long seed = level.getSeed();
        long st = ws.stepTicks;
        long now = Math.floorDiv(level.getGameTime(), st) * st;
        BUSY.put(level.dimension(), true);
        CompletableFuture.runAsync(() -> {
            long start = System.nanoTime();
            WeatherSim sim = build(level, seed);
            if (data.state != null) {
                sim.restore(data.state);
                if (data.legacy) { // a first-layout save: its clock wasn't game time
                    sim.setTicks(now);
                }
                // commands given in the last step before the save were waiting: the log has them
                for (var e : logged(level, sim.ticks() + 1, Long.MAX_VALUE)) {
                    if (e.dimension().equals(level.dimension())) {
                        sim.queue(commandOf(e));
                    }
                }
            } else { // a new world: the first run lets the air settle over the land, ending now
                long first = now - spinup(ws);
                sim.setTicks(first);
                runs.add(WeatherRuns.Start.first(first));
                advance(sim, level, now);
            }
            data.sim = sim;
            SIMS.put(level.dimension(), sim);
            resumeSpinup(level, sim, runs);
            RingBearerApi.LOG.info("[weather] {}'s weather: {} x {} cells, {} storms, ready in {} ms", world.name(), sim.t.nx,
                    sim.t.nz, sim.storms().size(), (System.nanoTime() - start) / 1_000_000);
        }, Util.backgroundExecutor()).whenComplete((v, e) -> {
            BUSY.remove(level.dimension());
            if (e != null) {
                RingBearerApi.LOG.error("[weather] couldn't build the weather model", e);
            }
        });
    }

    /** Ticks a run lasts before the next takes over ({@code run_days} of game time, whole steps). */
    public static long runTicks(WeatherSettings s) {
        return Math.max(s.stepTicks, Math.round(s.runDays * 24000 / s.stepTicks) * s.stepTicks);
    }

    /** Ticks a run spins up beside the one in force ({@code spinup_days}, whole steps, at most a run). */
    public static long spinup(WeatherSettings s) {
        return Math.min(runTicks(s), Math.max(s.stepTicks, Math.round(s.spinupDays * 24000 / s.stepTicks) * s.stepTicks));
    }

    /** The first run boundary after game tick {@code t}. */
    static long nextBoundary(long t, WeatherSettings s) {
        long run = runTicks(s);
        return Math.floorDiv(t, run) * run + run;
    }

    /**
     * Steps a model to game time {@code target}: each step with the day time the shared clock gives for its end
     * ({@code WorldClock}), the commands queued for it applied first, the step's random numbers from the seed and its
     * time. The live model and a replay both come here, so they agree exactly.
     */
    public static void advance(WeatherSim sim, Level level, long target) {
        long st = sim.t.settings().stepTicks;
        while (sim.ticks() < target) {
            long next = sim.ticks() + st;
            sim.step(WorldClock.dayTimeAt(level.getServer(), next));
        }
    }

    /**
     * Steps a level's live weather to {@code target}, run by run: {@code spinup_days} before each run boundary a
     * fresh run starts beside the one in force (recorded in {@link WeatherRuns}: its storms, nothing else), and at
     * the boundary it takes over.
     */
    static void advanceLive(ServerLevel level, long target) {
        WeatherRuns runs = RUNS.get(level.dimension());
        WeatherSim live = SIMS.get(level.dimension());
        if (live == null) {
            return;
        }
        WeatherSettings s = live.t.settings();
        long st = s.stepTicks;
        java.util.Queue<WeatherSim.Command> inbox = INBOX.computeIfAbsent(level.dimension(),
                k -> new java.util.concurrent.ConcurrentLinkedQueue<>());
        while (live != null && live.ticks() < target) {
            long t = live.ticks();
            long boundary = nextBoundary(t, s);
            WeatherSim next = NEXT.get(level.dimension());
            for (WeatherSim.Command c; (c = inbox.poll()) != null; ) {
                live.queue(c);
                if (next != null) {
                    next.queue(c);
                }
            }
            if (next == null && runs != null && t >= boundary - spinup(s) && runs.takingOverAt(boundary) == null) {
                List<WeatherSim.Command> pending = live.pendingCommands();
                WeatherRuns.Start start = WeatherRuns.Start.of(live.state(), pending, boundary);
                runs.add(start);
                next = new WeatherSim(live.t, live.seed());
                next.restore(start.state());
                for (WeatherSim.Command c : pending) {
                    next.queue(c);
                }
                NEXT.put(level.dimension(), next);
            }
            long day = WorldClock.dayTimeAt(level.getServer(), t + st);
            live.step(day);
            if (next != null) {
                next.step(day);
                if (next.ticks() >= boundary) { // the fresh run takes over
                    NEXT.remove(level.dimension());
                    SIMS.put(level.dimension(), next);
                    WeatherData data = DATA.get(level.dimension());
                    if (data != null) {
                        data.sim = next;
                    }
                    live = next;
                }
            }
        }
    }

    /**
     * The model came back (a load, a rewind) in the middle of a spin-up: the run spinning up beside it is rebuilt from
     * where it started, as it was played.
     */
    private static void resumeSpinup(Level level, WeatherSim live, WeatherRuns runs) {
        NEXT.remove(level.dimension());
        WeatherRuns.Start next = runs.takingOverAt(nextBoundary(live.ticks(), live.t.settings()));
        if (next != null && next.start() <= live.ticks()) {
            NEXT.put(level.dimension(), replay(level, live.t, live.seed(), next, live.ticks()));
        }
    }

    /**
     * A run started fresh at its start, given the commands it carried in and those logged since (a command is logged
     * at the game tick it was given, never before the live model's tick then), stepped to {@code t}.
     */
    public static WeatherSim replay(Level level, Terrain terrain, long seed, WeatherRuns.Start run, long t) {
        WeatherSim sim = new WeatherSim(terrain, seed);
        sim.restore(run.state());
        for (WeatherSim.Command c : run.carried()) {
            sim.queue(c);
        }
        for (var e : logged(level, run.start(), t)) {
            if (e.dimension().equals(level.dimension())) {
                sim.queue(commandOf(e));
            }
        }
        long st = terrain.settings().stepTicks;
        advance(sim, level, Math.floorDiv(t, st) * st);
        return sim;
    }

    /**
     * The weather as it was at game time {@code t} (time travel, a rewound world): the run in force then, started
     * fresh, with the logged weather commands since, stepped forward as the live model was. Null if no run reaches
     * back that far (a world older than its weather runs) or the tick is further ahead than one run. Heavy (up to
     * {@code run_days + spinup_days} of steps, a few seconds): call off the server thread.
     */
    public static WeatherSim rebuild(ServerLevel level, long t) {
        WeatherSim live = SIMS.get(level.dimension());
        WeatherRuns runs = RUNS.get(level.dimension());
        WeatherRuns.Start run = runs == null ? null : runs.covering(t);
        WeatherSettings s = live == null ? settings(level) : live.t.settings();
        if (live == null || run == null || t - run.start() > runTicks(s) + spinup(s)) {
            return null; // the far future isn't written yet: no run covers it
        }
        return replay(level, live.t, live.seed(), run, t);
    }

    /**
     * For GameTests: plays {@code live} to {@code target} in {@code level} exactly as the live weather is played (runs
     * spun up and switched, {@code commands} given as the {@code /lotr_weather} commands give them), recording runs
     * in {@code runs}. Returns the model in force at the end. The level must have no weather of its own.
     */
    public static WeatherSim playForTest(ServerLevel level, WeatherSim live, WeatherRuns runs, long target,
            List<WeatherSim.Command> commands) {
        ResourceKey<Level> key = level.dimension();
        if (SIMS.containsKey(key) && SIMS.get(key) != live) {
            throw new IllegalStateException("the level has weather of its own");
        }
        BUSY.put(key, true); // its own weather tick leaves it alone meanwhile
        try {
            SIMS.put(key, live);
            RUNS.put(key, runs);
            resumeSpinup(level, live, runs); // as a reload does
            for (WeatherSim.Command c : commands) {
                command(level, c);
            }
            advanceLive(level, target);
            return SIMS.get(key);
        } finally {
            SIMS.remove(key);
            RUNS.remove(key);
            NEXT.remove(key);
            INBOX.remove(key);
            BUSY.remove(key);
        }
    }

    /** The run a past tick's weather comes from (its start), or MIN_VALUE. */
    static long runOf(ServerLevel level, long t) {
        WeatherRuns runs = RUNS.get(level.dimension());
        WeatherRuns.Start run = runs == null ? null : runs.covering(t);
        return run == null ? Long.MIN_VALUE : run.start();
    }

    /**
     * Gives a command to the live model (applied before its next step, handed over by the stepping thread) and logs it
     * for replays. Server thread; {@code c.gameTime()} is the level's game time now.
     */
    public static void command(ServerLevel level, WeatherSim.Command c) {
        if (SIMS.get(level.dimension()) == null) {
            return;
        }
        INBOX.computeIfAbsent(level.dimension(), k -> new java.util.concurrent.ConcurrentLinkedQueue<>()).add(c);
        net.minecraft.nbt.CompoundTag data = new net.minecraft.nbt.CompoundTag();
        data.putString("kind", c.kind());
        data.putDouble("x", c.x());
        data.putDouble("z", c.z());
        data.putDouble("value", c.value());
        if (c.storm() != null) {
            Storm.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, c.storm()).result()
                    .ifPresent(t -> data.put("storm", t));
        }
        com.porcupinestudios.ringbearer.api.history.HistoryLog.get(level.getServer()).append(
                new com.porcupinestudios.ringbearer.api.history.HistoryEntry(c.gameTime(), COMMAND, level.dimension(),
                        java.util.Optional.empty(), data));
    }

    /** The weather commands logged between two game ticks (and those logged under the LOTR port's old id). */
    private static List<com.porcupinestudios.ringbearer.api.history.HistoryEntry> logged(Level level, long from, long to) {
        var log = com.porcupinestudios.ringbearer.api.history.HistoryLog.get(level.getServer());
        List<com.porcupinestudios.ringbearer.api.history.HistoryEntry> out = new java.util.ArrayList<>(
                log.between(from, to, LEGACY_COMMAND));
        out.addAll(log.between(from, to, COMMAND));
        out.sort(java.util.Comparator.comparingLong(com.porcupinestudios.ringbearer.api.history.HistoryEntry::gameTime));
        return out;
    }

    private static WeatherSim.Command commandOf(com.porcupinestudios.ringbearer.api.history.HistoryEntry e) {
        var d = e.data();
        Storm storm = d.contains("storm") ? Storm.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, d.get("storm"))
                .result().orElse(null) : null;
        return new WeatherSim.Command(e.gameTime(), d.getString("kind"), storm, d.getDouble("x"), d.getDouble("z"),
                d.getDouble("value"));
    }

    /** Reads the storm walls sent by commands up to game tick {@code upTo} from the history log. */
    private static void loadForced(ServerLevel level, long upTo) {
        List<StormWalls.Forced> out = new java.util.ArrayList<>();
        for (var e : logged(level, Long.MIN_VALUE, upTo)) {
            if (e.dimension().equals(level.dimension()) && "storm_wall".equals(e.data().getString("kind"))) {
                out.add(new StormWalls.Forced(e.gameTime(), e.data().getDouble("x")));
            }
        }
        FORCED.put(level.dimension(), List.copyOf(out));
    }

    /**
     * Sends a storm wall (a highstorm) from {@code originX} now, besides the schedule's: logged in the world history,
     * so replays and time travellers see it. Server thread.
     */
    public static void sendStormWall(ServerLevel level, double originX) {
        command(level, new WeatherSim.Command(level.getGameTime(), "storm_wall", null, originX, 0, 0));
        List<StormWalls.Forced> now = new java.util.ArrayList<>(FORCED.getOrDefault(level.dimension(), List.of()));
        now.add(new StormWalls.Forced(level.getGameTime(), originX));
        FORCED.put(level.dimension(), List.copyOf(now));
    }

    /** The world was rolled back to {@code toTime}: the weather goes back with it. */
    private static void rewind(com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent event) {
        PAST.clear();
        for (ServerLevel level : event.server().getAllLevels()) {
            if (FORCED.containsKey(level.dimension())) {
                loadForced(level, event.toTime());
            }
        }
        INBOX.clear(); // commands given after the tick rewound to are gone with it
        for (ServerLevel level : event.server().getAllLevels()) {
            WeatherSim live = SIMS.get(level.dimension());
            if (live == null) {
                continue;
            }
            WeatherSim back = rebuild(level, event.toTime());
            if (back != null) {
                SIMS.put(level.dimension(), back);
                WeatherData data = DATA.get(level.dimension());
                if (data != null) {
                    data.sim = back;
                }
                RUNS.get(level.dimension()).dropAfter(event.toTime());
                resumeSpinup(level, back, RUNS.get(level.dimension()));
            }
        }
    }

    /** Forgets the past weather built for a player (they moved in time: it is rebuilt for their new moment). */
    public static void forgetPast(java.util.UUID player) {
        PAST.remove(player);
    }

    /**
     * Whether the weather of game tick {@code t} can be rebuilt in a level, and from which run: the run's start, or
     * empty (before the weather's first run, or no simulated weather there).
     */
    public static java.util.OptionalLong runStart(ServerLevel level, long t) {
        long start = runOf(level, t);
        return start == Long.MIN_VALUE ? java.util.OptionalLong.empty() : java.util.OptionalLong.of(start);
    }

    /**
     * The weather snapshot for a player: the present's, or for a time traveller the moment they are in (rebuilt off
     * the server thread; null until ready).
     */
    private static WeatherSim.Snapshot snapshotFor(ServerLevel level, ServerPlayer p, WeatherSim live) {
        java.util.OptionalLong when = com.porcupinestudios.ringbearer.api.provider.Providers.timeOf(p);
        java.util.UUID id = p.getUUID();
        if (when.isEmpty()) {
            PAST.remove(id);
            return live.snapshot();
        }
        long t = when.getAsLong();
        long st = live.t.settings().stepTicks;
        long target = Math.floorDiv(t, st) * st;
        WeatherSim past = PAST.get(id);
        if (PAST_BUSY.putIfAbsent(id, true) == null) {
            WeatherSim from = past;
            // a new run in force since this one was built: rebuild, so the traveller sees the weather that was played
            boolean fresh = from == null || from.ticks() > target || target - from.ticks() > 4 * 24000
                    || runOf(level, target) != runOf(level, from.ticks());
            if (fresh || from.ticks() < target) {
                CompletableFuture.runAsync(() -> {
                    if (fresh) {
                        WeatherSim r = rebuild(level, t);
                        if (r != null) {
                            PAST.put(id, r);
                        }
                    } else {
                        advance(from, level, target);
                    }
                }, Util.backgroundExecutor()).whenComplete((v, e) -> PAST_BUSY.remove(id));
            } else {
                PAST_BUSY.remove(id);
            }
        }
        return past == null ? null : past.snapshot();
    }

    private static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            SIMS.remove(level.dimension());
        }
    }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        WeatherSim sim = SIMS.get(level.dimension());
        if (sim == null) {
            return;
        }
        WeatherSettings s = sim.t.settings();
        long time = level.getGameTime();
        long target = Math.floorDiv(time, s.stepTicks) * s.stepTicks;
        if (sim.ticks() < target && BUSY.putIfAbsent(level.dimension(), true) == null) {
            WorldClock.sync(level.getServer()); // a day time set this tick is anchored before the step reads it
            CompletableFuture.runAsync(() -> advanceLive(level, target), Util.backgroundExecutor())
                    .whenComplete((v, e) -> {
                        BUSY.remove(level.dimension());
                        if (e != null) {
                            RingBearerApi.LOG.error("[weather] a weather step failed", e);
                        }
                    });
        }
        if (time % 20 != 0) {
            return;
        }
        boolean sky = time % 100 == 0;
        for (ServerPlayer p : level.players()) {
            if (CLIMATE_SENT.add(p.getUUID())) {
                PacketDistributor.sendToPlayer(p, climate(sim.t, 2));
            }
            WeatherSim.Snapshot snap = snapshotFor(level, p, sim); // a time traveller's is the past's
            if (snap == null) {
                continue;
            }
            // the model's place for the player; what is sent for the sky is moved back round them (cube-sphere worlds)
            double[] m = sim.t.map.toModel(p.getX(), p.getZ());
            if (sky) {
                float ox = (float) (p.getX() - m[0]);
                float oz = (float) (p.getZ() - m[1]);
                PacketDistributor.sendToPlayer(p, new WeatherNet.Storms(stormsInSight(snap, m[0], m[1]).stream()
                        .map(v -> ox == 0 && oz == 0 ? v : new WeatherNet.StormView(v.kind(), v.x() + ox, v.z() + oz,
                                v.radius(), v.depth(), v.age(), v.life(), v.mx(), v.mz(), v.id()))
                        .toList()));
                WeatherNet.CloudMap clouds = cloudMap(snap, m[0], m[1], s);
                PacketDistributor.sendToPlayer(p, ox == 0 && oz == 0 ? clouds
                        : new WeatherNet.CloudMap(clouds.n(), clouds.x0() + ox, clouds.z0() + oz, clouds.cell(),
                                clouds.cells()));
            }
            long when = com.porcupinestudios.ringbearer.api.provider.Providers.timeOf(p).orElse(level.getGameTime());
            LocalWeather w = traits(level, p.getX(), p.getY(), p.getZ(), inWorld(sim.t.map, p.getX(), p.getZ(),
                    LocalWeather.at(snap, m[0], p.getY(), m[1], sim.t.map.seaLevel(), level.getGameTime(),
                            blizzardBoost(level, p.blockPosition(), s))));
            List<StormWalls.Passage> walls = s.stormWalls == null ? List.of()
                    : stormWalls(level, p.getX(), p.getZ(), when);
            StormWalls.Passage wall = walls.isEmpty() ? null : walls.get(0);
            float ahead = -1;
            for (StormWalls.Passage wp : walls) {
                if (wp.distance() > 0 && (ahead < 0 || wp.distance() < ahead)) {
                    ahead = (float) wp.distance();
                }
            }
            if (wall != null) {
                w = StormWalls.apply(s.stormWalls, wall, w);
            }
            PacketDistributor.sendToPlayer(p, new WeatherNet.Local(w.rain(), w.rainLevel(s), w.thunder(), w.windU(),
                    w.windV(), w.cloud(), w.temperature(), w.dust(), w.ash(), w.fog(), w.blizzard(),
                    wall == null ? 0 : (float) wall.intensity(), ahead));
            // hail stings those caught out in a severe storm with their heads bare (weather/Severity)
            if (Severity.hail(w.thunder(), w.temperature()) && !p.isCreative() && !p.isSpectator()
                    && p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()
                    && level.canSeeSky(p.blockPosition().above())) {
                var sev = s.clouds.has("severity") ? s.clouds.getAsJsonObject("severity") : new com.google.gson.JsonObject();
                if (level.random.nextFloat() < net.minecraft.util.GsonHelper.getAsFloat(sev, "hail_damage_chance", 0.12f)) {
                    p.hurt(level.damageSources().generic(), net.minecraft.util.GsonHelper.getAsFloat(sev, "hail_damage", 1));
                }
            }
            if (w.thunder() > 0.3f && level.random.nextFloat() < w.thunder() * s.lightningPerMinute / 3) {
                strike(level, p);
            }
        }
    }

    /**
     * The climate map for the seasons' colours: each cell's winter and summer mean temperature (the base
     * temperature, less or plus the seasonal swing, larger inland) and its humidity, every {@code step}-th cell.
     */
    public static WeatherNet.Climate climate(Terrain t, int step) {
        WeatherSettings s = t.settings();
        int nx = (t.nx + step - 1) / step;
        int nz = (t.nz + step - 1) / step;
        byte[] w = new byte[nx * nz];
        byte[] su = new byte[nx * nz];
        byte[] h = new byte[nx * nz];
        for (int j = 0; j < nz; j++) {
            for (int i = 0; i < nx; i++) {
                int c = t.at(i * step, j * step);
                double lat = Math.abs(t.seasonScale[c / t.nx]);
                double swing = (s.seasonCoast + (s.seasonInland - s.seasonCoast) * t.inland[c]) * lat;
                int k = j * nx + i;
                double extra = (s.winterExtraCoast + (s.winterExtraInland - s.winterExtraCoast) * t.inland[c]) * lat;
                w[k] = (byte) Math.clamp(Math.round(t.baseTemp[c] - swing - extra + 64), 0, 255);
                su[k] = (byte) Math.clamp(Math.round(t.baseTemp[c] + swing + 64), 0, 255);
                h[k] = (byte) Math.clamp(Math.round(t.humidity[c] * 255), 0, 255);
            }
        }
        return new WeatherNet.Climate(nx, nz, (float) (t.x0 + t.cell / 2.0), (float) (t.z0 + t.cell / 2.0),
                t.cell * step, w, su, h);
    }

    /** How much more the land here makes of a blizzard ({@code blizzard_boost} by biome id or prefix*). */
    static double blizzardBoost(ServerLevel level, BlockPos pos, WeatherSettings s) {
        var key = level.getBiome(pos).unwrapKey();
        if (key.isEmpty()) {
            return 1;
        }
        return WeatherSettings.byBiome(s.blizzardBoost, key.get().location().getPath(), 1);
    }

    /**
     * The clouds round a place for the sky ({@code cloud_map_km} each way, whole model cells): the eight cloud bytes of
     * each cell and its rain, for net/WeatherNet.CloudMap. ~10 KB before deflating.
     */
    public static WeatherNet.CloudMap cloudMap(WeatherSim.Snapshot snap, double x, double z, WeatherSettings s) {
        Terrain t = snap.t();
        int half = (int) Math.ceil(net.minecraft.util.GsonHelper.getAsDouble(s.clouds, "cloud_map_km", 420) * 1000 / s.metresPerBlock / t.cell);
        int n = 2 * half + 1;
        int ci = (int) Math.round(t.cellX(x));
        int cj = (int) Math.round(t.cellZ(z));
        int i0 = ci - half;
        int j0 = cj - half;
        int stride = WeatherNet.CloudMap.CELL;
        byte[] out = new byte[n * n * stride];
        byte[] sky = snap.sky();
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int gi = i0 + i;
                int gj = j0 + j;
                if (gi < 0 || gj < 0 || gi >= t.nx || gj >= t.nz) {
                    continue; // off the map: clear
                }
                int c = gj * t.nx + gi;
                System.arraycopy(sky, c * Clouds.STRIDE, out, (j * n + i) * stride, Clouds.STRIDE);
                out[(j * n + i) * stride + Clouds.STRIDE] = (byte) Math.clamp(Math.round(snap.rain()[c] * 20), 0, 255);
                out[(j * n + i) * stride + Clouds.STRIDE + 1] = (byte) Math.clamp(Math.round(t.height[c] / 25), 0, 255);
            }
        }
        return new WeatherNet.CloudMap(n, (float) t.blockX(i0), (float) t.blockZ(j0), t.cell, out);
    }

    private static final Map<ResourceKey<Level>, Forecast.Result> FORECASTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, java.util.concurrent.CompletableFuture<Forecast.Result>> MAKING =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, java.util.List<java.util.UUID>> WAITING = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * {@code /<world>_weather forecast} ({@code /lotr_weather forecast}): the forecast where you stand, from the ensemble made this period (weather/Forecast); the
     * first to ask in a period starts it (a few seconds off the server thread) and is told when it is ready.
     */
    public static int forecast(net.minecraft.commands.CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        WeatherSim sim = SIMS.get(level.dimension());
        if (sim == null || !(src.getEntity() instanceof ServerPlayer p)) {
            src.sendFailure(net.minecraft.network.chat.Component.literal("No simulated weather here."));
            return 0;
        }
        int periodTicks = Math.max(1, net.minecraft.util.GsonHelper.getAsInt(Forecast.data(sim.t.settings()), "period_hours", 6)) * 1000;
        long now = level.getDayTime();
        Forecast.Result r = FORECASTS.get(level.dimension());
        if (r != null && Math.floorDiv(r.madeAt(), periodTicks) == Math.floorDiv(now, periodTicks)) {
            tellForecast(p, r);
            return 1;
        }
        WAITING.computeIfAbsent(level.dimension(), k -> new java.util.concurrent.CopyOnWriteArrayList<>()).add(p.getUUID());
        if (!MAKING.containsKey(level.dimension())) {
            var key = level.dimension();
            var server = level.getServer();
            long start = Math.floorDiv(now, periodTicks) * periodTicks;
            var job = java.util.concurrent.CompletableFuture.supplyAsync(() -> Forecast.make(sim, Math.max(start, now)),
                    net.minecraft.Util.backgroundExecutor());
            MAKING.put(key, job);
            job.whenComplete((made, err) -> server.execute(() -> {
                MAKING.remove(key);
                if (err != null) {
                    RingBearerApi.LOG.error("[weather] the forecast failed", err);
                    return;
                }
                FORECASTS.put(key, made);
                var waiting = WAITING.remove(key);
                for (java.util.UUID id : waiting == null ? java.util.List.<java.util.UUID>of() : waiting) {
                    ServerPlayer w = server.getPlayerList().getPlayer(id);
                    if (w != null) {
                        tellForecast(w, made);
                    }
                }
            }));
        }
        src.sendSuccess(() -> net.minecraft.network.chat.Component.literal("Reading the skies..."), false);
        return 1;
    }

    private static void tellForecast(ServerPlayer p, Forecast.Result r) {
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal("The forecast here (" + r.members() + " runs of the weather):")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        WeatherSim sim = sim(p.serverLevel());
        double[] m = sim == null ? new double[] {p.getX(), p.getZ()} : sim.t.map.toModel(p.getX(), p.getZ());
        for (String line : Forecast.describe(r, m[0], m[1], p.serverLevel().getDayTime())) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(" " + line));
        }
    }

    /** Lightning somewhere within 96 blocks of a player, where it is raining under the storm. */
    private static void strike(ServerLevel level, ServerPlayer p) {
        int x = (int) p.getX() + level.random.nextInt(193) - 96;
        int z = (int) p.getZ() + level.random.nextInt(193) - 96;
        BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z));
        if (!level.isRainingAt(pos) || at(level, x, pos.getY(), z).thunder() < 0.3f) {
            return;
        }
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            level.addFreshEntity(bolt);
        }
    }
}
