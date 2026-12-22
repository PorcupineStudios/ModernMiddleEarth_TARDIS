package com.porcupinestudios.tardisrb;

import com.mojang.logging.LogUtils;
import com.porcupinestudios.tardisrb.block.TardisBlocks;
import com.porcupinestudios.tardisrb.command.TardisCommand;
import com.porcupinestudios.tardisrb.compat.create.CreateCompat;
import com.porcupinestudios.tardisrb.door.Doors;
import com.porcupinestudios.tardisrb.door.Windows;
import com.porcupinestudios.tardisrb.interior.Protection;
import com.porcupinestudios.tardisrb.entity.TardisEntities;
import com.porcupinestudios.tardisrb.flight.CrashSite;
import com.porcupinestudios.tardisrb.flight.Piloting;
import com.porcupinestudios.tardisrb.gametest.WorldCheck;
import com.porcupinestudios.tardisrb.net.ConsoleNet;
import com.porcupinestudios.tardisrb.net.DoorNet;
import com.porcupinestudios.tardisrb.net.SkyNet;
import com.porcupinestudios.tardisrb.net.ArchitectNet;
import com.porcupinestudios.tardisrb.net.WorkshopNet;
import com.porcupinestudios.tardisrb.repair.WorldDamage;
import com.porcupinestudios.tardisrb.research.Researching;
import com.porcupinestudios.tardisrb.space.SpaceTravel;
import com.porcupinestudios.tardisrb.progression.Health;
import com.porcupinestudios.tardisrb.progression.TardisConditions;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(TardisRB.MOD_ID)
public final class TardisRB {
    public static final String MOD_ID = "tardis_rb";
    public static final Logger LOG = LogUtils.getLogger();

    public TardisRB(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        TardisConditions.register(modBus);
        TardisContent.register();
        TardisCommand.register();
        TardisBlocks.register(modBus);
        com.porcupinestudios.tardisrb.engine.EngineFluids.register(modBus);
        com.porcupinestudios.tardisrb.engine.EnginePorts.register(modBus);
        TardisEntities.register(modBus);
        Piloting.register();
        Vortex.register();
        com.porcupinestudios.tardisrb.flight.Materialise.register();
        com.porcupinestudios.tardisrb.block.Exteriors.register();
        com.porcupinestudios.tardisrb.flight.TardisSounds.register(modBus);
        ConsoleNet.register(modBus);
        DoorNet.register(modBus);
        CrashSite.register();
        CreateCompat.register(modBus);
        com.porcupinestudios.tardisrb.compat.cyberman.CybermanCompat.register(modBus);
        if (net.neoforged.fml.ModList.get().isLoaded("sable")) {
            com.porcupinestudios.tardisrb.compat.sable.ShipOrbits.register();
        }
        WorldCheck.register();
        Researching.register();
        WorldDamage.register();
        Health.register();
        Doors.register();
        Windows.register();
        Protection.register();
        com.porcupinestudios.tardisrb.interior.Themes.register();
        com.porcupinestudios.tardisrb.interior.ThemeProcessor.register(modBus);
        com.porcupinestudios.tardisrb.interior.Regenerator.register();
        WorkshopNet.register(modBus);
        ArchitectNet.register(modBus);
        com.porcupinestudios.tardisrb.net.RegenNet.register(modBus);
        com.porcupinestudios.tardisrb.net.PilotNet.register(modBus);
        SkyNet.register(modBus);
        SpaceTravel.register();
        com.porcupinestudios.tardisrb.time.TimeTravel.register(modBus);
        com.porcupinestudios.tardisrb.time.gear.TimeGear.register(modBus);
        com.porcupinestudios.tardisrb.creature.vashta.VashtaContent.register(modBus);
        com.porcupinestudios.tardisrb.creature.vashta.library.LibraryContent.register(modBus);
        LOG.info("TARDIS: Ring Bearer loading");
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
