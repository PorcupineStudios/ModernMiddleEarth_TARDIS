package com.porcupinestudios.lotrport.shared;

import com.porcupinestudios.ringbearer.api.weather.Weathers;

import com.porcupinestudios.lotrport.colony.Colonies;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.world.LotrDimensions;
import com.porcupinestudios.lotrport.world.map.MiddleEarthMap;
import com.porcupinestudios.ringbearer.api.provider.PlanetSurface;
import com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent;
import com.porcupinestudios.ringbearer.api.world.StartWorld;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.IEventBus;

/**
 * Everything this mod offers through the shared Ring Bearer API. Condition types are registered by
 * {@link com.porcupinestudios.lotrport.faction.FactionConditions}.
 */
public final class SharedApiHooks {
    private SharedApiHooks() {}

    public static void register(IEventBus modBus) {
        // Middle-earth is a start world (the default one when this mod is installed): new players, the TARDIS wreck
        // and bedless respawns go to its spawn, found on dry land near the map's centre (the Shire).
        modBus.addListener((RegisterProvidersEvent event) -> event.startWorld(new StartWorld(
                LotrDimensions.MIDDLE_EARTH, 10, com.porcupinestudios.lotrport.world.LotrWorldgen::findSpawn)));
        // Middle-earth is a planet at full size (Aaron, 2026-11-04): exactly LOTR's map, looping at its edges, and the
        // globe seen from space is painted from the map.
        modBus.addListener((RegisterProvidersEvent event) -> event.planet(level ->
                LotrDimensions.isMiddleEarth(level) ? Optional.of(middleEarthPlanet()) : Optional.empty()));
        // The wind in Middle-earth is the weather model's: the API answers for every simulated world (Weathers.wind).
        // The air temperature in Middle-earth is the weather model's (season/Seasons.temperature, degrees C): for
        // Ring Realms' colonists and anything else that feels the weather. NaN outside Middle-earth: no answer.
        modBus.addListener((RegisterProvidersEvent event) -> event.temperature((level, pos) -> {
            double t = com.porcupinestudios.lotrport.season.Seasons.temperature(level, pos);
            return Double.isFinite(t) ? java.util.OptionalDouble.of(t) : java.util.OptionalDouble.empty();
        }));
        // Middle-earth's roads for Ring Realms' caravans: map roads and road works; caravans wear road works.
        modBus.addListener((RegisterProvidersEvent event) -> event.road(
                new com.porcupinestudios.lotrport.road.CaravanRoads()));
        // The shared map key (M) opens Middle-earth's map in Middle-earth, and anywhere no other world's map fits (as
        // LOTR's map always opened).
        modBus.addListener((RegisterProvidersEvent event) -> event.map(new com.porcupinestudios.ringbearer.api.provider.MapProvider() {
            @Override
            public net.minecraft.resources.ResourceLocation id() {
                return LotrPort.id("middle_earth");
            }

            @Override
            public Fit fit(net.minecraft.server.level.ServerPlayer player) {
                return LotrDimensions.isMiddleEarth(player.serverLevel()) ? Fit.HERE : Fit.ANYWHERE;
            }

            @Override
            public void open(net.minecraft.server.level.ServerPlayer player) {
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                        com.porcupinestudios.lotrport.net.MapNet.data(player));
            }
        }));
        // Middle-earth's seasons are the Shire Reckoning's (season/Seasons).
        modBus.addListener(com.porcupinestudios.lotrport.season.Seasons::providers);
        // Middle-earth's days and years for the shared clock: 48000-tick days, the Shire Reckoning's year, the sun's
        // day long in summer and short in winter (progress/MiddleEarthTime.model).
        modBus.addListener((RegisterProvidersEvent event) -> event.dayModel(
                com.porcupinestudios.lotrport.progress.MiddleEarthTime::model));
        // What a time traveller gets of Middle-earth: alignment then, the weather then (time/LotrTimeLayers).
        com.porcupinestudios.lotrport.time.LotrTimeLayers.register(modBus);
        // What killing Middle-earth's people and moving alignment in the past costs on the paradox meter.
        com.porcupinestudios.lotrport.time.LotrParadox.register(modBus);
        // Colonists research TARDIS tech for their founder's crew.
        modBus.addListener((RegisterProvidersEvent event) -> event.researchers((server, player) ->
                Colonies.get(server).researchers(server, player)));
    }

    /** Middle-earth's planet surface: exactly the map. */
    public static PlanetSurface middleEarthPlanet() {
        MiddleEarthMap map = MiddleEarthMap.get();
        BlockPos min = map.blockOfPixel(0, 0);
        BlockPos max = map.blockOfPixel(map.width(), map.height());
        return new PlanetSurface(min.getX(), max.getX(), min.getZ(), max.getZ(),
                Optional.of(new PlanetSurface.Picture(LotrPort.id("textures/gui/map.png"), min.getX(), max.getX(),
                        min.getZ(), max.getZ(), -1)));
    }
}
