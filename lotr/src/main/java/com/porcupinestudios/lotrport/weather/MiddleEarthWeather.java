package com.porcupinestudios.lotrport.weather;

import com.porcupinestudios.lotrport.LotrConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.WeatherCommand;
import com.porcupinestudios.ringbearer.api.weather.WeatherMap;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import com.porcupinestudios.ringbearer.api.weather.WeatherSim;
import com.porcupinestudios.ringbearer.api.weather.WeatherWorld;
import com.porcupinestudios.ringbearer.api.weather.Weathers;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Middle-earth on the shared weather model (ringbearer_api {@code weather/Weathers}, {@code api/docs/weather.md};
 * here since 2026-12-10, when the model moved into the API so Roshar's highstorms could use it): the map the model
 * sees, its settings ({@code data/lotr_port/weather/settings.json}), the Shire Reckoning for the seasons, the
 * seasons' snow rule and snow cover, and {@code /lotr_weather}.
 */
public final class MiddleEarthWeather {
    /** Middle-earth's settings file. */
    public static final ResourceLocation SETTINGS = LotrPort.id("settings");

    private MiddleEarthWeather() {}

    /** Middle-earth's weather settings now. */
    public static WeatherSettings settings() {
        return WeatherSettings.get(SETTINGS);
    }

    public static void register() {
        Weathers.register(new WeatherWorld(LotrDimensions.MIDDLE_EARTH, SETTINGS, "lotr_port_weather", "Middle-earth",
                MiddleEarthWeather::map, LotrConfig.WEATHER_SIMULATED::get));
        // the severity thresholds (rain, snow, storms, hail) are Middle-earth's, on the server and the client
        com.porcupinestudios.ringbearer.api.weather.Severity.settings = MiddleEarthWeather::settings;
        WeatherSim.calendar = new WeatherSim.Calendar() {
            @Override
            public double years(long dayTime) {
                return com.porcupinestudios.lotrport.progress.Calendar.years(dayTime);
            }

            @Override
            public double yearFraction(long dayTime) {
                return com.porcupinestudios.lotrport.progress.Calendar.yearFraction(dayTime);
            }
        };
        LocalWeather.snows = com.porcupinestudios.lotrport.season.Seasons::snows;
        Weathers.AFTER_PRECIPITATION.add(com.porcupinestudios.lotrport.season.SnowCover::accumulate);
        // the seasons ride on the weather model (season/Seasons)
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(
                new com.porcupinestudios.lotrport.season.Seasons.Loader()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) ->
                com.porcupinestudios.lotrport.season.Seasons.learnBiomes(e.getServer().registryAccess()));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) ->
                com.porcupinestudios.lotrport.season.Seasons.registerCommands(e.getDispatcher()));
        com.porcupinestudios.lotrport.season.Crops.register();
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                WeatherCommand.tree("lotr_weather")));
    }

    private static volatile WeatherMap map;

    /** The map as the weather model sees it (the heights the mountains are generated from). */
    public static WeatherMap map() {
        WeatherMap m = map;
        MiddleEarthMap me = MiddleEarthMap.get();
        if (me == null) {
            return null;
        }
        if (m == null) {
            m = map = new Adapter(me);
        }
        return m;
    }

    private record Adapter(MiddleEarthMap me, List<ResourceLocation> biomes, List<double[]> volcanoes)
            implements WeatherMap {
        Adapter(MiddleEarthMap me) {
            this(me, me.biomes().stream().map(e -> ResourceLocation.parse(e.id())).toList(),
                    me.mountains().stream().filter(m -> m.lava() > 0).map(m -> new double[] {m.x(), m.z()}).toList());
        }

        @Override
        public int width() {
            return me.width();
        }

        @Override
        public int height() {
            return me.height();
        }

        @Override
        public int blocksPerPixel() {
            return me.blocksPerPixel();
        }

        @Override
        public int originX() {
            return me.blockOfPixel(0, 0).getX();
        }

        @Override
        public int originZ() {
            return me.blockOfPixel(0, 0).getZ();
        }

        @Override
        public double heightAt(int x, int z) {
            return me.mapHeightAt(x, z);
        }

        @Override
        public int biomeAt(int x, int z) {
            return me.pixelBiomeAt(x, z);
        }

        @Override
        public double seaLevel() {
            return me.seaLevel();
        }
    }
}
