package com.porcupinestudios.stormlight.client;

import com.google.gson.JsonParser;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.spren.Cusicesh;
import com.porcupinestudios.stormlight.spren.NatureSpren;
import java.io.Reader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Draws Cusicesh rising from Kasitor's bay each morning (spren/Cusicesh holds the timing and shape): a column of soft
 * blue light out of the water, four arms arching down to rest their hands on it, and a face high up on its east side
 * that keeps changing. Particles forced visible from far off, so the city's waterfront sees it.
 */
public final class CusiceshFx {
    private CusiceshFx() {
    }

    private static volatile Cusicesh.Settings settings = Cusicesh.Settings.DEFAULT;
    private static final RandomSource RANDOM = RandomSource.create();

    public static final ResourceManagerReloadListener RELOAD = CusiceshFx::reload;

    private static void reload(ResourceManager rm) {
        var id = StormlightArchive.id("spren/cusicesh.json");
        settings = Cusicesh.Settings.DEFAULT;
        rm.getResource(id).ifPresent(res -> {
            try (Reader r = res.openAsReader()) {
                settings = Cusicesh.Settings.of(JsonParser.parseReader(r).getAsJsonObject());
            } catch (Exception e) {
                StormlightArchive.LOG.warn("Couldn't read {}: {}; using built-in Cusicesh numbers", id, e.toString());
            }
        });
    }

    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null || mc.isPaused()
                || !level.dimension().location().equals(StormlightArchive.id("roshar"))) {
            return;
        }
        Cusicesh.Settings s = settings;
        double cx = s.x() + 0.5, cz = s.z() + 0.5;
        if (Math.hypot(player.getX() - cx, player.getZ() - cz) > s.viewRange()) {
            return;
        }
        double f = Cusicesh.risen(s, level.getDayTime());
        if (f <= 0) {
            return;
        }
        double base = level.getSeaLevel() - 0.5, h = s.height() * f;
        for (int i = 0; i < s.bodyPerTick() * f; i++) {          // the body: a column, swelling at the shoulders
            double y = RANDOM.nextDouble() * h;
            double k = y / Math.max(1, h);
            double r = s.radius() * (0.75 + 0.35 * Math.sin(Math.PI * Math.min(1, k * 1.2))) * Math.sqrt(RANDOM.nextDouble());
            double a = RANDOM.nextDouble() * Math.PI * 2;
            level.addAlwaysVisibleParticle(NatureSpren.CUSICESH.get(), true, cx + Math.cos(a) * r, base + y,
                    cz + Math.sin(a) * r, 0, 0.02 + RANDOM.nextDouble() * 0.03, 0);
        }
        if (f > 0.6) {
            for (int arm = 0; arm < 4; arm++) {
                for (int i = 0; i < s.armPerTick(); i++) {
                    double[] p = Cusicesh.arm(s, arm, RANDOM.nextDouble(), h);
                    double j = s.radius() * 0.18;          // an arm is thick, not a line
                    level.addAlwaysVisibleParticle(NatureSpren.CUSICESH.get(), true, cx + p[0] + (RANDOM.nextDouble() - 0.5) * 2 * j,
                            base + p[1] + (RANDOM.nextDouble() - 0.5) * 2 * j, cz + p[2] + (RANDOM.nextDouble() - 0.5) * 2 * j, 0, 0.01, 0);
                }
            }
        }
        if (f > 0.9 && level.getGameTime() % s.faceTicks() == 0) {   // its face looks east and keeps changing
            level.addAlwaysVisibleParticle(NatureSpren.CUSICESH_FACE.get(), true, cx + s.radius() * 0.9, base + h - s.faceSize() * 0.4,
                    cz, s.faceSize(), 0, 0);
        }
    }
}
