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

    /**
     * While {@code closed}, DH's far fog ends {@code far} blocks out; else the player's own settings. DH's fog
     * distances are shares of the vanilla view ({@code view} blocks: 1.0 is its nearest edge).
     */
    static void apply(boolean closed, float far, float view) {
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
                vanillaFog(fog, false);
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
        var endValue = farFog.farFogEndDistance();
        float end = far / Math.max(16, view);
        Float min = endValue.getMinValue();
        Float max = endValue.getMaxValue();
        end = Math.max(min == null ? 0 : min, Math.min(max == null ? 5 : max, end));
        if (!set) {
            boolean ok = fog.enableDhFog().setValue(true);
            ok &= fog.color().setValue(EDhApiFogColorMode.USE_WORLD_FOG_COLOR);
            vanillaFog(fog, true); // DH turns the vanilla fog off by default, and with it the region look's fog
            ok &= farFog.farFogStartDistance().setValue(0f);
            ok &= farFog.farFogMinThickness().setValue(0f);
            ok &= farFog.farFogMaxThickness().setValue(1f);
            set = true;
            com.porcupinestudios.lotrport.LotrPort.LOG.info("[dh] far fog closed in to {} blocks ({} of the view){}",
                    Math.round(far), end, ok ? "" : "; DH refused some settings");
        }
        if (Math.abs(end - lastEnd) > 0.0005f) {
            if (!endValue.setValue(end)) {
                com.porcupinestudios.lotrport.LotrPort.LOG.info("[dh] DH refused fog end {} (now {})", end,
                        endValue.getValue());
            }
            lastEnd = end;
        }
    }

    /** Keeps the vanilla fog on ({@code on}), or gives the player's setting back. */
    private static void vanillaFog(IDhApiFogConfig fog, boolean on) {
        try {
            if (on) {
                boolean a = fog.enableVanillaFog().setValue(true);
                boolean b = fog.disableVanillaFog().setValue(false);
                if (!a && !b) {
                    com.porcupinestudios.lotrport.LotrPort.LOG.info("[dh] DH refused to keep the vanilla fog on");
                }
            } else {
                fog.enableVanillaFog().clearValue();
                fog.disableVanillaFog().clearValue();
            }
        } catch (RuntimeException e) {
            // one of the two is a deprecated alias in some DH versions
        }
    }
}
