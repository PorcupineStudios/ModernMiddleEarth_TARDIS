package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.weather.Clouds;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The sky box under the weather (lotr/docs/weather.md "Storm sky"): under a storm or an overcast the sky dome, the
 * fog's colour (which colours the horizon, the land past the loaded chunks and the clouds' own haze), the sunrise
 * glow, the stars and the sun all go grey, so beyond the loaded chunks there is never a clear blue sky under a storm.
 * How overcast: the cloud map's low and mid cover round the player (overhead and out to ~60 km, the near counting
 * most) and the local weather's cloud, eased; how dark: the cloud's water and the rain. Client config
 * {@code vfx.stormStyle}.
 */
public final class StormSky {
    private static float overcast;
    private static float darkness;
    private static long lastTick = Long.MIN_VALUE;

    private StormSky() {}

    /** How overcast it is here now (0 clear .. 1 a full storm deck), eased each tick. */
    public static float overcast() {
        return LotrClientConfig.VFX_STORM_STYLE.get() && ClientWeather.active() ? overcast : 0;
    }

    /** The grey the sky goes toward, as a share of its own brightness (darker for wetter, rainier cloud). */
    public static float greyFactor() {
        return 0.92f - 0.5f * darkness;
    }

    static void update(ClientLevel level) {
        if (level.getGameTime() == lastTick) {
            return;
        }
        lastTick = level.getGameTime();
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double ring1 = 25_000 / com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().metresPerBlock;
        double ring2 = 60_000 / com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().metresPerBlock;
        float cover = 0;
        float water = 0;
        float weight = 0;
        for (int k = 0; k < 9; k++) {
            double r = k == 0 ? 0 : k <= 4 ? ring1 : ring2;
            double a = k * Math.PI / 2 + (k > 4 ? Math.PI / 4 : 0);
            double x = eye.x + Math.cos(a) * r;
            double z = eye.z + Math.sin(a) * r;
            float w = k == 0 ? 3 : k <= 4 ? 1 : 0.5f;
            float low = CloudSky.coverAt(x, z, Clouds.LOW_COVER);
            float mid = CloudSky.coverAt(x, z, Clouds.MID_COVER);
            cover += w * Math.max(low, 0.75f * mid);
            water += w * CloudSky.coverAt(x, z, Clouds.WATER);
            weight += w;
        }
        cover /= weight;
        water /= weight;
        // the local weather's cloud and rain when the map says less (or isn't here yet)
        cover = Math.max(cover, ClientWeather.cloud() * 0.9f);
        float rain = ClientWeather.rain();
        float want = smooth((cover - 0.35f) / 0.55f);
        want = Math.max(want, Math.min(1, rain * 1.3f));
        float dark = Math.min(1, water * 0.8f + rain * 0.5f + ClientWeather.thunder() * 0.4f);
        overcast += (want - overcast) * 0.03f;
        darkness += (dark - darkness) * 0.03f;
    }

    /** The sky dome's colour under the weather. */
    public static Vec3 sky(ClientLevel level, Vec3 sky) {
        update(level);
        float k = overcast() * 0.92f;
        if (k <= 0.001f) {
            return sky;
        }
        double lum = 0.3 * sky.x + 0.55 * sky.y + 0.15 * sky.z;
        double g = lum * greyFactor();
        return new Vec3(sky.x + (g - sky.x) * k, sky.y + (g - sky.y) * k, sky.z + (g * 1.04 - sky.z) * k);
    }

    /** How much of the clear sky's lights (the sunrise glow, the stars, the sun and moon) still show: 1 clear. */
    public static float clearShare() {
        return 1 - overcast() * 0.95f;
    }

    /** The fog's colour under the weather: the horizon and the land past the loaded chunks go the storm's grey. */
    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        update(mc.level);
        float k = overcast() * 0.88f;
        if (k <= 0.001f) {
            return;
        }
        float r = event.getRed();
        float g = event.getGreen();
        float b = event.getBlue();
        float lum = 0.3f * r + 0.55f * g + 0.15f * b;
        float grey = lum * greyFactor();
        event.setRed(r + (grey - r) * k);
        event.setGreen(g + (grey - g) * k);
        event.setBlue(b + (grey * 1.04f - b) * k);
    }

    private static float smooth(float x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
