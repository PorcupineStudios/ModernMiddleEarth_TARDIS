package com.porcupinestudios.ringbearer.api;

import com.mojang.logging.LogUtils;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import com.porcupinestudios.ringbearer.api.history.HistoryRecorder;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * Shared API of the Ring Bearer pack: what more than one mod needs (time and history, the recorder and paradoxes,
 * weather and exposure, worlds, maps, player races, scrying, rigs and large navigation, mob variants, conditions and providers). Every mod
 * depends on it, and it depends on none of them. The package map: api/docs/README.md.
 */
@Mod(RingBearerApi.MOD_ID)
public final class RingBearerApi {
    public static final String MOD_ID = "ringbearer_api";
    public static final Logger LOG = LogUtils.getLogger();

    public RingBearerApi(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, ApiConfig.SPEC);
        ApiComponents.register(modBus);
        com.porcupinestudios.ringbearer.api.variant.MobVariants.register(modBus, NeoForge.EVENT_BUS);
        Conditions.register(modBus);
        Providers.register(modBus);
        com.porcupinestudios.ringbearer.api.weather.Weathers.init(modBus); // the simulated weather (api/docs/weather.md)
        com.porcupinestudios.ringbearer.api.exposure.Rooms.register(); // rooms and shelter (api/docs/exposure.md)
        com.porcupinestudios.ringbearer.api.map.MapKeyNet.register(modBus);
        com.porcupinestudios.ringbearer.api.race.Races.register(modBus); // races and disguises (api/docs/races.md)
        com.porcupinestudios.ringbearer.api.scry.Scrying.register(modBus); // seeing far places (api/docs/scrying.md)
        com.porcupinestudios.ringbearer.api.rig.Rigs.register(modBus);
        com.porcupinestudios.ringbearer.api.navigation.SizeProfile.register();
        com.porcupinestudios.ringbearer.api.navigation.PathSync.register(modBus);
        HistoryRecorder.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.time.WorldClock.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.world.Worlds.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.time.PlayedClock.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.time.TimeLayers.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.time.ClockNet.register(modBus, NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.record.BlockLog.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.record.EntityLog.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.record.RecorderCommand.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.paradox.Echoes.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.paradox.Paradox.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.age.Ages.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.age.AgeCommand.register(NeoForge.EVENT_BUS);
        com.porcupinestudios.ringbearer.api.gametest.TestParts.register(NeoForge.EVENT_BUS); // CI only
        com.porcupinestudios.ringbearer.api.gametest.TestCleanup.register(NeoForge.EVENT_BUS); // test runs only
        com.porcupinestudios.ringbearer.api.gametest.TestLoadReport.register(NeoForge.EVENT_BUS); // test runs only
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
