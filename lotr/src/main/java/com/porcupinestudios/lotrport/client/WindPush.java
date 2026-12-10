package com.porcupinestudios.lotrport.client;

import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.weather.TerrainWind;

import com.google.gson.JsonObject;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.survival.WindExposure;
import com.porcupinestudios.ringbearer.api.provider.Wind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.GsonHelper;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * A gale pushes you (lotr/docs/temperature.md). On foot, walking gets hard from about 17-20 m/s (Beaufort 8) and people
 * are blown over from about 25 m/s: here, above {@code from} m/s the wind where you stand (the weather model's, with
 * the ground's ridges and passes: weather/TerrainWind) pushes you downwind by {@code k} x the excess squared (the
 * wind's force goes with its speed squared), times how exposed you are ({@link WindExposure}: a wall or a hill upwind
 * shelters you; a roof or rock overhead, {@code client/vfx/Emitters.sheltered}, stops it) and its gusts. Sneaking braces against it; in the air you are pushed more. Data {@code wind_push} in
 * {@code storm_style.json}; client config {@code survival.windPush}. Movement is the client's, so the push is too.
 */
@EventBusSubscriber(modid = LotrPort.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class WindPush {
    private static float exposure;

    private WindPush() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.isPaused() || p.isSpectator() || p.getAbilities().flying
                || p.isPassenger() || !LotrClientConfig.WIND_PUSH.get()) {
            return;
        }
        float[] w = ClientWeather.wind();
        if (w == null) {
            return;
        }
        JsonObject d = GsonHelper.getAsJsonObject(com.porcupinestudios.lotrport.client.vfx.StormStyle.data(), "wind_push",
                new JsonObject());
        double speed = Math.hypot(w[0], w[1]);
        double from = GsonHelper.getAsDouble(d, "from", 12);
        if (speed <= from) {
            return;
        }
        if (p.tickCount % 5 == 0) {
            // under a roof or underground the wind can't reach you, however big the cave (issue #167: a blizzard blew
            // players about inside Goblin Town, whose galleries let the upwind rays run free)
            exposure = com.porcupinestudios.lotrport.client.vfx.Emitters.sheltered(mc.level, p.getEyePosition()) ? 0
                    : WindExposure.of(mc.level, p, w[0], w[1], GsonHelper.getAsInt(d, "rays", 3),
                    GsonHelper.getAsDouble(d, "length", 6));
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
            a *= 0.3;
        }
        a = Math.min(a, 0.08);
        p.addDeltaMovement(new net.minecraft.world.phys.Vec3(w[0] / speed * a, 0, w[1] / speed * a));
    }
}
