package com.porcupinestudios.lotrport.season;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.progress.Calendar;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.ringbearer.api.provider.Season;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.ToDoubleFunction;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Seasons in Middle-earth (docs/plans/seasons.md): the Shire Reckoning's year (the weather's, so the two agree),
 * answered to other mods through {@code ringbearer_api}'s season provider. Snow and ice follow the weather model's
 * temperature where they happen (the season, the hour, cloud and height), not the biome's fixed one: rain or snow,
 * snow settling, water freezing, and both thawing ({@code mixin/BiomeSeasonMixin}, {@code mixin/SeasonMeltMixin}).
 * Numbers in {@code data/<ns>/season/settings.json}. {@code /lotr_season} says the season; ops can move the date to
 * one.
 */
public final class Seasons {
    private static volatile JsonObject settings = new JsonObject();
    /** Middle-earth's biomes (server's and client's copies), by identity: a biome doesn't know its own key. */
    private static final Set<Biome> MIDDLE_EARTH = Collections.newSetFromMap(Collections.synchronizedMap(new IdentityHashMap<>()));
    /** Set by the client: whether this thread is the client's, and the model's temperature at a place there. */
    public static volatile BooleanSupplier clientThread = () -> false;
    public static volatile ToDoubleFunction<BlockPos> clientTemperature = p -> Double.NaN;
    /** Set by the client: the rain or snow falling at a place there (mm/h). */
    public static volatile ToDoubleFunction<BlockPos> clientRate = p -> 0;

    private Seasons() {}

