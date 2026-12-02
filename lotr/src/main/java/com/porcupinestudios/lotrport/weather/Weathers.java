package com.porcupinestudios.lotrport.weather;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.net.WeatherNet;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.List;
import com.porcupinestudios.ringbearer.api.time.WorldClock;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Runs the weather model for Middle-earth (docs/plans/weather.md): builds it when the level loads (the terrain grid
 * and first wind solve on a background thread), steps it every {@code step_ticks} off the server thread, keeps it in
 * the save ({@link WeatherData}), sends each player the weather where they stand every second, and throws lightning
 * under thunderstorms. The gameplay hooks (rain at a block, snow and cauldrons, no world-wide weather cycle) are in
 * {@code mixin/WeatherMixin} and read {@link #at}. {@code /lotr_weather}: the weather here; ops: {@code storm},
 * {@code thunderstorm}, {@code clear}.
 */
public final class Weathers {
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
    public static final ResourceLocation COMMAND = LotrPort.id("weather_command");

    private Weathers() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new WeatherSettings.Loader()));
        // the seasons ride on the weather model (season/Seasons)
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(
                new com.porcupinestudios.lotrport.season.Seasons.Loader()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) ->
                com.porcupinestudios.lotrport.season.Seasons.learnBiomes(e.getServer().registryAccess()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.RegisterCommandsEvent e) ->
                com.porcupinestudios.lotrport.season.Seasons.registerCommands(e.getDispatcher()));
        com.porcupinestudios.lotrport.season.Crops.register();
        NeoForge.EVENT_BUS.addListener(Weathers::load);
        NeoForge.EVENT_BUS.addListener(Weathers::unload);
        NeoForge.EVENT_BUS.addListener(Weathers::tick);
        NeoForge.EVENT_BUS.addListener(Weathers::commands);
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
        WeatherSettings s = WeatherSettings.get();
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

    /** Whether this level's weather is the model's (Middle-earth, the option on). */
    public static boolean simulated(Level level) {
        return level instanceof ServerLevel sl && LotrConfig.WEATHER_SIMULATED.get() && LotrDimensions.isMiddleEarth(sl)
                && LotrDimensions.middleEarth(sl.getServer()) == sl; // the one Middle-earth of this world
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
        return traits(level, x, y, z,
                LocalWeather.at(sim.snapshot(), x, y, z, MiddleEarthMap.get().seaLevel(), level.getGameTime()));
    }

    /** The land's own weather near the ground ({@code biome_weather}): forests' still air, marsh fog, plains' wind. */
    public static LocalWeather traits(Level level, double x, double y, double z, LocalWeather w) {
        var map = WeatherSettings.get().biomeWeather;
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
        return sunHidden(sim.snapshot(), x, z);
    }

    /** {@link #sunHidden(Level, double, double)} on a snapshot of the model. */
    public static boolean sunHidden(WeatherSim.Snapshot snap, double x, double z) {
        return snap.t().sample(snap.ash(), x, z) >= WeatherSettings.get().ashShade;
    }

    /** Whether it rains at a column of a simulated level (cheap: for checks every tick). */
    public static boolean rainingAt(Level level, double x, double z) {
        WeatherSim sim = sim(level);
        return sim != null && LocalWeather.raining(sim.snapshot(), x, z, level.getGameTime());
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
            float water = sim.t.sample(sim.t.water, x, z);
            double gust = Math.min(1, 0.2 + 0.5 * w.thunder() + 0.05 * Math.min(4, w.rain()));
            return java.util.Optional.of(new com.porcupinestudios.ringbearer.api.provider.Wind(w.windU(), w.windV(),
                    gust, water > 0.5 ? 0.0002 : 0.05));
        }
        float[] c = clientWind.get();
        return c == null ? java.util.Optional.empty()
                : java.util.Optional.of(new com.porcupinestudios.ringbearer.api.provider.Wind(c[0], c[1], c[2], 0.05));
    }

    /** Builds a model for the map with this level's biomes (their temperature and dryness). */
    public static WeatherSim build(Level level, long seed) {
        MiddleEarthMap map = MiddleEarthMap.get();
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        List<MiddleEarthMap.Entry> entries = map.biomes();
        float[] temp = new float[Math.max(256, entries.size())];
        boolean[] dry = new boolean[temp.length];
        float[] wet = new float[temp.length];
        WeatherSettings s = WeatherSettings.get();
        for (int i = 0; i < entries.size(); i++) {
            ResourceLocation id = ResourceLocation.parse(entries.get(i).id());
            Biome b = registry.get(id);
            temp[i] = b == null ? 0.8f : b.getBaseTemperature();
            double c = WeatherSettings.byBiome(s.biomeTemperature, id.getPath(), Double.NaN);
            if (!Double.isNaN(c)) {
                temp[i] = s.vanillaTemperature(c);
            }
            dry[i] = b != null && !b.hasPrecipitation();
            wet[i] = b == null ? 0.5f : b.hasPrecipitation() ? b.getModifiedClimateSettings().downfall() : 0;
        }
        Terrain t = new Terrain(map, s, temp, dry, wet);
        return new WeatherSim(t, seed);
    }

    private static void load(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !simulated(level)) {
            return;
        }
        WeatherData data = level.getDataStorage().computeIfAbsent(WeatherData.FACTORY, WeatherData.FILE);
        WeatherRuns runs = level.getDataStorage().computeIfAbsent(WeatherRuns.FACTORY, WeatherRuns.FILE);
        RUNS.put(level.dimension(), runs);
        DATA.put(level.dimension(), data);
        long seed = level.getSeed();
        long st = WeatherSettings.get().stepTicks;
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
                for (var e : com.porcupinestudios.ringbearer.api.history.HistoryLog.get(level.getServer())
                        .between(sim.ticks() + 1, Long.MAX_VALUE, COMMAND)) {
                    if (e.dimension().equals(level.dimension())) {
                        sim.queue(commandOf(e));
                    }
                }
            } else { // a new world: the first run lets the air settle over the land, ending now
                long first = now - spinup(WeatherSettings.get());
                sim.setTicks(first);
                runs.add(WeatherRuns.Start.first(first));
                advance(sim, level, now);
            }
            data.sim = sim;
            SIMS.put(level.dimension(), sim);
            resumeSpinup(level, sim, runs);
            LotrPort.LOG.info("[weather] Middle-earth's weather: {} x {} cells, {} storms, ready in {} ms", sim.t.nx,
                    sim.t.nz, sim.storms().size(), (System.nanoTime() - start) / 1_000_000);
        }, Util.backgroundExecutor()).whenComplete((v, e) -> {
            BUSY.remove(level.dimension());
            if (e != null) {
                LotrPort.LOG.error("[weather] couldn't build the weather model", e);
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
        long st = WeatherSettings.get().stepTicks;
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
        WeatherSettings s = WeatherSettings.get();
        long st = s.stepTicks;
        WeatherRuns runs = RUNS.get(level.dimension());
        WeatherSim live = SIMS.get(level.dimension());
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
        WeatherRuns.Start next = runs.takingOverAt(nextBoundary(live.ticks(), WeatherSettings.get()));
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
        for (var e : com.porcupinestudios.ringbearer.api.history.HistoryLog.get(level.getServer())
                .between(run.start(), t, COMMAND)) {
            if (e.dimension().equals(level.dimension())) {
                sim.queue(commandOf(e));
            }
        }
        long st = WeatherSettings.get().stepTicks;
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
        WeatherSettings s = WeatherSettings.get();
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
    static void command(ServerLevel level, WeatherSim.Command c) {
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

    private static WeatherSim.Command commandOf(com.porcupinestudios.ringbearer.api.history.HistoryEntry e) {
        var d = e.data();
        Storm storm = d.contains("storm") ? Storm.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, d.get("storm"))
                .result().orElse(null) : null;
        return new WeatherSim.Command(e.gameTime(), d.getString("kind"), storm, d.getDouble("x"), d.getDouble("z"),
                d.getDouble("value"));
    }

    /** The world was rolled back to {@code toTime}: the weather goes back with it. */
    private static void rewind(com.porcupinestudios.ringbearer.api.history.HistoryRewindEvent event) {
        PAST.clear();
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
        long st = WeatherSettings.get().stepTicks;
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
        WeatherSettings s = WeatherSettings.get();
        long time = level.getGameTime();
        long target = Math.floorDiv(time, s.stepTicks) * s.stepTicks;
        if (sim.ticks() < target && BUSY.putIfAbsent(level.dimension(), true) == null) {
            WorldClock.sync(level.getServer()); // a day time set this tick is anchored before the step reads it
            CompletableFuture.runAsync(() -> advanceLive(level, target), Util.backgroundExecutor())
                    .whenComplete((v, e) -> {
                        BUSY.remove(level.dimension());
                        if (e != null) {
                            LotrPort.LOG.error("[weather] a weather step failed", e);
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
            if (sky) {
                PacketDistributor.sendToPlayer(p, new WeatherNet.Storms(stormsInSight(snap, p.getX(), p.getZ())));
            }
            LocalWeather w = traits(level, p.getX(), p.getY(), p.getZ(), LocalWeather.at(snap, p.getX(), p.getY(),
                    p.getZ(), MiddleEarthMap.get().seaLevel(), level.getGameTime(), blizzardBoost(level, p.blockPosition(), s)));
            PacketDistributor.sendToPlayer(p, new WeatherNet.Local(w.rain(), w.rainLevel(s), w.thunder(), w.windU(),
                    w.windV(), w.cloud(), w.temperature(), w.dust(), w.ash(), w.fog(), w.blizzard()));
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
        WeatherSettings s = WeatherSettings.get();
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

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lotr_weather")
                .executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    var pos = ctx.getSource().getPosition();
                    if (SIMS.get(level.dimension()) == null) {
                        ctx.getSource().sendFailure(Component.literal(simulated(level)
                                ? "The weather model is still being built." : "No simulated weather here."));
                        return 0;
                    }
                    LocalWeather w = at(level, pos.x, pos.y, pos.z);
                    double speed = Math.hypot(w.windU(), w.windV());
                    double from = (Math.toDegrees(Math.atan2(-w.windU(), w.windV())) + 360) % 360;
                    ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                            "%.1f C, wind %.0f m/s from %s, cloud %d%%, rain %.1f mm/h%s%s; %d storms",
                            w.temperature(), speed, compass(from), Math.round(w.cloud() * 100), w.rain(),
                            w.thunder() > 0 ? ", thunder" : "", (w.dust() > 0.2 ? ", dust" : "") + (w.ash() > 0.1
                                    ? ", ash" : "") + (w.fog() > 0.2 ? ", fog" : ""),
                            SIMS.get(level.dimension()).snapshot().storms().size())), false);
                    return 1;
                })
                .then(Commands.literal("storm").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("depth", DoubleArgumentType.doubleArg(2, 40))
                                .executes(ctx -> storm(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "depth"), 0, 0))
                                .then(Commands.argument("east", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("south", DoubleArgumentType.doubleArg())
                                                .executes(ctx -> storm(ctx.getSource(),
                                                        DoubleArgumentType.getDouble(ctx, "depth"),
                                                        DoubleArgumentType.getDouble(ctx, "east"),
                                                        DoubleArgumentType.getDouble(ctx, "south")))))))
                .then(Commands.literal("thunderstorm").requires(src -> src.hasPermission(2))
                        .executes(ctx -> thunderstorm(ctx.getSource(), 0, 0))
                        .then(Commands.argument("east", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("south", DoubleArgumentType.doubleArg())
                                        .executes(ctx -> thunderstorm(ctx.getSource(),
                                                DoubleArgumentType.getDouble(ctx, "east"),
                                                DoubleArgumentType.getDouble(ctx, "south"))))))
                .then(Commands.literal("darkness").requires(src -> src.hasPermission(2))
                        .executes(ctx -> darkness(ctx.getSource(), WeatherSettings.get().darknessDays))
                        .then(Commands.argument("days", DoubleArgumentType.doubleArg(0, 100))
                                .executes(ctx -> darkness(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "days")))))
                .then(Commands.literal("clear").requires(src -> src.hasPermission(2)).executes(ctx -> {
                    WeatherSim sim = SIMS.get(ctx.getSource().getLevel().dimension());
                    if (sim == null) {
                        return 0;
                    }
                    var pos = ctx.getSource().getPosition();
                    ServerLevel lv = ctx.getSource().getLevel();
                    int n = (int) sim.snapshot().storms().stream()
                            .filter(st -> Math.hypot(st.x - pos.x, st.z - pos.z) < 30000).count();
                    command(lv, new WeatherSim.Command(lv.getGameTime(), "clear", null, pos.x, pos.z, 30000));
                    ctx.getSource().sendSuccess(() -> Component.literal(n + " storms taken away."), true);
                    return Math.max(1, n);
                })));
    }

    /**
     * The Darkness out of Mordor for {@code days} game days (0 ends it): Orodruin pours out ash and a wind from the
     * east carries it west over Gondor and Rohan, as before the siege of Minas Tirith.
     */
    private static int darkness(net.minecraft.commands.CommandSourceStack src, double days) {
        WeatherSim sim = SIMS.get(src.getLevel().dimension());
        if (sim == null) {
            src.sendFailure(Component.literal("No simulated weather here."));
            return 0;
        }
        command(src.getLevel(), new WeatherSim.Command(src.getLevel().getGameTime(), "darkness", null, 0, 0, days));
        src.sendSuccess(() -> Component.literal(days <= 0 ? "The Darkness out of Mordor is lifting."
                : "A Darkness comes out of Mordor for " + days + " days."), true);
        return 1;
    }

    /** A low of {@code depth} hPa, {@code east, south} blocks from the command's position. */
    private static int storm(net.minecraft.commands.CommandSourceStack src, double depth, double east, double south) {
        WeatherSim sim = SIMS.get(src.getLevel().dimension());
        if (sim == null) {
            return 0;
        }
        var pos = src.getPosition();
        command(src.getLevel(), new WeatherSim.Command(src.getLevel().getGameTime(), "storm",
                new Storm(Storm.CYCLONE, pos.x + east, pos.z + south, 9000, depth, 0, 0, 1, 0, 0), 0, 0, 0));
        src.sendSuccess(() -> Component.literal("A low of " + depth + " hPa is centred "
                + (east == 0 && south == 0 ? "here." : (int) east + " east, " + (int) south + " south.")), true);
        return 1;
    }

    /** A thunderstorm {@code east, south} blocks from the command's position. */
    private static int thunderstorm(net.minecraft.commands.CommandSourceStack src, double east, double south) {
        WeatherSim sim = SIMS.get(src.getLevel().dimension());
        if (sim == null) {
            return 0;
        }
        var pos = src.getPosition();
        command(src.getLevel(), new WeatherSim.Command(src.getLevel().getGameTime(), "storm",
                new Storm(Storm.THUNDERSTORM, pos.x + east, pos.z + south, WeatherSettings.get().convectionRadius, 1,
                        0.5, 4, 1, 0, 0), 0, 0, 0));
        src.sendSuccess(() -> Component.literal("A thunderstorm builds "
                + (east == 0 && south == 0 ? "overhead." : (int) east + " east, " + (int) south + " south.")), true);
        return 1;
    }

    private static String compass(double from) {
        String[] names = { "the north", "the north-east", "the east", "the south-east", "the south", "the south-west",
                "the west", "the north-west" };
        return names[(int) Math.round(from / 45) % 8];
    }
}
