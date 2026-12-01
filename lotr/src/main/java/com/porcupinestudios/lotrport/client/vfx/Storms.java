package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.client.Atmosphere;
import com.porcupinestudios.lotrport.compat.iris.IrisCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Storms and mist in the vanilla fog, after the region look ({@code client/Atmosphere}) has set it: rain in a land
 * whose look has a {@code vfx.storm} closes the fog in to its {@code fog_end} in the storm's colour (a sandstorm's
 * ochre, a blizzard's white, Mordor's ash), with {@link Emitters} blowing its particles. With an Iris shader pack on,
 * the valley mist ({@link VfxPost} draws it without one) is folded in here too, so the pack, which is given the
 * vanilla fog, still shows it. Client config {@code vfx.storms}.
 */
public final class Storms {
    private Storms() {}

    static void fog(ViewportEvent.RenderFog event) {
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN || event.getType() != FogType.NONE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !LotrClientConfig.ATMOSPHERE.get()) {
            return;
        }
        float near = event.getNearPlaneDistance();
        float far = event.getFarPlaneDistance();
        float k = 0;
        float want = far;
        VfxSpec.Storm storm = Emitters.stormKind();
        if (storm != null && LotrClientConfig.VFX_STORMS.get() && Emitters.storm() > 0.001f) {
            k = Emitters.storm();
            want = Math.min(far, event.getRenderer().getRenderDistance() * storm.fogEnd());
        }
        VfxSpec.Mist mist = Atmosphere.vfx().mist();
        if (mist != null && IrisCompat.shaderPackInUse() && LotrClientConfig.VFX_MIST.get()) {
            double top = Emitters.mistTop(mist, mc.level);
            double y = event.getCamera().getPosition().y;
            float m = VfxPost.mistNow(mist, mc.level) * (float) Math.max(0, Math.min(1, (top + 24 - y) / 24));
            if (m > 0.01f) {
                float mistFar = (float) Math.max(24, Math.min(far, 3.0 / Math.max(1e-4, mist.density())));
                want = Math.min(want, far + (mistFar - far) * m);
                k = Math.max(k, m);
            }
        }
        // the weather model's fog where you stand (radiation and sea fog), for every land
        float model = com.porcupinestudios.lotrport.client.ClientWeather.fog();
        if (model > 0.02f && LotrClientConfig.VFX_MIST.get()) {
            float fogFar = Math.max(20, far * 0.12f);
            float m = (float) Math.pow(model, 1.2);
            want = Math.min(want, far + (fogFar - far) * m);
            k = Math.max(k, m);
        }
        if (k <= 0) {
            return;
        }
        float f = far + (want - far) * k;
        event.setFarPlaneDistance(f);
        event.setNearPlaneDistance(Math.min(near, f * 0.15f));
        event.setCanceled(true);
    }

    static void fogColor(ViewportEvent.ComputeFogColor event) {
        VfxSpec.Storm storm = Emitters.stormKind();
        float k = Emitters.storm();
        if (storm == null || k <= 0.001f || !LotrClientConfig.VFX_STORMS.get()) {
            return;
        }
        int c = storm.color();
        float bright = Math.max(0.25f, Math.max(event.getRed(), Math.max(event.getGreen(), event.getBlue())));
        float s = 0.85f * k;
        event.setRed(event.getRed() * (1 - s) + (c >> 16 & 255) / 255f * bright * s);
        event.setGreen(event.getGreen() * (1 - s) + (c >> 8 & 255) / 255f * bright * s);
        event.setBlue(event.getBlue() * (1 - s) + (c & 255) / 255f * bright * s);
    }
}
