package com.porcupinestudios.lotrport.weather;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.net.WeatherNet;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.Util;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.util.GsonHelper;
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
    private static final Map<ResourceKey<Level>, WeatherHistory> HISTORY = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, WeatherData> DATA = new ConcurrentHashMap<>();
    /** The weather of the moment each time traveller is in (rebuilt from keyframes), and those being worked out. */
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
        Clock.register();
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) ->
                CLIMATE_SENT.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) ->
                CLIMATE_SENT.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(Weathers::rewind);
        NeoForge.EVENT_BUS.addListener((com.porcupinestudios.ringbearer.api.history.TimeShiftEvent e) -> {
            PAST.remove(e.player().getUUID());
            sendOffset(e.player(), e.time());
        });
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
        WeatherHistory hist = level.getDataStorage().computeIfAbsent(WeatherHistory.FACTORY, WeatherHistory.FILE);
        HISTORY.put(level.dimension(), hist);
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
            } else { // a new world: let the air settle over the land for two days first, ending now
                sim.setTicks(now - 48000);
                advance(sim, level, now, null);
                sim.quantize(); // the first keyframe: any tick from here on can be rebuilt
                hist.add(sim.state(), WeatherSettings.get());
            }
            data.sim = sim;
            SIMS.put(level.dimension(), sim);
            LotrPort.LOG.info("[weather] Middle-earth's weather: {} x {} cells, {} storms, ready in {} ms", sim.t.nx,
                    sim.t.nz, sim.storms().size(), (System.nanoTime() - start) / 1_000_000);
        }, Util.backgroundExecutor()).whenComplete((v, e) -> {
            BUSY.remove(level.dimension());
            if (e != null) {
                LotrPort.LOG.error("[weather] couldn't build the weather model", e);
            }
        });
    }

    /**
     * Steps a model to game time {@code target}: each step with the day time the clock gives for its end
     * ({@link Clock}), the commands queued for it applied first, the step's random numbers from the seed and its
     * time, and the state rounded at each keyframe time (added to {@code hist} when given). The live model and a
     * replay both come here, so they agree exactly.
     */
    public static void advance(WeatherSim sim, Level level, long target, WeatherHistory hist) {
        WeatherSettings s = WeatherSettings.get();
        long st = s.stepTicks;
        long key = Math.max(st, Math.round(s.keyframeDays * 24000 / st) * st);
        while (sim.ticks() < target) {
            long next = sim.ticks() + st;
            sim.step(Clock.dayTimeAt(level, next));
            if (Math.floorMod(next, key) == 0) {
                sim.quantize();
                if (hist != null) {
                    hist.add(sim.state(), s);
                }
            }
        }
    }

    /**
     * The weather as it was at game time {@code t} (time travel, a rewound world): the keyframe before it, with the
     * logged weather commands since, stepped forward as the live model was. Null if no keyframe is that old. Heavy
     * (a few seconds per game day replayed): call off the server thread.
     */
    public static WeatherSim rebuild(ServerLevel level, long t) {
        WeatherSim live = SIMS.get(level.dimension());
        WeatherHistory hist = HISTORY.get(level.dimension());
        if (live == null || hist == null) {
            return null;
        }
        WeatherSim.State k = hist.before(t);
        if (k == null) {
            return null;
        }
        WeatherSim sim = new WeatherSim(live.t, level.getSeed());
        sim.restore(k);
        for (var e : com.porcupinestudios.ringbearer.api.history.HistoryLog.get(level.getServer())
                .between(k.ticks() + 1, t, x -> x.type().equals(COMMAND))) {
            sim.queue(commandOf(e));
        }
        long st = WeatherSettings.get().stepTicks;
        advance(sim, level, Math.floorDiv(t, st) * st, null);
        return sim;
    }

    /** Gives a command to the live model (applied before its next step) and logs it for replays. */
    static void command(ServerLevel level, WeatherSim.Command c) {
        WeatherSim sim = SIMS.get(level.dimension());
        if (sim == null) {
            return;
        }
        sim.queue(c);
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
                HISTORY.get(level.dimension()).dropAfter(event.toTime());
            }
        }
    }

    /** Tells a player how far the date of the moment they are in is from the present's (seasons on the client). */
    private static void sendOffset(ServerPlayer p, java.util.OptionalLong when) {
        long offset = when.isPresent() ? Clock.dayTimeAt(p.serverLevel(), when.getAsLong()) - p.serverLevel().getDayTime()
                : 0;
        PacketDistributor.sendToPlayer(p, new WeatherNet.DayOffset(offset));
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
            boolean fresh = from == null || from.ticks() > target || target - from.ticks() > 4 * 24000;
            if (fresh || from.ticks() < target) {
                CompletableFuture.runAsync(() -> {
                    if (fresh) {
                        WeatherSim r = rebuild(level, t);
                        if (r != null) {
                            PAST.put(id, r);
                        }
                    } else {
                        advance(from, level, target, null);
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
            Clock.sync(level.getServer()); // a day time set this tick is marked before the step reads it
            WeatherHistory hist = HISTORY.get(level.dimension());
            CompletableFuture.runAsync(() -> advance(sim, level, target, hist), Util.backgroundExecutor())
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
                PacketDistributor.sendToPlayer(p, cloudMap(snap, p.getX(), p.getZ(), s));
                if (com.porcupinestudios.ringbearer.api.provider.Providers.timeOf(p).isPresent()) {
                    sendOffset(p, com.porcupinestudios.ringbearer.api.provider.Providers.timeOf(p));
                }
            }
            LocalWeather w = traits(level, p.getX(), p.getY(), p.getZ(), LocalWeather.at(snap, p.getX(), p.getY(),
                    p.getZ(), MiddleEarthMap.get().seaLevel(), level.getGameTime(), blizzardBoost(level, p.blockPosition(), s)));
            PacketDistributor.sendToPlayer(p, new WeatherNet.Local(w.rain(), w.rainLevel(s), w.thunder(), w.windU(),
                    w.windV(), w.cloud(), w.temperature(), w.dust(), w.ash(), w.fog(), w.blizzard()));
            // hail stings those caught out in a severe storm with their heads bare (weather/Severity)
            if (Severity.hail(w.thunder(), w.temperature()) && !p.isCreative() && !p.isSpectator()
                    && p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()
                    && level.canSeeSky(p.blockPosition().above())) {
                var sev = s.clouds.has("severity") ? s.clouds.getAsJsonObject("severity") : new com.google.gson.JsonObject();
                if (level.random.nextFloat() < GsonHelper.getAsFloat(sev, "hail_damage_chance", 0.12f)) {
                    p.hurt(level.damageSources().generic(), GsonHelper.getAsFloat(sev, "hail_damage", 1));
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

    /**
     * The clouds round a place for the sky ({@code cloud_map_km} each way, whole model cells): the eight cloud bytes of
     * each cell and its rain, for net/WeatherNet.CloudMap. ~10 KB before deflating.
     */
    static WeatherNet.CloudMap cloudMap(WeatherSim.Snapshot snap, double x, double z, WeatherSettings s) {
        Terrain t = snap.t();
        int half = (int) Math.ceil(GsonHelper.getAsDouble(s.clouds, "cloud_map_km", 420) * 1000 / s.metresPerBlock / t.cell);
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
     * {@code /lotr_forecast}: the forecast where you stand, from the ensemble made this period (weather/Forecast); the
     * first to ask in a period starts it (a few seconds off the server thread) and is told when it is ready.
     */
    private static int forecast(net.minecraft.commands.CommandSourceStack src) {
        ServerLevel level = src.getLevel();
        WeatherSim sim = SIMS.get(level.dimension());
        if (sim == null || !(src.getEntity() instanceof ServerPlayer p)) {
            src.sendFailure(Component.literal("No simulated weather here."));
            return 0;
        }
        int periodTicks = Math.max(1, GsonHelper.getAsInt(Forecast.data(), "period_hours", 6)) * 1000;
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
                    LotrPort.LOG.error("[weather] the forecast failed", err);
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
        src.sendSuccess(() -> Component.literal("Reading the skies..."), false);
        return 1;
    }

    private static void tellForecast(ServerPlayer p, Forecast.Result r) {
        p.sendSystemMessage(Component.literal("The forecast here (" + r.members() + " runs of the weather):")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        for (String line : Forecast.describe(r, p.getX(), p.getZ(), p.serverLevel().getDayTime())) {
            p.sendSystemMessage(Component.literal(" " + line));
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

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("lotr_forecast").executes(ctx -> forecast(ctx.getSource())));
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
