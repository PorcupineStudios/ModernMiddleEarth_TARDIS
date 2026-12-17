package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.client.Atmosphere;
import com.porcupinestudios.ringbearer.api.client.IrisCompat;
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
        // how far you see in the rain or snow falling here, by how heavy it is (weather/Severity)
        if (com.porcupinestudios.ringbearer.api.client.ClientWeather.active() && LotrClientConfig.VFX_STORM_STYLE.get()) {
            boolean snow = mc.player != null && mc.level.getBiome(mc.player.blockPosition()).value()
                    .getPrecipitationAt(mc.player.blockPosition()) == net.minecraft.world.level.biome.Biome.Precipitation.SNOW;
            float vis = RainFx.visibilityBlocks(snow);
            if (vis < far && mc.player != null && mc.level.canSeeSky(mc.player.blockPosition().above())) {
                want = Math.min(want, Math.max(12, vis));
                k = Math.max(k, Math.min(1, com.porcupinestudios.ringbearer.api.client.ClientWeather.rain() * 1.5f));
            }
        }
        // the weather model's fog where you stand (radiation and sea fog), for every land
        float model = com.porcupinestudios.ringbearer.api.client.ClientWeather.fog();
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

    /**
     * Under a shader pack, which ignores the vanilla fog above: the storm's and the weather model's fog as a haze for
     * {@code client/ColorGrade} to draw over the pack's frame: [r, g, b, amount, fog end (share of the view)], amount
     * 0 when there is none. Strengths from {@code shader_packs.json} ({@code storm_haze}, {@code fog_haze},
     * {@code fog_color}).
     */
    public static float[] packHaze(com.google.gson.JsonObject d) {
        float[] out = new float[5];
        out[4] = 1;
        if (!LotrClientConfig.ATMOSPHERE.get()) {
            return out;
        }
        VfxSpec.Storm storm = Emitters.stormKind();
        float k = Emitters.storm();
        if (storm != null && k > 0.001f && LotrClientConfig.VFX_STORMS.get()) {
            add(out, storm.color(), net.minecraft.util.GsonHelper.getAsFloat(d, "storm_haze", 0.7f) * k, storm.fogEnd());
        }
        float model = com.porcupinestudios.ringbearer.api.client.ClientWeather.fog();
        if (model > 0.02f && LotrClientConfig.VFX_MIST.get()) {
            int c = 0xB8BCC0;
            try {
                c = Integer.parseInt(net.minecraft.util.GsonHelper.getAsString(d, "fog_color", "#b8bcc0").replace("#", ""), 16);
            } catch (NumberFormatException ignored) {
            }
            add(out, c, net.minecraft.util.GsonHelper.getAsFloat(d, "fog_haze", 0.75f) * (float) Math.pow(model, 1.2), 0.12f);
        }
        return out;
    }

    /** Layers a haze onto another: amounts combine as stacked layers, colours by amount, the nearer end wins. */
    public static void add(float[] h, int rgb, float a, float end) {
        a = Math.clamp(a, 0, 1);
        if (a <= 0) {
            return;
        }
        float total = 1 - (1 - h[3]) * (1 - a);
        float w = a / Math.max(1e-4f, h[3] + a);
        h[0] += ((rgb >> 16 & 255) / 255f - h[0]) * w;
        h[1] += ((rgb >> 8 & 255) / 255f - h[1]) * w;
        h[2] += ((rgb & 255) / 255f - h[2]) * w;
        h[3] = total;
        h[4] = Math.min(h[4], end);
    }
}
