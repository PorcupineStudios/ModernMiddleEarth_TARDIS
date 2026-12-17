package com.porcupinestudios.ringbearer.api.weather;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Every number the weather model uses (docs/plans/weather.md), from {@code data/<ns>/weather/settings.json} (a
 * reload listener, so {@code /reload} and KubeJS change them live; the grid's size takes effect on the next world
 * load). Units are real ones: metres, seconds, degrees Celsius, hPa, kg/m² of water (= mm), m/s.
 */
public final class WeatherSettings {
    /** A band of prevailing wind: from {@code z} south (blocks) the wind blows from {@code from} degrees. */
    public record Band(double z, double from, double speed) {}

    // grid and scale
    public final int cell;
    public final int stepTicks;
    public final double metresPerBlock;
    public final double verticalScale;
    public final double secondsPerTick;
    public final int yearDays;
    // wind
    public final List<Band> bands;
    public final double seasonShift;
    public final double seasonSpeed;
    public final double wobbleDegrees;
    public final double wobbleDays;
    public final double brunt;
    public final double minPermeability;
    public final double blockExponent;
    public final double rossbyKm;
    public final double midLevelLift;
    public final double midLevelSpeed;
    public final int solveIterations;
    // water
    public final double vapourHeight;
    public final double evapSea;
    public final double evapLand;
    /** Rising air from afternoon convection at the grid's scale, per unit of instability (showers). */
    public final double convectionGrid;
    /** Land's evaporation (ground and plants) at full humidity, as a multiple of evaporation_land: x0.6 in deserts, rising with humidity to this. */
    public final double evapLandHumid;
    public final double upslopeSensitivity;
    public final double liftHours;
    public final double falloutSeconds;
    public final double rhStart;
    public final double rhFull;
    public final double lapse;
    public final double foehn;
    // temperature
    public final double tempScale;
    public final double tempOffset;
    public final double seasonCoast;
    public final double seasonInland;
    public final double winterExtraCoast;
    /** The Shire's latitude (degrees): with metres_per_block, every place's latitude; seasons by latitude. */
    public final double shireLatitude;
    public final boolean seasonsByLatitude;
    // fronts: the warm sector, the cold air behind a cold front, the cool air ahead of a warm front (C at depth 25)
    public final double frontWarm;
    public final double frontCold;
    public final double frontAhead;
    public final double winterExtraInland;
    public final double diurnal;
    // cyclones
    public final double cyclonesPerDay;
    public final double winterFactor;
    public final double summerFactor;
    public final double[] spawnBox;
    public final double radiusMin;
    public final double radiusMax;
    public final double depthMin;
    public final double depthMax;
    public final double depthLimit;
    public final double growthPerDay;
    public final double frictionPerDay;
    public final double barrierPerKm;
    public final double dryPerDay;
    public final double stormLift;
    public final double frontLift;
    public final double polewardDrift;
    public final int maxStorms;
    // thunderstorms
    public final int convectionSamples;
    public final double convectionRate;
    public final double convectionHeat;
    public final double convectionLift;
    public final double convectionHours;
    public final double convectionRadius;
    // dust, local detail
    public final double dustWind;
    public final double dustFull;
    public final double rainThreshold;
    public final double rainFull;
    public final double detailScale;
    public final double detailStrength;
    public final double lightningPerMinute;
    public final double sightKm;
    public final boolean calendarSeasons;
    public final double ashRate;
    public final double ashHours;
    public final double ashWashout;
    public final double ashStorm;
    public final double fogHumidity;
    public final double fogWind;
    public final double fogHollow;
    // the Darkness out of Mordor (the War of the Ring): Orodruin pours out ash on a wind from the east
    public final double darknessAsh;
    public final double darknessFrom;
    public final double darknessSpeed;
    public final double darknessDays;
    public final double ashShade;
    public final double seaFromLandKm;
    public final double lowlandM;
    public final double lowlandKm;
    // the wind near the ground from the map's heights (TerrainWind), and blizzards
    public final double localWindNear;
    public final double localWindFar;
    public final double crestSpeedup;
    public final double channelSpeedup;
    public final double channelWallM;
    public final double shelter;
    public final double freeWindFrom;
    public final double freeWindFull;
    public final double freeWindGain;
    public final double blizzardWind;
    public final double blizzardFull;
    public final double blowingBelow;
    public final double blizzardFreeze;
    public final java.util.Map<String, Double> blizzardBoost;
    /**
     * Biomes whose climate is not their vanilla temperature, as a yearly mean in C (biome path, or a prefix ending in
     * *): Mordor's biomes are 2.0, a desert's, which made Gorgoroth 50 C on a summer's day.
     */
    public final java.util.Map<String, Double> biomeTemperature;
    /**
     * A land's own weather near the ground (biome path or prefix*, first match): {wind multiplier, fog added}: still
     * air under the great forests (Fangorn's "stuffy" air, Mirkwood's), the Dead Marshes' and the Barrow-downs' fog,
     * the wind over Rohan's plains.
     */
    public final java.util.Map<String, double[]> biomeWeather;
    /** The clouds' tuning (weather/Clouds): read as given, defaults in the code. */
    public final com.google.gson.JsonObject clouds;
    /** Hard winters: chance per winter and degrees colder at midwinter; the Fell Winter's, and a merely hard one's. */
    public final double extremeWinterChance;
    public final double extremeWinterCold;
    public final double fellWinterChance;
    public final double fellWinterCold;
    public final double hardWinterChance;
    public final double hardWinterCold;
    /** How far either side of midwinter (in years) a hard winter reaches. */
    public final double winterSpan;
    // weather runs for time travel (WeatherRuns): a fresh run every run_days, spun up spinup_days beside the old one
    public final double runDays;
    public final double spinupDays;
    /** Storm walls crossing the world on a schedule (Roshar's highstorms), or null: {@link StormWalls}. */
    public final StormWalls.Settings stormWalls;

