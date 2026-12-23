package com.porcupinestudios.ringrealms;

import com.mojang.logging.LogUtils;
import com.porcupinestudios.ringrealms.def.Defs;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * Ring Realms: colonies and kingdoms. Depends only on the shared API; read {@code ringrealms/CLAUDE.md} first and the
 * design in {@code docs/plans/ring-realms.md}.
 */
@Mod(RingRealms.MOD_ID)
public final class RingRealms {
    public static final String MOD_ID = "ringrealms";
    public static final Logger LOG = LogUtils.getLogger();

    public RingRealms(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, RRConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, RRClientConfig.SPEC);
        RRContent.register(modBus);
        Defs.register();
        modBus.addListener((com.porcupinestudios.ringbearer.api.provider.RegisterProvidersEvent e) -> e.towns(
                new com.porcupinestudios.ringrealms.sim.Towns()));
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
