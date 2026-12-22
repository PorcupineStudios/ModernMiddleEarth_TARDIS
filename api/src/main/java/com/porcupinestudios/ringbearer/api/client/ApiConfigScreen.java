package com.porcupinestudios.ringbearer.api.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/** Client entry: the mod's Config button in the Mods list opens NeoForge's config screen for all its configs. */
@Mod(value = com.porcupinestudios.ringbearer.api.RingBearerApi.MOD_ID, dist = Dist.CLIENT)
public final class ApiConfigScreen {
    public ApiConfigScreen(net.neoforged.bus.api.IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        com.porcupinestudios.ringbearer.api.client.bugreport.BugReportClient.register(modBus, container);
        com.porcupinestudios.ringbearer.api.client.variant.VariantClient.register(modBus);
        MapKey.register(modBus);
        // the ink map: chunk tiles, styles, waypoints, the map of places no mod has a map of (client/map)
        com.porcupinestudios.ringbearer.api.client.map.MapClient.register(modBus, container);
        // the simulated weather where the player stands (weather/Weathers, client/ClientWeather)
        com.porcupinestudios.ringbearer.api.weather.WeatherNet.handler = ClientWeather::receive;
        com.porcupinestudios.ringbearer.api.weather.Weathers.clientWind = ClientWeather::wind;
        // a gale pushes exposed players in every simulated world (client/WindPush)
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, WeatherClientConfig.SPEC,
                "ringbearer_api-weather-client.toml");
        WindPush.register(modBus);
        com.porcupinestudios.ringbearer.api.client.rig.RigRenderer.init();
        // players drawn as their race or disguise (race/Races), and the scrying screen (scry/Scrying)
        com.porcupinestudios.ringbearer.api.client.race.RaceRenderer.register(modBus, container);
        com.porcupinestudios.ringbearer.api.client.scry.ScryScreen.register();
        // the world's depth, kept for drawing over a shader pack's frame only where the sky shows (client/SkyMask)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,
                net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, SkyMask::afterLevel);
        com.porcupinestudios.ringbearer.api.client.quality.QualityClient.register(modBus, container);
    }
}
