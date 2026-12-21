package com.porcupinestudios.ringbearer.api.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.porcupinestudios.ringbearer.api.data.MergedJsonLoader;
import com.porcupinestudios.ringbearer.api.exposure.Exposure;
import com.porcupinestudios.ringbearer.api.provider.Wind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A gale pushes you, in every world on the simulated weather (api/docs/exposure.md; moved from the LOTR port
 * 2026-12-18). On foot, walking gets hard from about 17-20 m/s (Beaufort 8) and people are blown over from about
 * 25 m/s: here, above {@code from} m/s the wind where you stand ({@link ClientWeather#wind}, with the ground's ridges
 * and passes) pushes you downwind by {@code k} x the excess squared (the wind's force goes with its speed squared),
 * times how exposed you are ({@link Exposure#wind}: a wall or a hill upwind shelters you; a roof or rock overhead stops
 * it) and its gusts. Sneaking braces against it; in the air you are pushed more. Client resources
 * {@code assets/<ns>/ringbearer/weather/wind_push.json}, every namespace's merged ({@code worlds_off}: dimensions that push
 * players their own way); CLIENT config {@code weather.windPush}. Movement is the client's, so the push is too.
 */
public final class WindPush {
    private static volatile JsonObject data = new JsonObject();
    private static float exposure;

    private WindPush() {}

    static void register(IEventBus modBus) {
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(
                new MergedJsonLoader("ringbearer/weather", "wind_push", o -> data = o)));
        NeoForge.EVENT_BUS.addListener(WindPush::tick);
    }

    /** The merged settings (for other client effects that follow the same numbers). */
    public static JsonObject data() {
        return data;
    }

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused() || p.isSpectator() || p.getAbilities().flying
                || p.isPassenger() || !WeatherClientConfig.WIND_PUSH.get()) {
            return;
        }
        float[] w = ClientWeather.wind();
        if (w == null) {
            return;
        }
        JsonObject d = data;
        double speed = Math.hypot(w[0], w[1]);
        double from = GsonHelper.getAsDouble(d, "from", 12);
        if (speed <= from || off(d, mc.level.dimension().location().toString())) {
            return;
        }
        if (p.tickCount % 5 == 0) {
            exposure = Exposure.wind(mc.level, p, w[0], w[1], GsonHelper.getAsInt(d, "rays", 3),
                    GsonHelper.getAsDouble(d, "length", 6), GsonHelper.getAsInt(d, "roof_scan", 32));
        }
        if (exposure <= 0) {
            return;
        }
        double gust = new Wind(w[0], w[1], w[2], 0.03).gust(mc.level.getGameTime(), p.getX(), p.getZ());
        double a = GsonHelper.getAsDouble(d, "k", 0.00012) * Math.pow(speed * gust - from, 2) * exposure;
        if (p.isShiftKeyDown()) {
            a *= GsonHelper.getAsDouble(d, "sneak", 0.3);
        }
        if (!p.onGround()) {
            a *= GsonHelper.getAsDouble(d, "air", 1.6);
        }
        if (p.isInWater()) {
            a *= GsonHelper.getAsDouble(d, "water", 0.3);
        }
        a = Math.min(a, GsonHelper.getAsDouble(d, "max", 0.08));
        p.addDeltaMovement(new Vec3(w[0] / speed * a, 0, w[1] / speed * a));
    }

    private static boolean off(JsonObject d, String dimension) {
        for (JsonElement e : GsonHelper.getAsJsonArray(d, "worlds_off", new com.google.gson.JsonArray())) {
            if (e.getAsString().equals(dimension)) {
                return true;
            }
        }
        return false;
    }
}
