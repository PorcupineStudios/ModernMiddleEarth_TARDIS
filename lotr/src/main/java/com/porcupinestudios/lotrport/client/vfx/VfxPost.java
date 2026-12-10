package com.porcupinestudios.lotrport.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.lotrport.client.Atmosphere;
import com.porcupinestudios.ringbearer.api.client.IrisCompat;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The depth effects ({@code shaders/core/vfx.*}): a height mist lying in valleys (the region's {@code vfx.mist}) and
 * sun shafts streaming past trees and peaks ({@code vfx.shafts}). They read the world's depth, which only the vanilla
 * pipeline leaves for us, so they run after the level and before the colour grade, and only without a shader pack;
 * with one, packs draw their own volumetric fog and light, and {@link Storms} folds the mist into the vanilla fog the
 * pack is given. Client config {@code vfx.mist}, {@code vfx.shafts}.
 */
public final class VfxPost {
    private static ShaderInstance shader;
    private static RenderTarget copy;

    private VfxPost() {}

    static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), LotrPort.id("vfx"),
                DefaultVertexFormat.POSITION), s -> shader = s);
    }

    /** How strong a region's mist is at this time of day: its {@code times} (night, dawn, day, dusk) eased. */
    static float mistNow(VfxSpec.Mist mist, ClientLevel level) {
        float t = level.getTimeOfDay(1); // 0 noon, 0.25 dusk, 0.5 midnight, 0.75 dawn
        float[] w = mist.times(); // night, dawn, day, dusk
        float[] at = {0.5f, 0.75f, 0f, 0.25f};
        float best = 0;
        float total = 0;
        for (int i = 0; i < 4; i++) {
            float d = Math.abs(t - at[i]);
            d = Math.min(d, 1 - d);
            float k = Math.max(0, 1 - d / 0.25f);
            best += w[i] * k;
            total += k;
        }
        float base = total == 0 ? 0 : best / total;
        // the weather model's fog (humid, still, clear nights in low ground) thickens or thins the region's mist
        float model = com.porcupinestudios.ringbearer.api.client.ClientWeather.fog();
        return model < 0 ? base : base * Math.min(1.2f, 0.35f + 0.85f * model);
    }

    static void afterLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || shader == null
                || IrisCompat.shaderPackInUse() || !LotrClientConfig.ATMOSPHERE.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        VfxSpec spec = Atmosphere.vfx();
        float mist = 0;
        double top = 0;
        VfxSpec.Mist m = spec.mist();
        if (m != null && LotrClientConfig.VFX_MIST.get()) {
            mist = m.density() * mistNow(m, level) * LotrClientConfig.ATMOSPHERE_STRENGTH.get().floatValue();
            top = Emitters.mistTop(m, level);
        }
        float day = Emitters.daylight(level);
        float clear = 1 - level.getRainLevel(pt);
        float shafts = LotrClientConfig.VFX_SHAFTS.get() ? spec.shafts() * clear : 0;
        float[] sun = sunScreen(level, event, pt);
        if (mist <= 0.0005f && (shafts <= 0.001f || sun[2] <= 0)) {
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width;
        int h = main.height;
        if (copy == null) {
            copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        } else if (copy.width != w || copy.height != h) {
            copy.resize(w, h, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(true);

        Matrix4f projInv = new Matrix4f(event.getProjectionMatrix()).invert();
        Matrix4f viewInv = new Matrix4f(event.getModelViewMatrix()).invert();
        shader.safeGetUniform("ProjInv").set(projInv);
        shader.safeGetUniform("ViewInv").set(viewInv);
        shader.safeGetUniform("CameraY").set((float) event.getCamera().getPosition().y);
        shader.safeGetUniform("Far").set((float) mc.options.getEffectiveRenderDistance() * 16f);
        shader.safeGetUniform("MistDensity").set(mist);
        shader.safeGetUniform("MistTop").set((float) top);
        shader.safeGetUniform("MistFalloff").set(m == null ? 6 : m.falloff());
        if (m != null) {
            // the mist takes the light of the hour: pale by day, blue-grey at night, warmed at dawn and dusk by the fog
            float[] fog = RenderSystem.getShaderFogColor();
            float lit = 0.16f + 0.84f * day;
            int c = m.color();
            shader.safeGetUniform("MistColor").set(
                    ((c >> 16 & 255) / 255f * 0.8f + fog[0] * 0.2f) * lit,
                    ((c >> 8 & 255) / 255f * 0.8f + fog[1] * 0.2f) * lit,
                    ((c & 255) / 255f * 0.8f + fog[2] * 0.2f) * lit + 0.03f * (1 - day));
        }
        float warm = 1 - Math.abs(day - 0.5f) * 2; // low sun: warmer shafts
        shader.safeGetUniform("SunScreen").set(sun[0], sun[1], sun[2]);
        shader.safeGetUniform("SunColor").set(1f, 0.92f - 0.15f * warm, 0.75f - 0.3f * warm);
        shader.safeGetUniform("Shafts").set(shafts);
        shader.safeGetUniform("Time").set((float) (level.getGameTime() % 1000));
        shader.setSampler("DiffuseSampler", copy.getColorTextureId());
        shader.setSampler("DepthSampler", main.getDepthTextureId());
        RenderSystem.setShader(() -> shader);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
    }

    /**
     * The sun's place on the screen (uv) and how much it shows (0..1): above the horizon, in front of the camera and
     * not far off the screen's edge. The sun's direction is the sky renderer's: turned -90 degrees about y, then by the
     * time of day about x.
     */
    static float[] sunScreen(ClientLevel level, RenderLevelStageEvent event, float pt) {
        float a = level.getTimeOfDay(pt) * Mth.TWO_PI;
        float dx = -Mth.sin(a);
        float dy = Mth.cos(a);
        Vector4f v = new Vector4f(dx * 100, dy * 100, 0, 0);
        event.getModelViewMatrix().transform(v);
        v.w = 1;
        event.getProjectionMatrix().transform(v);
        if (v.w <= 0) {
            return new float[] {0.5f, 0.5f, 0};
        }
        float x = v.x / v.w;
        float y = v.y / v.w;
        float onScreen = 1 - Mth.clamp((Math.max(Math.abs(x), Math.abs(y)) - 1) / 0.6f, 0, 1);
        float up = Mth.clamp((dy + 0.05f) / 0.25f, 0, 1);
        return new float[] {x * 0.5f + 0.5f, y * 0.5f + 0.5f, onScreen * up};
    }
}
