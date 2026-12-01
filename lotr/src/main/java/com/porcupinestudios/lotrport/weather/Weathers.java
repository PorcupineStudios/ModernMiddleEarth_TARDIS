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
        NeoForge.EVENT_BUS.addListener(Weathers::load);
        NeoForge.EVENT_BUS.addListener(Weathers::unload);
        NeoForge.EVENT_BUS.addListener(Weathers::tick);
        NeoForge.EVENT_BUS.addListener(Weathers::commands);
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
        return LocalWeather.at(sim.snapshot(), x, y, z, MiddleEarthMap.get().seaLevel(), level.getGameTime());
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
        for (int i = 0; i < entries.size(); i++) {
            Biome b = registry.get(ResourceLocation.parse(entries.get(i).id()));
            temp[i] = b == null ? 0.8f : b.getBaseTemperature();
            dry[i] = b != null && !b.hasPrecipitation();
        }
        Terrain t = new Terrain(map, WeatherSettings.get(), temp, dry);
        return new WeatherSim(t, seed);
    }

    private static void load(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !simulated(level)) {
            return;
        }
        WeatherData data = level.getDataStorage().computeIfAbsent(WeatherData.FACTORY, WeatherData.FILE);
        long seed = level.getSeed();
        long dayTime = level.getDayTime();
        BUSY.put(level.dimension(), true);
        CompletableFuture.runAsync(() -> {
            long start = System.nanoTime();
            WeatherSim sim = build(level, seed);
            if (data.vapour != null) {
                sim.restore(data.ticks, data.storms, data.vapour);
                sim.darkness(data.darkness / 24000.0);
            } else { // a new world: let the air settle over the land for two days first
                for (int k = 0; k < 2 * 24000 / WeatherSettings.get().stepTicks; k++) {
                    sim.step(dayTime - 48000 + (long) k * WeatherSettings.get().stepTicks);
                }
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
        if (time % s.stepTicks == 0 && BUSY.putIfAbsent(level.dimension(), true) == null) {
            long day = level.getDayTime();
            CompletableFuture.runAsync(() -> sim.step(day), Util.backgroundExecutor())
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
            if (sky) {
                PacketDistributor.sendToPlayer(p, new WeatherNet.Storms(stormsInSight(sim.snapshot(), p.getX(), p.getZ())));
            }
            LocalWeather w = at(level, p.getX(), p.getY(), p.getZ());
            PacketDistributor.sendToPlayer(p, new WeatherNet.Local(w.rain(), w.rainLevel(s), w.thunder(), w.windU(),
                    w.windV(), w.cloud(), w.temperature(), w.dust(), w.ash(), w.fog()));
            if (w.thunder() > 0.3f && level.random.nextFloat() < w.thunder() * s.lightningPerMinute / 3) {
                strike(level, p);
            }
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
                    int n = sim.removeNear(pos.x, pos.z, 30000);
                    ctx.getSource().sendSuccess(() -> Component.literal(n + " storms taken away."), true);
                    return n;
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
        sim.darkness(days);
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
        sim.add(new Storm(Storm.CYCLONE, pos.x + east, pos.z + south, 9000, depth, 0, 0, 1, 0, 0));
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
        sim.add(new Storm(Storm.THUNDERSTORM, pos.x + east, pos.z + south, WeatherSettings.get().convectionRadius, 1, 0.5,
                4, 1, 0, 0));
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
