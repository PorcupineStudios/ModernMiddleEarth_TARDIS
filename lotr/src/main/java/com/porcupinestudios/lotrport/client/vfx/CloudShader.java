package com.porcupinestudios.lotrport.client.vfx;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.weather.WeatherNet;
import com.porcupinestudios.ringbearer.api.weather.Clouds;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * The cloud sky drawn by our own shader ({@code shaders/core/cloud_sky.fsh}; lotr/docs/weather.md "Clouds in the
 * sky"): each pixel's ray marched through the weather model's cloud layers over the curved earth. The low cloud is a
 * volume shaped by its kind (heaped cumulus with flat bases and rounded tops climbing to the model's tower height,
 * lumpy stratocumulus, grey stratus, deep dark nimbostratus, a cumulonimbus mountain with its anvil), lit by the sun
 * with a shadow step toward it and forward scattering (bright rims against the sun), greyer as it holds more water;
 * mid cloud a thin volume (altocumulus cloudlets, an altostratus veil), high cloud a sheet (cirrus fibres,
 * cirrostratus, cirrocumulus grains); rain shafts hang under raining cloud; distance hazes all of it.
 *
 * <p>The model's cloud map comes as three small textures (cover, kind and tower, ground and rain: 26 km a pixel),
 * the shapes from one tiling noise texture (puffs, fbm, billows, fibres) made once off the render thread. Drawn at a
 * fraction of the screen's size ({@code vfx.cloudResolution}) and laid over the sky. Under a shader pack, which
 * replaces core shaders, the textured sheets of {@link CloudSky} draw instead.
 */
public final class CloudShader {
    private static ShaderInstance shader;
    private static ShaderInstance blit;
    private static ShaderInstance accum;
    /** The accumulated clouds of the last frames, two targets in turn. */
    private static final TextureTarget[] HISTORY = new TextureTarget[2];
    private static int flip;
    private static boolean historyValid;
    private static long frame;
    private static Matrix4f prevViewProj = new Matrix4f();
    private static DynamicTexture cover;
    private static DynamicTexture kind;
    private static DynamicTexture extra;
    private static DynamicTexture noise;
    private static CompletableFuture<NativeImage> makingNoise;
    private static int mapSize;
    private static TextureTarget target;
    private static final double[] DRIFT = new double[4];
    private static long lastNanos;
    private static boolean failed;

    private CloudShader() {}

    public static void register(RegisterShadersEvent event) throws IOException {
        // a driver that can't compile them leaves the cloud sky to the textured sheets; it never stops the game loading
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), LotrPort.id("cloud_sky"),
                    DefaultVertexFormat.POSITION), s -> shader = s);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), LotrPort.id("cloud_blit"),
                    DefaultVertexFormat.POSITION), s -> blit = s);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), LotrPort.id("cloud_accum"),
                    DefaultVertexFormat.POSITION), s -> accum = s);
        } catch (IOException | RuntimeException e) {
            failed = true;
            LotrPort.LOG.error("[weather] the cloud shader didn't compile; the cloud sheets draw instead", e);
        }
    }

    /** Whether the shader draws the clouds (not under a shader pack; config {@code vfx.cloudShader}). */
    public static boolean usable() {
        return !failed && shader != null && blit != null && accum != null && LotrClientConfig.VFX_CLOUD_SHADER.get()
                && !com.porcupinestudios.ringbearer.api.client.IrisCompat.shaderPackInUse();
    }

    /** The map's three textures, refreshed when a new map comes. */
    static void upload(WeatherNet.CloudMap m) {
        int n = m.n();
        if (cover == null || mapSize != n) {
            for (DynamicTexture t : new DynamicTexture[] {cover, kind, extra}) {
                if (t != null) {
                    t.close();
                }
            }
            cover = new DynamicTexture(n, n, false);
            kind = new DynamicTexture(n, n, false);
            extra = new DynamicTexture(n, n, false);
            mapSize = n;
        }
        byte[] c = m.cells();
        int st = WeatherNet.CloudMap.CELL;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int o = (j * n + i) * st;
                cover.getPixels().setPixelRGBA(i, j, abgr(c[o + Clouds.LOW_COVER], c[o + Clouds.MID_COVER],
                        c[o + Clouds.HIGH_COVER], c[o + Clouds.WATER]));
                kind.getPixels().setPixelRGBA(i, j, abgr(c[o + Clouds.LOW_KIND], c[o + Clouds.MID_KIND],
                        c[o + Clouds.HIGH_KIND], c[o + Clouds.TOWER]));
                extra.getPixels().setPixelRGBA(i, j, abgr(c[o + Clouds.STRIDE + 1], c[o + Clouds.STRIDE], (byte) 0,
                        (byte) 255));
            }
        }
        cover.upload();
        kind.upload();
        extra.upload();
        clamp(cover, true);
        clamp(kind, false);
        clamp(extra, true);
    }

    /** Linear (cover, rain) or nearest (kinds) and clamped at the edges. */
    private static void clamp(DynamicTexture t, boolean linear) {
        t.setFilter(linear, false);
        t.bind();
        GlStateManager._texParameter(3553, 10242, 33071); // GL_TEXTURE_WRAP_S: CLAMP_TO_EDGE
        GlStateManager._texParameter(3553, 10243, 33071);
    }

    /** NativeImage pixels are ABGR: r in the low byte. */
    private static int abgr(byte r, byte g, byte b, byte a) {
        return (a & 0xFF) << 24 | (b & 0xFF) << 16 | (g & 0xFF) << 8 | (r & 0xFF);
    }

    private static CompletableFuture<byte[]> makingNoise3d;

    private static boolean noiseReady() {
        if (!CloudNoise3d.ready()) {
            if (makingNoise3d == null) {
                makingNoise3d = CompletableFuture.supplyAsync(CloudNoise3d::make, Util.backgroundExecutor());
            }
            if (!makingNoise3d.isDone()) {
                return false;
            }
            CloudNoise3d.upload(makingNoise3d.join());
        }
        if (noise != null) {
            return true;
        }
        if (makingNoise == null) {
            makingNoise = CompletableFuture.supplyAsync(CloudShader::makeNoise, Util.backgroundExecutor());
            return false;
        }
        if (!makingNoise.isDone()) {
            return false;
        }
        noise = new DynamicTexture(makingNoise.join());
        noise.upload();
        noise.setFilter(true, false);
        // mipmaps: far samples read the noise as smooth as their step (no grain)
        noise.bind();
        org.lwjgl.opengl.GL30.glGenerateMipmap(3553);
        GlStateManager._texParameter(3553, 10241, 9987); // LINEAR_MIPMAP_LINEAR
        return true;
    }

    /** The tiling noise: r puffs, g fbm on warped ground, b billows, a fibres. */
    private static NativeImage makeNoise() {
        int size = 256;
        NativeImage img = new NativeImage(size, size, false);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5) / size;
                double v = (y + 0.5) / size;
                double puffs = CloudSky.puffs(u, v, 8, 0.2);
                double fbm = CloudSky.warped(u, v, 4, 0.25);
                double billow = CloudSky.billow(u, v, 16);
                double warp = 0.1 * CloudSky.fbm(u, v, 3);
                double fibres = CloudSky.fbmXY(u + warp, v, 4, 24);
                img.setPixelRGBA(x, y, abgr(b(puffs), b(fbm), b(billow), b(fibres)));
            }
        }
        return img;
    }

    private static byte b(double v) {
        return (byte) Math.clamp(Math.round(v * 255), 0, 255);
    }

    /** Draws the cloud sky over the sky drawn so far; false when it can't (the sheets draw instead). */
    public static boolean render(ClientLevel level, Matrix4f sky, float partialTick, WeatherNet.CloudMap m) {
        if (!usable() || m == null || cover == null || !noiseReady()) {
            return false;
        }
        try {
            draw(level, sky, partialTick, m);
            return true;
        } catch (RuntimeException e) {
            failed = true; // a driver the shader doesn't suit: the sheets from now on
            LotrPort.LOG.error("[weather] the cloud shader failed; drawing the cloud sheets instead", e);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            return false;
        }
    }

    private static void draw(ClientLevel level, Matrix4f sky, float partialTick, WeatherNet.CloudMap m) {
        Minecraft mc = Minecraft.getInstance();
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double eyeAlt = Math.max(0, eye.y - level.getSeaLevel()) * s.verticalScale;
        drift();
        RenderTarget main = mc.getMainRenderTarget();
        int scale = Math.clamp(LotrClientConfig.VFX_CLOUD_RESOLUTION.get(), 1, 4);
        int w = Math.max(1, main.width / scale);
        int h = Math.max(1, main.height / scale);
        if (target == null || target.width != w || target.height != h) {
            if (target != null) {
                target.destroyBuffers();
            }
            target = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            target.setFilterMode(9729); // linear: soft when laid over the frame
            for (int i = 0; i < 2; i++) {
                if (HISTORY[i] != null) {
                    HISTORY[i].destroyBuffers();
                }
                HISTORY[i] = new TextureTarget(w, h, false, Minecraft.ON_OSX);
                HISTORY[i].setFilterMode(9729);
            }
            historyValid = false;
        }
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        // the ray through each pixel: the sky's rotation and the projection, undone
        Matrix4f inv = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(sky).invert();
        float day = Emitters.daylight(level);
        double angle = level.getTimeOfDay(partialTick) * Math.PI * 2;
        float sunUp = (float) Math.cos(angle);
        float sunX = (float) -Math.sin(angle);
        boolean moon = sunUp < -0.05f;
        float[] dir = moon ? new float[] {-sunX, -sunUp, 0} : new float[] {sunX, sunUp, 0};
        float low = smooth((sunUp + 0.05f) / 0.4f); // the sun's colour: warm low down, white high up
        float[] sunCol = moon ? new float[] {0.16f, 0.18f, 0.24f}
                : new float[] {1f * fade(sunUp), (0.55f + 0.42f * low) * fade(sunUp), (0.32f + 0.6f * low) * fade(sunUp)};
        Vec3 skyCol = level.getSkyColor(eye, partialTick);
        float[] fog = RenderSystem.getShaderFogColor();
        double mpb = s.metresPerBlock;
        double cornerX = (m.x0() - m.cell() / 2.0 - eye.x) * mpb;
        double cornerZ = (m.z0() - m.cell() / 2.0 - eye.z) * mpb;
        double size = m.n() * m.cell() * mpb;
        int quality = Math.clamp(LotrClientConfig.VFX_CLOUD_STEPS.get(), 8, 64);
        double range = LotrClientConfig.VFX_CLOUD_RANGE_KM.get() * 1000.0;
        shader.safeGetUniform("InvViewProj").set(inv);
        shader.safeGetUniform("Map").set((float) cornerX, (float) cornerZ, (float) size, StormSky.overcast());
        shader.safeGetUniform("Eye").set((float) eyeAlt, (float) (System.nanoTime() % 1_000_000_000_000L / 1e9),
                Math.max(day, moon ? 0.25f : 0), StormStyle.flash());
        shader.safeGetUniform("SunDir").set(dir[0], dir[1], dir[2]);
        shader.safeGetUniform("SunColor").set(sunCol[0], sunCol[1], sunCol[2]);
        shader.safeGetUniform("SkyColor").set((float) skyCol.x, (float) skyCol.y, (float) skyCol.z);
        shader.safeGetUniform("HazeColor").set(fog[0], fog[1], fog[2]);
        shader.safeGetUniform("Drift").set((float) DRIFT[0], (float) DRIFT[1], (float) DRIFT[2], (float) DRIFT[3]);
        shader.safeGetUniform("Quality").set((float) quality, (float) Math.max(4, quality / 4),
                (float) Math.min(range, 170_000), (float) range);
        // how much sky one of the target's pixels spans (radians): the noise is read no finer than that
        float pixelAngle = 2f / (Math.max(0.01f, RenderSystem.getProjectionMatrix().m11()) * h);
        frame++;
        shader.safeGetUniform("View").set(pixelAngle, (float) (frame % 4096), 0f, 0f);
        shader.setSampler("CoverSampler", cover.getId());
        shader.setSampler("KindSampler", kind.getId());
        shader.setSampler("ExtraSampler", extra.getId());
        shader.setSampler("NoiseSampler", noise.getId());
        RenderSystem.disableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(() -> shader);
        CloudNoise3d.bind(shader.getId());
        quad();
        CloudNoise3d.unbind();
        // into the history (only when frames are blended: frame_weight under 1; the marching has no dither now, so by
        // default each frame stands alone and the pass is skipped)
        float weight = StormStyle.num("clouds", "frame_weight", 1f);
        TextureTarget into = weight >= 0.999f ? target : HISTORY[flip];
        if (weight < 0.999f) {
        TextureTarget from = HISTORY[1 - flip];
        into.setClearColor(0, 0, 0, 0);
        into.clear(Minecraft.ON_OSX);
        into.bindWrite(true);
        Matrix4f viewProj = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(sky);
        accum.safeGetUniform("InvViewProj").set(inv);
        accum.safeGetUniform("PrevViewProj").set(prevViewProj);
        accum.safeGetUniform("Blend").set(weight, historyValid ? 1f : 0f, 0f, 0f);
        accum.setSampler("CurrentSampler", target.getColorTextureId());
        accum.setSampler("HistorySampler", from.getColorTextureId());
        RenderSystem.setShader(() -> accum);
        quad();
        prevViewProj = viewProj;
        historyValid = true;
        flip = 1 - flip;
        }
        // laid over the sky so far, premultiplied
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        blit.setSampler("DiffuseSampler", into.getColorTextureId());
        RenderSystem.setShader(() -> blit);
        quad();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    private static void quad() {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    /** The wind carries the cloud's shapes (high cloud faster: the wind strengthens with height). */
    private static void drift() {
        long nanos = System.nanoTime();
        double dt = lastNanos == 0 ? 0 : Math.min(0.2, (nanos - lastNanos) / 1e9);
        lastNanos = nanos;
        float[] wind = ClientWeather.wind();
        if (wind == null) {
            return;
        }
        double k = StormStyle.num("clouds", "drift_time_scale", 20);
        DRIFT[0] -= wind[0] * 1.3 * k * dt;
        DRIFT[1] -= wind[1] * 1.3 * k * dt;
        DRIFT[2] -= wind[0] * 2.5 * k * dt;
        DRIFT[3] -= wind[1] * 2.5 * k * dt;
    }

    private static float fade(float sunUp) {
        return smooth((sunUp + 0.12f) / 0.2f);
    }

    private static float smooth(float x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
