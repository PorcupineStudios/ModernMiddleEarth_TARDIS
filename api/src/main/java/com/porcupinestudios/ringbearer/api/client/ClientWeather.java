package com.porcupinestudios.ringbearer.api.client;

import com.porcupinestudios.ringbearer.api.RingBearerApi;
import com.porcupinestudios.ringbearer.api.weather.WeatherNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The weather where the player stands in a simulated world (Middle-earth, Roshar), from the server's model (weather/Weathers, every second):
 * the level's rain and thunder ease toward it (so vanilla draws the rain and the effects read it), in a land with no
 * rain the lifted dust stands in for the rain level (the effects' sandstorms), and the model's wind blows the
 * particles ({@link #wind}). With no word from the server for three seconds, vanilla's weather is left alone.
 */
@EventBusSubscriber(modid = RingBearerApi.MOD_ID, value = Dist.CLIENT)
public final class ClientWeather {
    /** Run after each client weather tick, for a mod's rain and storm effects (the LOTR port's RainFx). */
    public static Runnable afterTick = () -> { };

    private static WeatherNet.Local target;
    private static long heard = Long.MIN_VALUE;
    private static float rain;
    private static float thunder;
    private static float windU;
    private static float windV;
    private static float cloud;
    private static float ash;
    private static float fog;
    private static float blizzard;
    private static float wall;

    private ClientWeather() {}

    public static void receive(WeatherNet.Local local) {
        target = local;
        ClientLevel level = Minecraft.getInstance().level;
        heard = level == null ? 0 : level.getGameTime();
    }

    /** Whether the server's model drives the weather here now. */
    public static boolean active() {
        ClientLevel level = Minecraft.getInstance().level;
        return target != null && level != null && level.getGameTime() - heard < 60 && level.getGameTime() >= heard;
    }

    /** The model's wind here (m/s, east and south, then gustiness 0-1), or null when there is none. */
    public static float[] wind() {
        return active() ? new float[] { windU, windV,
                Math.min(1, 0.2f + 0.5f * target.thunder() + 0.05f * Math.min(4, target.rain())) } : null;
    }

    /** Cloud overhead (0-1), eased; 0 when the model doesn't drive the weather. */
    public static float cloud() {
        return active() ? cloud : 0;
    }

    /** Rain (0-1, as the level's rain) and thunder (0-1) here, eased; 0 when the model doesn't drive the weather. */
    /** The rain or snow falling here (mm/h of water), from the model; 0 when it doesn't drive the weather. */
    public static float rainRate() {
        return active() ? target.rain() : 0;
    }

    public static float rain() {
        return active() ? rain : 0;
    }

    /** Orodruin's ash in the air here (0-1+), eased. */
    public static float ash() {
        return active() ? ash : 0;
    }

    /** The model's fog here (0-1), eased; -1 when the model doesn't drive the weather. */
    public static float fog() {
        return active() ? fog : -1;
    }

    public static float thunder() {
        return active() ? thunder : 0;
    }

    /** How much of a blizzard there is here (0-1), eased. */
    public static float blizzard() {
        return active() ? blizzard : 0;
    }

    /** How much of a storm wall (a highstorm) is on here (0-1), eased; 0 when none. */
    public static float wall() {
        return active() ? wall : 0;
    }

    /** Blocks to the next storm wall coming (east of here), or -1 when none is in sight. */
    public static float wallAhead() {
        return active() ? target.wallAhead() : -1;
    }

    /** The model's temperature here (C), or NaN. */
    public static float temperature() {
        return active() ? target.temperature() : Float.NaN;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || !active() || mc.isPaused()) {
            return;
        }
        boolean dry = level.getBiome(mc.player.blockPosition()).value()
                .getPrecipitationAt(mc.player.blockPosition()) == Biome.Precipitation.NONE;
        float want = dry ? Math.max(target.level(), target.dust()) : target.level();
        rain += Math.clamp(want - rain, -0.01f, 0.01f);
        thunder += Math.clamp(target.thunder() - thunder, -0.01f, 0.01f);
        cloud += Math.clamp(target.cloud() - cloud, -0.005f, 0.005f);
        ash += Math.clamp(target.ash() - ash, -0.004f, 0.004f);
        fog += Math.clamp(target.fog() - fog, -0.003f, 0.003f);
        blizzard += Math.clamp(target.blizzard() - blizzard, -0.006f, 0.006f);
        wall += Math.clamp(target.wall() - wall, -0.02f, 0.05f); // a wall strikes fast and leaves slowly
        windU += (target.windU() - windU) * 0.02f;
        windV += (target.windV() - windV) * 0.02f;
        level.setRainLevel(rain);
        level.setThunderLevel(thunder);
        afterTick.run();
    }
}