    WeatherSettings(JsonObject o) {
        cell = GsonHelper.getAsInt(o, "cell", 2048);
        stepTicks = GsonHelper.getAsInt(o, "step_ticks", 100);
        metresPerBlock = GsonHelper.getAsDouble(o, "metres_per_block", 12.8);
        verticalScale = GsonHelper.getAsDouble(o, "vertical_scale", 20);
        secondsPerTick = GsonHelper.getAsDouble(o, "seconds_per_tick", 3.6);
        yearDays = GsonHelper.getAsInt(o, "year_days", 96);
        bands = new ArrayList<>();
        if (o.has("wind_bands")) {
            for (JsonElement e : o.getAsJsonArray("wind_bands")) {
                JsonObject b = e.getAsJsonObject();
                bands.add(new Band(b.get("z").getAsDouble(), b.get("from").getAsDouble(), b.get("speed").getAsDouble()));
            }
        } else {
            bands.add(new Band(-1e9, 70, 5)); // polar easterlies
            bands.add(new Band(-60000, 260, 9)); // the westerlies
            bands.add(new Band(95000, 250, 3)); // the subtropical ridge over Harad: weak and dry
            bands.add(new Band(150000, 80, 7)); // the trade winds of Far Harad
        }
        seasonShift = GsonHelper.getAsDouble(o, "season_shift", 15000);
        seasonSpeed = GsonHelper.getAsDouble(o, "season_speed", 0.3);
        wobbleDegrees = GsonHelper.getAsDouble(o, "wobble_degrees", 35);
        wobbleDays = GsonHelper.getAsDouble(o, "wobble_days", 3);
        brunt = GsonHelper.getAsDouble(o, "brunt_vaisala", 0.01);
        minPermeability = GsonHelper.getAsDouble(o, "min_permeability", 0.01);
        blockExponent = GsonHelper.getAsDouble(o, "block_exponent", 2);
        rossbyKm = GsonHelper.getAsDouble(o, "rossby_km", 300);
        midLevelLift = GsonHelper.getAsDouble(o, "mid_level_lift", 2000);
        midLevelSpeed = GsonHelper.getAsDouble(o, "mid_level_speed", 1.6);
        solveIterations = GsonHelper.getAsInt(o, "solve_iterations", 260);
        vapourHeight = GsonHelper.getAsDouble(o, "vapour_height", 2500);
        evapSea = GsonHelper.getAsDouble(o, "evaporation_sea", 0.35);
        evapLand = GsonHelper.getAsDouble(o, "evaporation_land", 0.1);
        convectionGrid = GsonHelper.getAsDouble(o, "convection_grid_lift", 0.08);
        evapLandHumid = GsonHelper.getAsDouble(o, "evaporation_land_humidity", 4);
        upslopeSensitivity = GsonHelper.getAsDouble(o, "upslope_sensitivity", 2.0);
        liftHours = GsonHelper.getAsDouble(o, "lift_hours", 3);
        falloutSeconds = GsonHelper.getAsDouble(o, "fallout_seconds", 1200);
        rhStart = GsonHelper.getAsDouble(o, "rh_start", 0.55);
        rhFull = GsonHelper.getAsDouble(o, "rh_full", 0.95);
        lapse = GsonHelper.getAsDouble(o, "lapse_per_km", 6.5);
        foehn = GsonHelper.getAsDouble(o, "foehn", 30);
        tempScale = GsonHelper.getAsDouble(o, "temperature_scale", 22);
        tempOffset = GsonHelper.getAsDouble(o, "temperature_offset", -3);
        seasonCoast = GsonHelper.getAsDouble(o, "season_coast", 4);
        seasonInland = GsonHelper.getAsDouble(o, "season_inland", 12);
        winterExtraCoast = GsonHelper.getAsDouble(o, "winter_extra_coast", 1.5);
        shireLatitude = GsonHelper.getAsDouble(o, "shire_latitude", 52);
        seasonsByLatitude = GsonHelper.getAsBoolean(o, "seasons_by_latitude", true);
        frontWarm = GsonHelper.getAsDouble(o, "front_warm_sector", 4);
        frontCold = GsonHelper.getAsDouble(o, "front_cold_air", 6);
        frontAhead = GsonHelper.getAsDouble(o, "front_ahead", 1.5);
        winterExtraInland = GsonHelper.getAsDouble(o, "winter_extra_inland", 6);
        diurnal = GsonHelper.getAsDouble(o, "diurnal", 5);
        cyclonesPerDay = GsonHelper.getAsDouble(o, "cyclones_per_day", 1.2);
        winterFactor = GsonHelper.getAsDouble(o, "winter_factor", 1.6);
        summerFactor = GsonHelper.getAsDouble(o, "summer_factor", 0.5);
        spawnBox = o.has("cyclone_spawn") ? new double[] {
                o.getAsJsonArray("cyclone_spawn").get(0).getAsDouble(), o.getAsJsonArray("cyclone_spawn").get(1).getAsDouble(),
                o.getAsJsonArray("cyclone_spawn").get(2).getAsDouble(), o.getAsJsonArray("cyclone_spawn").get(3).getAsDouble() }
                : new double[] { -100000, -70000, -30000, 90000 };
        radiusMin = GsonHelper.getAsDouble(o, "radius_min", 6000);
        radiusMax = GsonHelper.getAsDouble(o, "radius_max", 12000);
        depthMin = GsonHelper.getAsDouble(o, "depth_min", 8);
        depthMax = GsonHelper.getAsDouble(o, "depth_max", 22);
        depthLimit = GsonHelper.getAsDouble(o, "depth_limit", 40);
        growthPerDay = GsonHelper.getAsDouble(o, "growth_per_day", 5);
        frictionPerDay = GsonHelper.getAsDouble(o, "friction_per_day", 5);
        barrierPerKm = GsonHelper.getAsDouble(o, "barrier_per_km", 0.08);
        dryPerDay = GsonHelper.getAsDouble(o, "dry_per_day", 8);
        stormLift = GsonHelper.getAsDouble(o, "storm_lift", 0.06);
        frontLift = GsonHelper.getAsDouble(o, "front_lift", 0.25);
        polewardDrift = GsonHelper.getAsDouble(o, "poleward_drift", 0.8);
        maxStorms = GsonHelper.getAsInt(o, "max_storms", 60);
        convectionSamples = GsonHelper.getAsInt(o, "convection_samples", 300);
        convectionRate = GsonHelper.getAsDouble(o, "convection_rate", 0.4);
        convectionHeat = GsonHelper.getAsDouble(o, "convection_heat", 22);
        convectionLift = GsonHelper.getAsDouble(o, "convection_lift", 0.8);
        convectionHours = GsonHelper.getAsDouble(o, "convection_hours", 4);
        convectionRadius = GsonHelper.getAsDouble(o, "convection_radius", 2000);
        dustWind = GsonHelper.getAsDouble(o, "dust_wind", 9);
        dustFull = GsonHelper.getAsDouble(o, "dust_full", 16);
        rainThreshold = GsonHelper.getAsDouble(o, "rain_threshold", 0.3);
        rainFull = GsonHelper.getAsDouble(o, "rain_full", 4);
        detailScale = GsonHelper.getAsDouble(o, "detail_scale", 700);
        detailStrength = GsonHelper.getAsDouble(o, "detail_strength", 0.8);
        lightningPerMinute = GsonHelper.getAsDouble(o, "lightning_per_minute", 3);
        sightKm = GsonHelper.getAsDouble(o, "sight_km", 150);
        calendarSeasons = GsonHelper.getAsBoolean(o, "seasons_from_calendar", false);
        ashRate = GsonHelper.getAsDouble(o, "ash_per_hour", 6);
        ashHours = GsonHelper.getAsDouble(o, "ash_hours", 30);
        ashWashout = GsonHelper.getAsDouble(o, "ash_washout", 0.25);
        ashStorm = GsonHelper.getAsDouble(o, "ash_storm", 0.25);
        fogHumidity = GsonHelper.getAsDouble(o, "fog_humidity", 0.82);
        fogWind = GsonHelper.getAsDouble(o, "fog_wind", 4);
        fogHollow = GsonHelper.getAsDouble(o, "fog_hollow_m", 150);
        darknessAsh = GsonHelper.getAsDouble(o, "darkness_ash", 12);
        darknessFrom = GsonHelper.getAsDouble(o, "darkness_from", 95);
        darknessSpeed = GsonHelper.getAsDouble(o, "darkness_speed", 9);
        darknessDays = GsonHelper.getAsDouble(o, "darkness_days", 5);
        ashShade = GsonHelper.getAsDouble(o, "ash_shade", 0.8);
        seaFromLandKm = GsonHelper.getAsDouble(o, "sea_from_land_km", 120);
        lowlandM = GsonHelper.getAsDouble(o, "lowland_m", 800);
        lowlandKm = GsonHelper.getAsDouble(o, "lowland_km", 150);
        localWindNear = GsonHelper.getAsDouble(o, "local_wind_near", 96);
        localWindFar = GsonHelper.getAsDouble(o, "local_wind_far", 256);
        crestSpeedup = GsonHelper.getAsDouble(o, "crest_speedup", 1.0);
        channelSpeedup = GsonHelper.getAsDouble(o, "channel_speedup", 0.8);
        channelWallM = GsonHelper.getAsDouble(o, "channel_wall_m", 400);
        shelter = GsonHelper.getAsDouble(o, "shelter", 0.45);
        freeWindFrom = GsonHelper.getAsDouble(o, "free_wind_from_m", 1200);
        freeWindFull = GsonHelper.getAsDouble(o, "free_wind_full_m", 4000);
        freeWindGain = GsonHelper.getAsDouble(o, "free_wind_gain", 1.5);
        blizzardWind = GsonHelper.getAsDouble(o, "blizzard_wind", 9);
        blizzardFull = GsonHelper.getAsDouble(o, "blizzard_full", 18);
        blowingBelow = GsonHelper.getAsDouble(o, "blowing_snow_below", -5);
        blizzardFreeze = GsonHelper.getAsDouble(o, "blizzard_freeze", 12);
        biomeTemperature = new java.util.LinkedHashMap<>();
        if (o.has("biome_temperature")) {
            o.getAsJsonObject("biome_temperature").entrySet().forEach(e -> biomeTemperature.put(e.getKey(), e.getValue().getAsDouble()));
        }
        clouds = o.has("clouds") ? o.getAsJsonObject("clouds") : new com.google.gson.JsonObject();
        biomeWeather = new java.util.LinkedHashMap<>();
        if (o.has("biome_weather")) {
            o.getAsJsonObject("biome_weather").entrySet().forEach(e -> {
                var v = e.getValue().getAsJsonObject();
                biomeWeather.put(e.getKey(), new double[] {GsonHelper.getAsDouble(v, "wind", 1),
                    GsonHelper.getAsDouble(v, "fog", 0)});
            });
        }
        extremeWinterChance = GsonHelper.getAsDouble(o, "extreme_winter_chance", 0.015);
        extremeWinterCold = GsonHelper.getAsDouble(o, "extreme_winter_cold", 16);
        fellWinterChance = GsonHelper.getAsDouble(o, "fell_winter_chance", 0.06);
        fellWinterCold = GsonHelper.getAsDouble(o, "fell_winter_cold", 9);
        hardWinterChance = GsonHelper.getAsDouble(o, "hard_winter_chance", 0.2);
        hardWinterCold = GsonHelper.getAsDouble(o, "hard_winter_cold", 4);
        winterSpan = GsonHelper.getAsDouble(o, "winter_span", 0.3);
        blizzardBoost = new java.util.LinkedHashMap<>();
        if (o.has("blizzard_boost")) {
            o.getAsJsonObject("blizzard_boost").entrySet().forEach(e -> blizzardBoost.put(e.getKey(), e.getValue().getAsDouble()));
        } else {
            blizzardBoost.put("misty_mountains", 1.6);
            blizzardBoost.put("forodwaith*", 1.4);
        }
        runDays = Math.max(0.25, GsonHelper.getAsDouble(o, "run_days", 2));
        spinupDays = Math.max(0.25, GsonHelper.getAsDouble(o, "spinup_days", 2));
        stormWalls = o.has("storm_walls") ? StormWalls.Settings.parse(o.getAsJsonObject("storm_walls")) : null;
    }

