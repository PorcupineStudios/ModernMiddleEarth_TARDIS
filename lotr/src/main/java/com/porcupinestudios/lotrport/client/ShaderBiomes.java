package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.compat.iris.IrisBiomes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * On joining a world with Iris loaded: Iris's category of each Middle-earth biome from the data
 * ({@link IrisBiomes#applyCategories}), and a log line with the shader id Rivendell has, which says the biome ids are
 * in ({@code compat/iris/IrisBiomes}, docs/plans/shader-visuals.md).
 */
@EventBusSubscriber(modid = LotrPort.MOD_ID, value = Dist.CLIENT)
public final class ShaderBiomes {
    private ShaderBiomes() {}

    @SubscribeEvent
    public static void loggedIn(ClientPlayerNetworkEvent.LoggingIn event) {
        if (!ModList.get().isLoaded("iris")) {
            return;
        }
        IrisBiomes.applyCategories(event.getPlayer().level().registryAccess());
        LotrPort.LOG.info("[shaders] Iris biome id of rivendell: {}",
                IrisBiomes.idOf(ResourceKey.create(Registries.BIOME, LotrPort.id("rivendell"))));
    }
}
