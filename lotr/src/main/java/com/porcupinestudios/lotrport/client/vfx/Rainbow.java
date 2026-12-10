package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.ringbearer.api.client.SkyMask;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.client.IrisCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Rainbows: with the sun low behind you and rain falling the other way (a shower passing, or a storm's rain in sight
 * opposite the sun, from the weather model), a bow 42 degrees round the point opposite the sun, red outside, and a
 * faint second bow at 51 with its colours turned round, as real ones are. Drawn in the sky pass; under an Iris shader
 * pack, whose fog covers the sky, projected with the sky pass's camera and drawn over the finished frame where the
 * sky shows ({@link SkyMask}; without the mask, fading out toward the horizon where land may stand in front). Data: {@code storm_style.json} {@code rainbow};
 * client config {@code vfx.skyStorms}.
 */
public final class Rainbow {
    private static final float DOME = 100;
    /** red, orange, yellow, green, blue, violet: outer edge first. */
    private static final float[][] BANDS = {{0.95f, 0.18f, 0.12f}, {1f, 0.55f, 0.1f}, {1f, 0.92f, 0.25f},
            {0.25f, 0.85f, 0.3f}, {0.2f, 0.45f, 1f}, {0.55f, 0.25f, 0.85f}};
    private static float shown;
    private static long lastNanos;

    private Rainbow() {}

    private static JsonObject data() {
        return GsonHelper.getAsJsonObject(StormStyle.data(), "rainbow", new JsonObject());
    }

    /** The direction toward the sun (vanilla's sun crosses the zenith, rising in the east). */
    static Vec3 sun(ClientLevel level, float pt) {
        double a = level.getTimeOfDay(pt) * Math.PI * 2; // 0 noon, 0.25 dusk
        return new Vec3(-Math.sin(a), Math.cos(a), 0);
    }

    /** How strong the bow wants to be now, 0-1. */
    static float target(ClientLevel level, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (!LotrClientConfig.VFX_SKY_STORMS.get() || mc.player == null) {
            return 0;
        }
        JsonObject d = data();
        Vec3 sun = sun(level, pt);
        double elev = Math.toDegrees(Math.asin(Math.clamp(sun.y, -1, 1)));
        double maxElev = GsonHelper.getAsDouble(d, "sun_max_deg", 40);
        // the sun must be up and lower than the bow is wide, or the whole bow is under the horizon
        float sunK = (float) (Math.clamp(elev / 3, 0, 1) * Math.clamp((maxElev - elev) / 8, 0, 1));
        if (sunK <= 0) {
            return 0;
        }
        // sunlight must reach the rain: not under thick cloud here
        float lit = Math.clamp((0.85f - ClientWeather.cloud()) / 0.35f, 0, 1);
        if (ClientWeather.cloud() < 0) {
            lit = 1;
        }
        // rain the other way from the sun: a storm's rain in sight, or a light shower here
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double hx = -sun.x;
        double hz = -sun.z;
        double hl = Math.hypot(hx, hz);
        float away = hl < 1e-4 ? 0 : SkyStorms.rainToward(eye.x, eye.z, hx / hl, hz / hl,
                GsonHelper.getAsDouble(d, "max_km", 40));
        float rain = Math.max(0, ClientWeather.rain());
        float shower = Math.clamp(rain * 4, 0, 1) * Math.clamp((0.6f - rain) / 0.3f, 0, 1);
        return sunK * lit * Math.max(away, shower) * GsonHelper.getAsFloat(d, "strength", 0.35f);
    }

