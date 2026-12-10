package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.stormlight.world.Realms;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

/**
 * A highstorm as the player sees it (the shared model's storm walls, sent with the local weather: ringbearer_api
 * {@code client/ClientWeather.wall}, {@code wallAhead}). Coming: the stormwall, a dark curtain of water and debris
 * standing over the land to the east, closing at the wall's speed. Here: the fog closes in to a few dozen blocks and
 * darkens to slate, over vanilla's rain and thunder at the storm's strength. Plain shapes and fog only, so shader
 * packs draw it as they draw everything else. Roshar only.
 */
public final class HighstormSky {
    /** The wall's curtain: how far it is drawn along its length, and its height over the camera. */
    private static final double HALF_LENGTH = 1200;
    private static final double TOP = 150;
    private static final double SEGMENT = 24;

    private HighstormSky() {}

    /** The wall's height over the player at a z: a slow swell, and billows rolling along it. */
    private static double billow(double z, long t, int layer) {
        return TOP + 30 * Math.sin(z / 140.0 + t / 60.0 + layer) + 14 * Math.sin(z / 23.0 - t / 17.0 + layer * 3);
    }

    /** A quad from bottom (first two corners) to top (last two), each edge its own colour. */
    private static void quad(com.mojang.blaze3d.vertex.VertexConsumer buf, Matrix4f m, double ax, double ay, double az,
            double bx, double by, double bz, double cx, double cy, double cz, double dx, double dy, double dz, int r0,
            int g0, int b0, int a0, int r1, int g1, int b1, int a1) {
        buf.addVertex(m, (float) ax, (float) ay, (float) az).setColor(r0, g0, b0, a0);
        buf.addVertex(m, (float) bx, (float) by, (float) bz).setColor(r0, g0, b0, a0);
        buf.addVertex(m, (float) cx, (float) cy, (float) cz).setColor(r1, g1, b1, a1);
        buf.addVertex(m, (float) dx, (float) dy, (float) dz).setColor(r1, g1, b1, a1);
    }

    private static boolean inRoshar() {
        var level = Minecraft.getInstance().level;
        return level != null && Realms.isRoshar(level);
    }

    static void fog(ViewportEvent.RenderFog e) {
        float w = ClientWeather.wall();
        if (w <= 0.01f || !inRoshar()) {
            return;
        }
        float k = Math.min(1, w * 1.3f);
        e.setNearPlaneDistance(Mth.lerp(k, e.getNearPlaneDistance(), 0));
        e.setFarPlaneDistance(Mth.lerp(k, e.getFarPlaneDistance(), 28));
        e.setCanceled(true);
    }

    static void fogColor(ViewportEvent.ComputeFogColor e) {
        float w = ClientWeather.wall();
        float ahead = ClientWeather.wallAhead();
        float k = Math.min(0.85f, w * 1.2f);
        if (ahead > 0) { // the sky dims as the wall comes on
            k = Math.max(k, 0.3f * (float) Mth.clamp(1 - ahead / 1500.0, 0, 1));
        }
        if (k <= 0.01f || !inRoshar()) {
            return;
        }
        e.setRed(Mth.lerp(k, e.getRed(), 0.17f));
        e.setGreen(Mth.lerp(k, e.getGreen(), 0.19f));
        e.setBlue(Mth.lerp(k, e.getBlue(), 0.23f));
    }

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        float ahead = ClientWeather.wallAhead();
        Minecraft mc = Minecraft.getInstance();
        if (ahead <= 0 || mc.player == null || !inRoshar()) {
            return;
        }
        Camera cam = e.getCamera();
        double camX = cam.getPosition().x;
        double camY = cam.getPosition().y;
        double camZ = cam.getPosition().z;
        // the front at the player's z is ahead blocks east; follow the player smoothly
        double wallX = mc.player.getX() + ahead - camX;
        Matrix4f m = new Matrix4f(e.getModelViewMatrix());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity();
        RenderSystem.applyModelViewMatrix();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        long t = mc.level.getGameTime();
        double bottom = mc.level.getMinBuildHeight() - camY;
        double base = mc.player.getY() - camY;
        for (int layer = 0; layer < 3; layer++) {
            double x = wallX + layer * 18; // three sheets, the nearest thinnest
            int alpha = layer == 0 ? 140 : layer == 1 ? 200 : 250;
            for (double z = -HALF_LENGTH; z < HALF_LENGTH; z += SEGMENT) {
                double z0 = z + Math.floor(camZ / SEGMENT) * SEGMENT - camZ;
                double z1 = z0 + SEGMENT;
                double h0 = billow(z0 + camZ, t, layer);
                double h1 = billow(z1 + camZ, t, layer);
                double l0 = 8 * Math.sin((z0 + camZ) / 37.0 + layer * 2);
                double l1 = 8 * Math.sin((z1 + camZ) / 37.0 + layer * 2);
                double body0 = base + h0 * 0.8;
                double body1 = base + h1 * 0.8;
                // the body: near black water and stone at the foot, storm-grey above
                quad(buf, m, x + l0, bottom, z0, x + l1, bottom, z1, x + l1 - 10, body1, z1, x + l0 - 10, body0, z0,
                        18, 19, 22, alpha, 58, 56, 56, alpha);
                // the crest: a lighter, broken edge of spray and cloud thinning into the sky
                quad(buf, m, x + l0 - 10, body0, z0, x + l1 - 10, body1, z1, x + l1 - 24, base + h1, z1,
                        x + l0 - 24, base + h0, z0, 58, 56, 56, alpha, 120, 114, 108, 0);
            }
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }
}
