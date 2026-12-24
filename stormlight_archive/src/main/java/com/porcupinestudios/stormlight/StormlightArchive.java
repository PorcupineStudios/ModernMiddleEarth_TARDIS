package com.porcupinestudios.stormlight;

import com.mojang.logging.LogUtils;
import com.porcupinestudios.stormlight.command.StormlightCommand;
import com.porcupinestudios.stormlight.net.MapNet;
import com.porcupinestudios.stormlight.world.PlainsOverlay;
import com.porcupinestudios.stormlight.world.SAWorldgen;
import com.porcupinestudios.stormlight.world.ShatteredPlains;
import com.porcupinestudios.stormlight.world.WorldWrap;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;

/**
 * The Stormlight Archive: Roshar, a world that loops round its globe, and Shadesmar, flat, where empty lands shrink.
 * Depends only on the shared API. Read {@code stormlight_archive/CLAUDE.md} first; the roadmap is
 * {@code docs/plans/stormlight-archive.md}.
 */
@Mod(StormlightArchive.MOD_ID)
public final class StormlightArchive {
    public static final String MOD_ID = "stormlight_archive";
    public static final Logger LOG = LogUtils.getLogger();

    public StormlightArchive(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SAConfig.SPEC);
        com.porcupinestudios.stormlight.entity.SAEntities.register(modBus);
        com.porcupinestudios.stormlight.entity.fauna.Fauna.register(modBus); // axehounds, chasmfiends, skyeels
        com.porcupinestudios.stormlight.entity.spren.RadiantSprens.register(modBus); // the intelligent spren
        com.porcupinestudios.stormlight.radiant.Radiant.register(modBus); // Knights Radiant: bonds, Ideals, oaths
        SAContent.register(modBus);
        SAWorldgen.register(modBus);
        NeoForge.EVENT_BUS.addListener(WorldWrap::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(StormlightCommand::register);
        // the Shattered Plains' chasms follow the world seed
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> {
            ShatteredPlains.setWorldSeed(e.getServer().getWorldData().worldGenOptions().seed());
            PlainsOverlay.warm(); // the map's chasms, worked out off the server thread
        });
        MapNet.register(modBus);
        com.porcupinestudios.stormlight.world.Realms.register(modBus);
        com.porcupinestudios.stormlight.weather.RosharWeather.register(); // the shared weather model, highstorms
        com.porcupinestudios.stormlight.weather.Highstorms.register(modBus); // spheres charging, shelter
        com.porcupinestudios.stormlight.weather.PlantSettings.register(); // plants.json
        com.porcupinestudios.stormlight.weather.ThinAir.register(); // thin_air.json
        com.porcupinestudios.stormlight.weather.shelter.StormShelter.register(); // the storm shadow map
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