    /** Eases the bow in and out (several seconds), once a frame. */
    private static float step(ClientLevel level, float pt) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.2f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        float want = target(level, pt);
        float rate = dt / Math.max(0.1f, GsonHelper.getAsFloat(data(), "ease_seconds", 6));
        shown += Math.clamp(want - shown, -rate, rate);
        return shown;
    }

    /** In the sky pass, without a shader pack. {@code sky}: the sky pass's world-oriented view matrix. */
    public static void render(ClientLevel level, Matrix4f sky, float pt) {
        float k = step(level, pt);
        if (k <= 0.003f || IrisCompat.shaderPackInUse()) {
            return;
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        bows(sun(level, pt), k, (dir, r, g, b, a) -> buf.addVertex(sky, (float) dir.x * DOME, (float) dir.y * DOME,
                (float) dir.z * DOME).setColor(r, g, b, a), false);
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
    }

    /** Under a shader pack: over the finished frame, with the sky pass's projection and view ({@code pv}). */
    static void overlay(GuiGraphics g, Matrix4f pv) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !IrisCompat.shaderPackInUse()) {
            return;
        }
        float pt = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float k = step(level, pt);
        if (k <= 0.003f) {
            return;
        }
        float strength = GsonHelper.getAsFloat(data(), "pack_strength", 1.3f);
        if (SkyMask.begin()) { // only where the sky shows: trees and hills stay in front
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            Vector4f v = new Vector4f();
            bows(sun(level, pt), k * strength, (dir, r, gr, b, a) -> {
                v.set((float) dir.x * DOME, (float) dir.y * DOME, (float) dir.z * DOME, 1).mul(pv);
                float w = Math.max(0.001f, v.w);
                buf.addVertex(v.x / w, v.y / w, SkyMask.FAR).setColor(r, gr, b, v.w <= 0.001f ? 0 : a);
            }, false);
            MeshData mesh = buf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
            SkyMask.end();
            return;
        }
        int gw = g.guiWidth();
        int gh = g.guiHeight();
        Matrix4f gm = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vector4f v = new Vector4f();
        bows(sun(level, pt), k * strength, (dir, r, gr, b, a) -> {
            v.set((float) dir.x * DOME, (float) dir.y * DOME, (float) dir.z * DOME, 1).mul(pv);
            float w = Math.max(0.001f, v.w); // behind the camera: the quad is skipped by its alpha below
            buf.addVertex(gm, (v.x / w * 0.5f + 0.5f) * gw, (1 - (v.y / w * 0.5f + 0.5f)) * gh, 0)
                    .setColor(r, gr, b, v.w <= 0.001f ? 0 : a);
        }, true);
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
    }

    private interface Vertex {
        void add(Vec3 dir, float r, float g, float b, float a);
    }

    /**
     * The primary and secondary bows as quads: bands across the bow's width, segments along it, only above the
     * horizon. {@code horizonFade}: fade out over the lowest degrees (drawn over a frame where land may stand).
     */
    private static void bows(Vec3 sun, float k, Vertex out, boolean horizonFade) {
        JsonObject d = data();
        Vec3 anti = sun.scale(-1).normalize();
        // a basis round the anti-solar point: sun's path is in the x-y plane, so z is square to it
        Vec3 u = new Vec3(0, 0, 1);
        Vec3 w = anti.cross(u).normalize();
        float width = GsonHelper.getAsFloat(d, "width_deg", 2.2f);
        float fadeDeg = horizonFade ? GsonHelper.getAsFloat(d, "pack_horizon_deg", 6) : 1;
        bow(anti, u, w, 42 - width / 2, width, false, k, fadeDeg, out);
        float second = GsonHelper.getAsFloat(d, "secondary", 0.35f);
        if (second > 0) {
            bow(anti, u, w, 50.5f, width * 1.6f, true, k * second, fadeDeg, out);
        }
    }

    private static void bow(Vec3 anti, Vec3 u, Vec3 w, float inner, float width, boolean reversed, float k,
            float fadeDeg, Vertex out) {
        int segs = 72;
        int bands = BANDS.length;
        for (int i = 0; i < segs; i++) {
            double p0 = Math.PI * 2 * i / segs;
            double p1 = Math.PI * 2 * (i + 1) / segs;
            for (int b = 0; b < bands; b++) {
                // outer edge red (primary); the secondary is the other way round
                int ci = reversed ? bands - 1 - b : b;
                float[] c = BANDS[ci];
                float rOut = inner + width * (bands - b) / bands;
                float rIn = inner + width * (bands - b - 1) / bands;
                // soft edges: the outermost and innermost bands fainter
                float edge = b == 0 || b == bands - 1 ? 0.55f : 1;
                Vec3 a0 = at(anti, u, w, rOut, p0);
                Vec3 a1 = at(anti, u, w, rOut, p1);
                Vec3 b1 = at(anti, u, w, rIn, p1);
                Vec3 b0 = at(anti, u, w, rIn, p0);
                if (a0.y < 0 && a1.y < 0 && b0.y < 0 && b1.y < 0) {
                    continue; // under the horizon
                }
                out.add(a0, c[0], c[1], c[2], k * edge * fade(a0, fadeDeg));
                out.add(a1, c[0], c[1], c[2], k * edge * fade(a1, fadeDeg));
                out.add(b1, c[0], c[1], c[2], k * edge * fade(b1, fadeDeg));
                out.add(b0, c[0], c[1], c[2], k * edge * fade(b0, fadeDeg));
            }
        }
    }

    private static Vec3 at(Vec3 anti, Vec3 u, Vec3 w, float radiusDeg, double around) {
        double r = Math.toRadians(radiusDeg);
        return anti.scale(Math.cos(r)).add(u.scale(Math.sin(r) * Math.cos(around))).add(w.scale(Math.sin(r) * Math.sin(around)));
    }

    /** 0 at and under the horizon, 1 from {@code deg} above it. */
    private static float fade(Vec3 dir, float deg) {
        double elev = Math.toDegrees(Math.asin(Math.clamp(dir.y, -1, 1)));
        return (float) Math.clamp(elev / deg, 0, 1);
    }
}