    /**
     * The frost index where a block is (C-days, {@code WeatherSim.frostIndex}): the cold of the last
     * {@code frost_days} less the thaw of the last {@code thaw_days}, at the block's height. NaN outside the model.
     */
    public static double frostIndex(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || !Weathers.simulated(sl)) {
            return Double.NaN;
        }
        WeatherSim sim = Weathers.sim(sl);
        if (sim == null) {
            return Double.NaN;
        }
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        var t = sim.t;
        double ground = t.sample(t.height, pos.getX() + 0.5, pos.getZ() + 0.5);
        double here = Math.max(0, pos.getY() - MiddleEarthMap.get().seaLevel()) * s.verticalScale;
        double adjust = -s.lapse * (here - ground) / 1000;
        return sim.frostIndex(pos.getX() + 0.5, pos.getZ() + 0.5, level.getDayTime(), adjust,
                (int) num("frost_days", 40), (int) num("thaw_days", 10), num("thaw_weight", 1.5));
    }

    /** Whether water here is a river's (a river biome: {@code river_biomes}), which needs more frost to freeze. */
    public static boolean river(Level level, BlockPos pos) {
        var key = level.getBiome(pos).unwrapKey();
        if (key.isEmpty()) {
            return false;
        }
        String path = key.get().location().getPath();
        for (JsonElement e : GsonHelper.getAsJsonArray(settings, "river_biomes", new com.google.gson.JsonArray())) {
            String k = e.getAsString();
            if (k.endsWith("*") ? path.startsWith(k.substring(0, k.length() - 1)) : path.equals(k)) {
                return true;
            }
        }
        return false;
    }

    /** The frost index water here needs to freeze: {@code ice_river} for rivers, {@code ice_still} otherwise. */
    public static double iceNeeds(Level level, BlockPos pos) {
        return river(level, pos) ? num("ice_river", 80) : num("ice_still", 12);
    }

    /**
     * Whether water here freezes now, by the frost index: not below what it needs; from the shore (vanilla's edge
     * rule, when {@code edge}) until the frost is {@code ice_full} times that, then right across. NaN-free: callers
     * only ask in Middle-earth's live levels.
     */
    public static boolean freezes(Level level, BlockPos pos, boolean edge) {
        double index = frostIndex(level, pos);
        double need = iceNeeds(level, pos);
        if (Double.isNaN(index) || index < need) {
            return false;
        }
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()
                || level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos) >= 10) {
            return false;
        }
        var fluid = level.getFluidState(pos);
        if (fluid.getType() != net.minecraft.world.level.material.Fluids.WATER
                || !(level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)) {
            return false;
        }
        if (!edge || index >= need * num("ice_full", 2)) {
            return true;
        }
        return !(level.isWaterAt(pos.west()) && level.isWaterAt(pos.east()) && level.isWaterAt(pos.north())
                && level.isWaterAt(pos.south()));
    }

    /** Whether ice here thaws: the frost index under {@code ice_thaw} of what it needs to form. */
    public static boolean thaws(Level level, BlockPos pos) {
        double index = frostIndex(level, pos);
        return !Double.isNaN(index) && index < iceNeeds(level, pos) * num("ice_thaw", 0.5);
    }

    public static double num(String key, double fallback) {
        return GsonHelper.getAsDouble(settings, key, fallback);
    }

    /** The season in Middle-earth on this day (the north's: the Shire's). */
    public static Season of(long dayTime) {
        return new Season(WeatherSim.yearFraction(dayTime, com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings()) + num("lag", 0));
    }

    /** The season on this day at block z: half a year round south of the equator (weather settings' latitude). */
    public static Season of(long dayTime, double z) {
        Season north = of(dayTime);
        return com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().seasonScale(z) < 0 ? new Season(north.year() + 0.5) : north;
    }

    public static void providers(RegisterProvidersEvent event) {
        event.season((level, x, z) -> {
            var key = level.getBiome(BlockPos.containing(x, 64, z)).unwrapKey();
            return key.isPresent() && key.get().location().getNamespace().equals(LotrPort.MOD_ID)
                    ? Optional.of(of(level.getDayTime(), z)) : Optional.empty();
        });
    }

    /** Remembers which biome objects are Middle-earth's (call on server start and on joining a world). */
    public static void learnBiomes(RegistryAccess access) {
        access.registry(Registries.BIOME).ifPresent(r -> r.entrySet().forEach(e -> {
            if (e.getKey().location().getNamespace().equals(LotrPort.MOD_ID)) {
                MIDDLE_EARTH.add(e.getValue());
            }
        }));
    }

    public static boolean middleEarth(Biome biome) {
        return MIDDLE_EARTH.contains(biome);
    }

    /**
     * The weather model's temperature (C) at a block, or NaN where it doesn't run: on the server from the model, on
     * the client from the local weather it was sent (the player's, carried to other heights by the lapse rate).
     */
    public static double temperature(Level level, BlockPos pos) {
        if (level instanceof ServerLevel sl) {
            WeatherSim sim = Weathers.simulated(sl) ? Weathers.sim(sl) : null;
            return sim == null ? Double.NaN
                    : LocalWeather.temperature(sim.snapshot(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                            MiddleEarthMap.get().seaLevel());
        }
        return level != null && level.isClientSide() ? clientTemperature.applyAsDouble(pos) : Double.NaN;
    }

    /**
     * The temperature for a Middle-earth biome's own question (rain or snow) asked with no level: the server's
     * Middle-earth from the server thread, the client's from the client thread; NaN otherwise (world generation, or
     * any other thread, keeps the biome's own temperature).
     */
    public static double temperature(BlockPos pos) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            ServerLevel me = com.porcupinestudios.lotrport.world.LotrDimensions.middleEarth(server);
            return me == null ? Double.NaN : temperature(me, pos);
        }
        return clientThread.getAsBoolean() ? clientTemperature.applyAsDouble(pos) : Double.NaN;
    }

    /**
     * Whether precipitation falls as snow: below {@code snow_below}, or up to {@code light_snow_below} while it is
     * light (under {@code light_snow_rate} mm/h: light snow falls a little above freezing, cooled as it evaporates
     * into drier air, while heavier falls melt to rain).
     */
    public static boolean snows(double t, double rate) {
        return t < num("snow_below", 0.5) || t < num("light_snow_below", 2.5) && rate < num("light_snow_rate", 1.0);
    }

    /** The rain or snow falling at a block (mm/h) for a Middle-earth biome's question with no level (see temperature). */
    public static double rate(BlockPos pos) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            ServerLevel me = com.porcupinestudios.lotrport.world.LotrDimensions.middleEarth(server);
            WeatherSim sim = me == null ? null : Weathers.sim(me);
            if (sim == null) {
                return 0;
            }
            var snap = sim.snapshot();
            return snap.t().sample(snap.rain(), pos.getX() + 0.5, pos.getZ() + 0.5);
        }
        return clientThread.getAsBoolean() ? clientRate.applyAsDouble(pos) : 0;
    }

    /** {@code /lotr_season}: the season here; {@code /lotr_season <season>} (ops) moves the date to its middle. */
    /** "; a Fell Winter" etc. for the winter nearest now, if it is a hard one. */
    static String winterNote(ServerLevel level) {
        var sim = com.porcupinestudios.ringbearer.api.weather.Weathers.sim(level);
        if (sim == null) {
            return "";
        }
        var ws = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        int k = com.porcupinestudios.ringbearer.api.weather.WeatherSim.winterKind(sim.seed(), level.getDayTime(), ws);
        double now = com.porcupinestudios.ringbearer.api.weather.WeatherSim.hardWinter(sim.seed(), level.getDayTime(), ws);
        return k == 0 ? "" : String.format("; %s (%.1f C colder now)", k == 3 ? "an extreme winter, deadly in the cold" : k == 2 ? "a Fell Winter" : "a hard winter", -now);
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("lotr_season").executes(ctx -> {
            ServerLevel level = ctx.getSource().getLevel();
            Season s = of(level.getDayTime());
            double t = temperature(level, BlockPos.containing(ctx.getSource().getPosition()));
            String[] thirds = {"early", "mid", "late"};
            BlockPos at = BlockPos.containing(ctx.getSource().getPosition());
            boolean me = middleEarth(level.getBiome(at).value());
            ctx.getSource().sendSuccess(() -> Component.literal(thirds[s.third()] + " "
                    + s.kind().name().toLowerCase() + " (" + Math.round(s.year() * 365) + " days from Yule)"
                    + (Double.isNaN(t) ? "" : String.format(", %.1f C here", t))
                    + (me ? "" : " (this biome keeps its own temperature)") + winterNote(level) + String.format(
                            "; snow: %d columns looked at, %d in precipitation, %d cold enough, %d layers laid",
                            SnowCover.COUNTS[0].get(), SnowCover.COUNTS[1].get(), SnowCover.COUNTS[2].get(),
                            SnowCover.COUNTS[3].get())).append(", ")
                    .append(Calendar.describe(level)), false);
            return 1;
        }).then(Commands.argument("season", StringArgumentType.word()).requires(src -> src.hasPermission(2))
                .suggests((ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                        new String[] {"winter", "spring", "summer", "autumn"}, b))
                .executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    int want = switch (StringArgumentType.getString(ctx, "season")) {
                        case "spring" -> 1;
                        case "summer" -> 2;
                        case "autumn" -> 3;
                        default -> 0;
                    };
                    // forward to the day whose season is the middle of the one asked for, same hour
                    long day = 24000;
                    long now = level.getDayTime();
                    for (long d2 = 0; d2 < 400; d2++) {
                        Season s = of(now + d2 * day);
                        double into = (s.year() * 4 + 4) % 4; // 0 winter's middle...
                        if (Math.abs(into - want) < 4.0 / 365 * 1.01 || Math.abs(into - want - 4) < 4.0 / 365 * 1.01) {
                            for (ServerLevel l : ctx.getSource().getServer().getAllLevels()) {
                                l.setDayTime(now + d2 * day);
                            }
                            ctx.getSource().sendSuccess(() -> Component.literal("It is now mid "
                                    + Season.Kind.values()[want].name().toLowerCase() + "."), true);
                            return 1;
                        }
                    }
                    return 0;
                })));
    }

    /** The reload listener for {@code data/<ns>/season/settings.json} and {@code crops.json}. */
    public static final class Loader extends SimpleJsonResourceReloadListener {
        public Loader() {
            super(new com.google.gson.Gson(), "season");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller p) {
            JsonElement e = files.get(LotrPort.id("settings"));
            settings = e == null ? new JsonObject() : e.getAsJsonObject();
            Crops.load(files.get(LotrPort.id("crops")));
        }
    }
}