    public static final WeatherSettings DEFAULT = new WeatherSettings(new JsonObject());
    private static volatile Map<ResourceLocation, WeatherSettings> current = Map.of();

    /**
     * The settings file {@code data/<ns>/weather/<path>.json} named {@code id} (each world on the model names its own
     * in its {@link WeatherWorld}; Middle-earth's is {@code lotr_port:settings}), or the defaults if none is loaded.
     */
    public static WeatherSettings get(ResourceLocation id) {
        return current.getOrDefault(id, DEFAULT);
    }

    /** The latitude (degrees north; negative south) of a block z: the Shire's, less the distance south. */
    public double latitude(double blockZ) {
        return shireLatitude - blockZ * metresPerBlock / 111_000;
    }

    /**
     * How much of the seasons a latitude gets, signed: 1 at the Shire's, more toward the poles, little near the
     * equator (the sun's height changes least there), and negative south of it (the seasons turn round).
     */
    public double seasonScale(double blockZ) {
        if (!seasonsByLatitude) {
            return 1;
        }
        double lat = latitude(blockZ);
        return Math.sin(Math.toRadians(Math.clamp(lat, -90, 90))) / Math.sin(Math.toRadians(Math.max(1, Math.abs(shireLatitude))));
    }

    /** Ticks to model seconds (a game day is 24 hours). */
    public double seconds(double ticks) {
        return ticks * secondsPerTick;
    }

