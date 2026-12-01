package com.porcupinestudios.lotrport.compat.dh;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogColorMode;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfig;
import com.seibel.distanthorizons.api.interfaces.config.client.IDhApiFarFogConfig;
import com.seibel.distanthorizons.api.interfaces.config.client.IDhApiFogConfig;

/** The calls into Distant Horizons' API; loaded only when DH is ({@link DhFog}). */
final class DhBridge {
    private static boolean set;
    private static float lastEnd = -1;

    private DhBridge() {}

    /** While {@code closed}, DH's far fog ends {@code far} blocks out; else the player's own settings. */
    static void apply(boolean closed, float far) {
        IDhApiConfig configs = DhApi.Delayed.configs;
        if (configs == null) {
            return; // DH not set up yet
        }
        IDhApiFogConfig fog = configs.graphics().fog();
        IDhApiFarFogConfig farFog = fog.farFog();
        if (!closed) {
            if (set) {
                fog.enableDhFog().clearValue();
                fog.color().clearValue();
                farFog.farFogStartDistance().clearValue();
                farFog.farFogEndDistance().clearValue();
                farFog.farFogMinThickness().clearValue();
                farFog.farFogMaxThickness().clearValue();
                set = false;
                lastEnd = -1;
                com.porcupinestudios.lotrport.LotrPort.LOG.info("[dh] far fog given back to the player's settings");
            }
            return;
        }
        // DH's distances are shares of its own render distance
        float dhBlocks = Math.max(16, configs.graphics().chunkRenderDistance().getValue() * 16f);
        float end = Math.clamp(far / dhBlocks, 0.001f, 1f);
        if (!set) {
            fog.enableDhFog().setValue(true);
            fog.color().setValue(EDhApiFogColorMode.USE_WORLD_FOG_COLOR);
            farFog.farFogStartDistance().setValue(0f);
            farFog.farFogMinThickness().setValue(0f);
            farFog.farFogMaxThickness().setValue(1f);
            set = true;
            com.porcupinestudios.lotrport.LotrPort.LOG.info("[dh] far fog closed in to {} blocks ({} of DH's {})",
                    Math.round(far), end, Math.round(dhBlocks));
        }
        if (Math.abs(end - lastEnd) > 0.0005f) {
            farFog.farFogEndDistance().setValue(end);
            lastEnd = end;
        }
    }
}