    /** m/s to blocks a tick. */
    public double blocksPerTick(double metresPerSecond) {
        return metresPerSecond * secondsPerTick / metresPerBlock;
    }

    /** The reload listener for {@code data/<ns>/weather/*.json} (registered by the API). */
    public static final class Loader extends SimpleJsonResourceReloadListener {
        public Loader() {
            super(new com.google.gson.Gson(), "weather");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, WeatherSettings> all = new java.util.HashMap<>();
            files.forEach((id, e) -> {
                if (e.isJsonObject()) {
                    all.put(id, new WeatherSettings(e.getAsJsonObject()));
                }
            });
            current = Map.copyOf(all);
        }
    }

    /** The value for a biome path in a map keyed by biome path or prefix* (the first match), or {@code fallback}. */
    public static double byBiome(java.util.Map<String, Double> map, String path, double fallback) {
        for (var e : map.entrySet()) {
            String k = e.getKey();
            if (k.endsWith("*") ? path.startsWith(k.substring(0, k.length() - 1)) : path.equals(k)) {
                return e.getValue();
            }
        }
        return fallback;
    }

    /** A yearly mean in C as the vanilla temperature that the model maps to it. */
    public float vanillaTemperature(double celsius) {
        return (float) ((celsius - tempOffset) / tempScale);
    }
}
