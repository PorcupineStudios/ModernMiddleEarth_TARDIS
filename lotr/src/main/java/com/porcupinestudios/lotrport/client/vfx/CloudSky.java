package com.porcupinestudios.lotrport.client.vfx;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.weather.WeatherNet;
import com.porcupinestudios.ringbearer.api.weather.Clouds;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The sky's clouds from the weather model (weather/Clouds; lotr/docs/weather.md "Clouds in the sky"): every kind in
 * its layer, at its real height, hundreds of kilometres out to the horizon, where the model has it.
 *
 * <p>The server sends the clouds of the model cells round the player every five seconds (net/WeatherNet.CloudMap,
 * ~26 km cells). Each layer is a sheet over the map at its height above the ground (low ~0.5-1.5 km, mid ~4 km, high
 * ~9 km), bowed down by the earth's curve, cut into sub-quads; each kind has textures made from tiling noise at three
 * densities (scattered, broken, overcast) drawn from one field with falling thresholds, so a growing cover looks like
 * clouds growing, not fading in. A vertex's colour is the cloud's water (white to slate grey as it fills, near black
 * under a cumulonimbus), the daylight, the low sun's glow (high clouds keep it longest, lit from below after sunset,
 * and most on the side toward the sun) and the haze toward the horizon. Towering cumulus and the anvil-less towers of
 * the map's cumulonimbus stand up as billboards, rain shafts hang under raining cells far off.
 *
 * <p>Cheap by design: the sheets are vertex buffers built every few seconds (or when the map comes or the player has
 * moved a few km) and moved with the wind between; textures are made once, off the render thread, and mipmapped. Drawn
 * in the sky stage with vanilla's textured shader and no depth (as {@link SkyStorms}), so shader packs draw them as
 * sky; under a pack the colours are given as their square root and hard-edged textures are used. Vanilla's clouds are
 * not drawn in Middle-earth while this is on. Client config {@code vfx.cloudSky}, {@code vfx.cloudDetail},
 * {@code vfx.cloudRangeKm}; look data {@code storm_style.json} {@code clouds}.
 */
public final class CloudSky {
    private static final double EARTH = 6_371_000;
    /** Metres per sky unit: the far edge of the sheets (~420 km) sits inside the sky pass's far plane. */
    private static final double SCALE = 4500;
    private static final float DOME = 100;
    private static final int LEVELS = 3;
    private static final int TEX = 256;

    /**
     * Per kind (index = Clouds kind): layer (0 low, 1 mid, 2 high), base above the ground (m, low) or sea (mid,
     * high), texture tile (km), darkest grey when full of water, the texture's max alpha.
     */
    private record Kind(int layer, double base, double tileKm, float dark, float alpha) {
        /** How bright the cloud's underside is with no water in it: low bases are shadowed by the cloud above them. */
        float under() {
            return layer == 0 ? 0.86f : layer == 1 ? 0.93f : 1f;
        }
    }

    private static final Kind[] KINDS = {
        null,
        new Kind(0, 1100, 3.5, 0.55f, 1f), // cumulus
        new Kind(0, 1000, 6, 0.5f, 1f), // stratocumulus
        new Kind(0, 450, 9, 0.55f, 0.97f), // stratus
        new Kind(0, 800, 12, 0.3f, 1f), // nimbostratus
        new Kind(0, 900, 9, 0.2f, 1f), // cumulonimbus
        new Kind(1, 4200, 3, 0.6f, 0.95f), // altocumulus
        new Kind(1, 4600, 16, 0.5f, 0.85f), // altostratus
        new Kind(2, 9200, 24, 0.92f, 0.55f), // cirrus
        new Kind(2, 8800, 30, 0.9f, 0.45f), // cirrostratus
        new Kind(2, 7800, 1.6, 0.9f, 0.75f), // cirrocumulus
    };
    private static final double[] LAYER_REACH_KM = {160, 280, 420};

    private static WeatherNet.CloudMap map;
    private static boolean dirty;
    private static long builtAt;
    private static double refX;
    private static double refZ;
    private static double refAlt;
    /** How far the wind has carried each layer since the sheets were built (m east, m south). */
    private static final double[][] DRIFT = new double[3][2];
    private static long lastNanos;

    private static CompletableFuture<NativeImage[][]> making;
    /** [kind][density] textures, soft and hard-edged (shader packs). */
    private static ResourceLocation[][] soft;
    private static ResourceLocation[][] hard;
    private static ResourceLocation towerTex;
    private static ResourceLocation shaftTex;
    /** The sheets: one buffer per kind and density, null where nothing is drawn. */
    private static final VertexBuffer[][] SHEETS = new VertexBuffer[KINDS.length][LEVELS];
    private static ByteBufferBuilder scratch;
    private static final boolean DEV = System.getProperty("lotr_port.devscript") != null;

    private CloudSky() {}

    /** Whether the cloud sky draws (and vanilla's clouds don't). */
    public static boolean active() {
        return LotrClientConfig.VFX_CLOUD_SKY.get() && map != null && ClientWeather.active();
    }

    public static void receive(WeatherNet.CloudMap m) {
        if (m.cells().length != m.n() * m.n() * WeatherNet.CloudMap.CELL) {
            return;
        }
        map = m;
        dirty = true;
        CloudShader.upload(m);
    }

    /** A byte of the cloud map at a place (0-1, bilinear): a cover or the water; 0 off the map or before it comes. */
    static float coverAt(double x, double z, int offset) {
        return (float) sample(x, z, offset) / 255f;
    }

    /** The low cloud's cover over a place (0-1), for what is hidden behind it. */
    static float lowCoverAt(double x, double z) {
        return (float) sample(x, z, Clouds.LOW_COVER) / 255f;
    }

    private static boolean shaderDrew;

    /** Whether the cloud shader drew this frame's clouds (SkyStorms leaves its towers out then). */
    public static boolean shaderDrawn() {
        return shaderDrew && active();
    }

    /** The cloud shader's sky, or the high and mid sheets: drawn before the storms' towers. */
    public static void renderUpper(ClientLevel level, Matrix4f sky, float partialTick) {
        shaderDrew = active() && CloudShader.render(level, sky, partialTick, map);
        if (!shaderDrew) {
            render(level, sky, partialTick, false);
        }
    }

    /** The low sheet, the towers and the rain shafts: drawn after the storms' towers (not with the shader). */
    public static void renderLower(ClientLevel level, Matrix4f sky, float partialTick) {
        if (!shaderDrew) {
            render(level, sky, partialTick, true);
        }
    }

    private static void render(ClientLevel level, Matrix4f sky, float partialTick, boolean low) {
        if (!active()) {
            return;
        }
        if (!textures()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double eyeAlt = Math.max(0, eye.y - level.getSeaLevel()) * s.verticalScale;
        if (!low) {
            drift(s);
            long now = System.currentTimeMillis();
            double moved = Math.hypot(eye.x - refX, eye.z - refZ) * s.metresPerBlock;
            if (dirty || now - builtAt > StormStyle.num("clouds", "rebuild_ms", 3000) || moved > 2500) {
                build(level, eye, eyeAlt, partialTick, s);
            }
        }
        boolean pack = com.porcupinestudios.ringbearer.api.client.IrisCompat.shaderPackInUse();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        float flash = 1 + StormStyle.flash() * 1.4f;
        RenderSystem.setShaderColor(flash, flash, flash * 1.05f, 1);
        Matrix4f proj = RenderSystem.getProjectionMatrix();
        int[] layers = low ? new int[] {0} : new int[] {2, 1};
        for (int layer : layers) {
            Matrix4f m = new Matrix4f(sky).translate(
                    (float) (((refX - eye.x) * s.metresPerBlock + DRIFT[layer][0]) / SCALE),
                    (float) ((refAlt - eyeAlt) / SCALE),
                    (float) (((refZ - eye.z) * s.metresPerBlock + DRIFT[layer][1]) / SCALE));
            for (int k = 1; k < KINDS.length; k++) {
                if (KINDS[k].layer != layer) {
                    continue;
                }
                for (int lv = 0; lv < LEVELS; lv++) {
                    VertexBuffer vb = SHEETS[k][lv];
                    if (vb == null) {
                        continue;
                    }
                    RenderSystem.setShaderTexture(0, (pack ? hard : soft)[k][lv]);
                    vb.bind();
                    vb.drawWithShader(m, proj, GameRenderer.getPositionTexColorShader());
                    VertexBuffer.unbind();
                }
            }
        }
        if (low) {
            billboards(level, sky, eye, eyeAlt, s, pack);
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableCull();
    }

    /** The wind carries the sheets between builds; high cloud moves faster (the wind strengthens with height). */
    private static void drift(WeatherSettings s) {
        long nanos = System.nanoTime();
        double dt = lastNanos == 0 ? 0 : Math.min(0.2, (nanos - lastNanos) / 1e9);
        lastNanos = nanos;
        float[] wind = ClientWeather.wind();
        if (wind == null) {
            return;
        }
        double k = StormStyle.num("clouds", "drift_time_scale", 20);
        double[] speedUp = {1.3, 2.0, 3.0};
        for (int l = 0; l < 3; l++) {
            DRIFT[l][0] += wind[0] * speedUp[l] * k * dt;
            DRIFT[l][1] += wind[1] * speedUp[l] * k * dt;
        }
    }

    // --- building the sheets ---

    private static void build(ClientLevel level, Vec3 eye, double eyeAlt, float partialTick, WeatherSettings s) {
        WeatherNet.CloudMap m = map;
        dirty = false;
        builtAt = System.currentTimeMillis();
        refX = eye.x;
        refZ = eye.z;
        refAlt = eyeAlt;
        for (double[] d : DRIFT) {
            d[0] = 0;
            d[1] = 0;
        }
        for (VertexBuffer[] row : SHEETS) {
            for (int i = 0; i < row.length; i++) {
                if (row[i] != null) {
                    row[i].close();
                    row[i] = null;
                }
            }
        }
        if (scratch == null) {
            scratch = new ByteBufferBuilder(1 << 20);
        }
        int detail = Math.clamp(LotrClientConfig.VFX_CLOUD_DETAIL.get(), 2, 8);
        double rangeKm = LotrClientConfig.VFX_CLOUD_RANGE_KM.get();
        float day = Emitters.daylight(level);
        float[] fog = RenderSystem.getShaderFogColor().clone();
        double angle = level.getTimeOfDay(partialTick) * Math.PI * 2;
        double sunUp = Math.cos(angle); // the sun's height: 1 noon, 0 the horizon, -1 midnight
        double sunX = -Math.sin(angle); // where the sun stands: west at evening (-x), east at morning
        boolean pack = com.porcupinestudios.ringbearer.api.client.IrisCompat.shaderPackInUse();
        int n = m.n();
        int quads = 0;
        for (int k = 1; k < KINDS.length; k++) {
            Kind kind = KINDS[k];
            double reach = Math.min(rangeKm, LAYER_REACH_KM[kind.layer]) * 1000;
            BufferBuilder[] bufs = new BufferBuilder[LEVELS];
            int[] counts = new int[LEVELS];
            MeshData[] meshes = new MeshData[LEVELS];
            for (int lv = 0; lv < LEVELS; lv++) {
                // one level at a time through the scratch buffer: build, upload, go on
                BufferBuilder buf = new BufferBuilder(scratch, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                bufs[lv] = buf;
                int steps = (n - 1) * detail;
                double[] cornerW = new double[4];
                for (int gj = 0; gj < steps; gj++) {
                    for (int gi = 0; gi < steps; gi++) {
                        // the sub-quad's corners, in cell units from the first cell's middle
                        double fx0 = (double) gi / detail;
                        double fz0 = (double) gj / detail;
                        double fx1 = (double) (gi + 1) / detail;
                        double fz1 = (double) (gj + 1) / detail;
                        double cx = m.x0() + (fx0 + fx1) / 2 * m.cell();
                        double cz = m.z0() + (fz0 + fz1) / 2 * m.cell();
                        double dCentre = Math.hypot(cx - eye.x, cz - eye.z) * s.metresPerBlock;
                        if (dCentre > reach + m.cell() * s.metresPerBlock) {
                            continue;
                        }
                        double[][] corners = {{fx0, fz0}, {fx1, fz0}, {fx1, fz1}, {fx0, fz1}};
                        boolean any = false;
                        for (int q = 0; q < 4; q++) {
                            double cover = cover(m, corners[q][0], corners[q][1], k);
                            cornerW[q] = levelWeight(cover, lv);
                            any |= cornerW[q] > 0.004;
                        }
                        if (!any) {
                            continue;
                        }
                        for (int q = 0; q < 4; q++) {
                            vertex(buf, m, corners[q][0], corners[q][1], k, kind, cornerW[q], eye, s, reach, day, fog,
                                    sunUp, sunX, pack);
                        }
                        counts[lv]++;
                    }
                }
                meshes[lv] = counts[lv] > 0 ? buf.build() : null;
                if (meshes[lv] != null) {
                    VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    vb.bind();
                    vb.upload(meshes[lv]);
                    VertexBuffer.unbind();
                    SHEETS[k][lv] = vb;
                    quads += counts[lv];
                } else if (counts[lv] == 0) {
                    // nothing built: the builder still holds the scratch; finish it empty
                    MeshData none = buf.build();
                    if (none != null) {
                        none.close();
                    }
                }
            }
        }
        if (DEV) {
            LotrPort.LOG.info("[weather] cloud sky: {} sub-quads built round {}, {} ({} x {} cells)", quads,
                    Math.round(eye.x), Math.round(eye.z), n, n);
        }
    }

    /** A kind's cover at a point (cell units from the first cell's middle), bilinear over the cells that have it. */
    private static double cover(WeatherNet.CloudMap m, double fx, double fz, int kind) {
        int layer = KINDS[kind].layer;
        int coverAt = layer == 0 ? Clouds.LOW_COVER : layer == 1 ? Clouds.MID_COVER : Clouds.HIGH_COVER;
        int kindAt = coverAt + 1;
        return bilinear(m, fx, fz, (b, o) -> b[o + kindAt] == kind ? (b[o + coverAt] & 0xFF) / 255.0 : 0);
    }

    private interface CellValue {
        double of(byte[] cells, int offset);
    }

    private static double bilinear(WeatherNet.CloudMap m, double fx, double fz, CellValue v) {
        int n = m.n();
        fx = Math.clamp(fx, 0, n - 1.0001);
        fz = Math.clamp(fz, 0, n - 1.0001);
        int i = (int) fx;
        int j = (int) fz;
        double tx = fx - i;
        double tz = fz - j;
        byte[] c = m.cells();
        int st = WeatherNet.CloudMap.CELL;
        double a = v.of(c, (j * n + i) * st);
        double b = v.of(c, (j * n + i + 1) * st);
        double d = v.of(c, ((j + 1) * n + i) * st);
        double e = v.of(c, ((j + 1) * n + i + 1) * st);
        double top = a + (b - a) * tx;
        return top + (d + (e - d) * tx - top) * tz;
    }

    /** A byte of the map at a block (bilinear), 0-255; 0 off the map. */
    private static double sample(double x, double z, int offset) {
        WeatherNet.CloudMap m = map;
        if (m == null) {
            return 0;
        }
        double fx = (x - m.x0()) / m.cell();
        double fz = (z - m.z0()) / m.cell();
        if (fx < 0 || fz < 0 || fx > m.n() - 1 || fz > m.n() - 1) {
            return 0;
        }
        return bilinear(m, fx, fz, (b, o) -> b[o + offset] & 0xFF);
    }

    /**
     * How much of a density level shows at a cover: scattered fades in to 0.35, gives way to broken by 0.7, broken to
     * overcast by 1 (one noise field, lower thresholds: the clouds grow).
     */
    private static double levelWeight(double cover, int level) {
        return switch (level) {
            case 0 -> smooth(cover / 0.35) * (1 - smooth((cover - 0.35) / 0.35));
            case 1 -> smooth((cover - 0.35) / 0.35) * (1 - smooth((cover - 0.7) / 0.3));
            default -> smooth((cover - 0.7) / 0.3);
        };
    }

    private static void vertex(BufferBuilder buf, WeatherNet.CloudMap m, double fx, double fz, int k, Kind kind,
            double weight, Vec3 eye, WeatherSettings s, double reach, float day, float[] fog, double sunUp, double sunX,
            boolean pack) {
        double wx = m.x0() + fx * m.cell();
        double wz = m.z0() + fz * m.cell();
        double ex = (wx - refX) * s.metresPerBlock;
        double ez = (wz - refZ) * s.metresPerBlock;
        double d = Math.hypot(ex, ez);
        double ground = kind.layer == 0
                ? bilinear(m, fx, fz, (b, o) -> (b[o + Clouds.STRIDE + 1] & 0xFF) * 25.0) : 0;
        double height = ground + kind.base - d * d / (2 * EARTH);
        float y = (float) ((height - refAlt) / SCALE);
        // the texture, fixed to the world (the sheet itself drifts with the wind between builds)
        double tile = kind.tileKm * 1000;
        float u = (float) ((wx * s.metresPerBlock) / tile);
        float v = (float) ((wz * s.metresPerBlock) / tile);
        // colour: the water darkens it; the day lights it; the low sun warms it; the haze takes it far off
        double water = bilinear(m, fx, fz, (b, o) -> (b[o + Clouds.WATER] & 0xFF) / 255.0);
        float lum = Mth.lerp((float) Math.pow(water, 0.8), kind.under(), kind.dark);
        float night = 0.07f;
        float r = lum * (night + (1 - night) * day);
        float g = lum * (night + (1 - night) * day);
        float b = lum * (night * 1.4f + (1 - night * 1.4f) * day);
        // the glow of a low sun: strongest on high cloud, toward the sun's side, on thin cloud; high cloud keeps it
        // after sunset (lit from below)
        double below = kind.layer == 2 ? -0.16 : kind.layer == 1 ? -0.09 : -0.03;
        double glow = sunUp > below && sunUp < 0.3 ? (1 - smooth((sunUp - 0.05) / 0.25)) * smooth((sunUp - below) / 0.06) : 0;
        if (glow > 0) {
            double toward = d < 1 ? 0.5 : 0.5 + 0.5 * (ex / d) * Math.signum(sunX);
            double layerK = kind.layer == 2 ? 1 : kind.layer == 1 ? 0.8 : 0.55;
            float gk = (float) (glow * layerK * (0.45 + 0.55 * toward) * (1 - 0.6 * water));
            float pink = sunUp < 0 ? 0.25f : 0f; // after sunset, rose rather than gold
            float tr = Math.min(1f, 0.35f + 0.8f * lum);
            float tg = (0.6f - 0.25f * pink) * lum + 0.1f;
            float tb = (0.38f + 0.3f * pink) * lum + 0.05f;
            r = Mth.lerp(gk, r, tr);
            g = Mth.lerp(gk, g, tg);
            b = Mth.lerp(gk, b, tb);
        }
        double hazeKm = StormStyle.num("clouds", kind.layer == 0 ? "haze_low_km" : kind.layer == 1 ? "haze_mid_km"
                : "haze_high_km", kind.layer == 0 ? 110 : kind.layer == 1 ? 170 : 260);
        float far = (float) (1 - Math.exp(-d / (hazeKm * 1000)));
        float mix = far * (float) StormStyle.num("clouds", "haze_mix", 0.4f);
        // toward a paler fog (the horizon's haze is whiter than the fog's tint)
        float grey = (fog[0] + fog[1] + fog[2]) / 3;
        r = Mth.clamp(Mth.lerp(mix, r, Mth.lerp(0.5f, fog[0], grey)), 0, 1);
        g = Mth.clamp(Mth.lerp(mix, g, Mth.lerp(0.5f, fog[1], grey)), 0, 1);
        b = Mth.clamp(Mth.lerp(mix, b, Mth.lerp(0.5f, fog[2], grey)), 0, 1);
        float edge = (float) (1 - smooth((d - 0.75 * reach) / (0.25 * reach)));
        // far sheets are seen edge-on and pile up toward the horizon: thin them with distance
        float a = (float) (weight * edge * kind.alpha * (1 - StormStyle.num("clouds", "far_thinning", 0.45f) * far));
        if (pack) {
            r = (float) Math.sqrt(Math.max(0, r));
            g = (float) Math.sqrt(Math.max(0, g));
            b = (float) Math.sqrt(Math.max(0, b));
        }
        buf.addVertex((float) (ex / SCALE), y, (float) (ez / SCALE)).setUv(u, v).setColor(r, g, b, a);
    }

    // --- towers and rain shafts: billboards on the dome, drawn each frame (a few dozen) ---

    private static void billboards(ClientLevel level, Matrix4f sky, Vec3 eye, double eyeAlt, WeatherSettings s,
            boolean pack) {
        WeatherNet.CloudMap m = map;
        int n = m.n();
        byte[] c = m.cells();
        int st = WeatherNet.CloudMap.CELL;
        float day = Emitters.daylight(level);
        float[] fog = RenderSystem.getShaderFogColor();
        float overhead = lowCoverAt(eye.x, eye.z);
        List<float[]> towers = new ArrayList<>();
        List<float[]> shafts = new ArrayList<>();
        double maxTowerKm = StormStyle.num("clouds", "tower_km", 260);
        double maxShaftKm = StormStyle.num("clouds", "shaft_km", 160);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int o = (j * n + i) * st;
                double x = m.x0() + i * m.cell();
                double z = m.z0() + j * m.cell();
                // a little off the cell's middle, the same each time (no grid)
                double jx = (hash(i, j, 1) - 0.5) * 0.6 * m.cell();
                double jz = (hash(i, j, 2) - 0.5) * 0.6 * m.cell();
                double dxb = x + jx - eye.x;
                double dzb = z + jz - eye.z;
                double db = Math.hypot(dxb, dzb);
                double d = db * s.metresPerBlock;
                if (d < 9000) {
                    continue; // close: the sheets and the local weather show it
                }
                int kind = c[o + Clouds.LOW_KIND];
                float cover = (c[o + Clouds.LOW_COVER] & 0xFF) / 255f;
                double ground = (c[o + Clouds.STRIDE + 1] & 0xFF) * 25.0;
                double topKm = (c[o + Clouds.TOWER] & 0xFF) / 20.0;
                float water = (c[o + Clouds.WATER] & 0xFF) / 255f;
                double drop = d * d / (2 * EARTH);
                double hx = dxb / db;
                double hz = dzb / db;
                double base = ground + (kind == Clouds.CUMULONIMBUS ? 900 : 1200);
                float haze = (float) Math.exp(-d / 150000);
                // towering cumulus and cumulonimbus: the map's (thunderstorms in sight are SkyStorms' towers)
                if ((kind == Clouds.CUMULUS && topKm >= 2.6 || kind == Clouds.CUMULONIMBUS) && d < maxTowerKm * 1000
                        && !SkyStorms.stormNear(x, z, m.cell() * 0.8)) {
                    // as wide as it is tall, about: a towering heap, not a pillar
                    double halfM = Math.max(topKm * 1000 * 0.55, m.cell() * s.metresPerBlock * (kind == Clouds.CUMULONIMBUS
                            ? 0.2 : 0.08) * (0.6 + 0.4 * cover));
                    double y0 = Math.atan2(base - eyeAlt - drop, d);
                    double y1 = Math.atan2(topKm * 1000 - eyeAlt - drop, d);
                    if (y1 > Math.atan2(-eyeAlt - drop, d)) {
                        float lit = (0.1f + 0.75f * day) * Mth.lerp(water, 1f, 0.55f);
                        float far = (1 - haze) * 0.7f;
                        float a = (float) (Math.min(1, cover * 1.4) * haze * (1 - 0.85 * overhead));
                        towers.add(new float[] {(float) hx, (float) hz, (float) (DOME * Math.tan(Math.atan2(halfM, d))),
                            (float) (DOME * Math.tan(Math.clamp(y0, -1.2, 1.3))), (float) (DOME * Math.tan(Math.clamp(y1, -1.2, 1.3))),
                            Mth.lerp(far, lit, fog[0]), Mth.lerp(far, lit, fog[1]), Mth.lerp(far, lit * 1.04f, fog[2]), a,
                            (float) hash(i, j, 3)});
                    }
                }
                // rain shafts hanging under raining cells
                float rain = (c[o + Clouds.STRIDE] & 0xFF) / 20f;
                if (rain > 0.35f && d < maxShaftKm * 1000) {
                    double halfM = m.cell() * s.metresPerBlock * 0.28 * Math.min(1, rain / 2);
                    double yg = Math.atan2(ground - eyeAlt - drop, d);
                    double y0 = Math.atan2(base - eyeAlt - drop, d);
                    float lit = (0.08f + 0.5f * day);
                    float far = (1 - haze) * 0.7f;
                    float a = (float) (Math.min(0.75, rain / 3) * haze);
                    shafts.add(new float[] {(float) hx, (float) hz, (float) (DOME * Math.tan(Math.atan2(halfM, d))),
                        (float) (DOME * Math.tan(Math.clamp(yg, -1.2, 1.3))), (float) (DOME * Math.tan(Math.clamp(y0, -1.2, 1.3))),
                        Mth.lerp(far, lit * 0.85f, fog[0]), Mth.lerp(far, lit * 0.88f, fog[1]), Mth.lerp(far, lit, fog[2]), a,
                        (float) (hash(i, j, 4) + System.nanoTime() % 100_000_000_000L / 1e11 * 3)});
                }
            }
        }
        if (pack) {
            for (List<float[]> l : List.of(towers, shafts)) {
                for (float[] q : l) {
                    q[5] = (float) Math.sqrt(q[5]);
                    q[6] = (float) Math.sqrt(q[6]);
                    q[7] = (float) Math.sqrt(q[7]);
                }
            }
        }
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        dome(sky, shafts, shaftTex, true);
        dome(sky, towers, towerTex, false);
    }

    /** Billboards standing on the dome: {hx, hz, half width, bottom, top, r, g, b, a, u offset}. */
    private static void dome(Matrix4f m, List<float[]> quads, ResourceLocation tex, boolean scroll) {
        if (quads.isEmpty()) {
            return;
        }
        RenderSystem.setShaderTexture(0, tex);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (float[] q : quads) {
            float hx = q[0];
            float hz = q[1];
            float px = -hz * q[2];
            float pz = hx * q[2];
            float cx = hx * DOME;
            float cz = hz * DOME;
            float u0 = q[9];
            float vOff = scroll ? q[9] : 0;
            buf.addVertex(m, cx - px, q[3], cz - pz).setUv(u0, 1 + vOff).setColor(q[5], q[6], q[7], q[8]);
            buf.addVertex(m, cx + px, q[3], cz + pz).setUv(u0 + 1, 1 + vOff).setColor(q[5], q[6], q[7], q[8]);
            buf.addVertex(m, cx + px, q[4], cz + pz).setUv(u0 + 1, vOff).setColor(q[5], q[6], q[7], q[8]);
            buf.addVertex(m, cx - px, q[4], cz - pz).setUv(u0, vOff).setColor(q[5], q[6], q[7], q[8]);
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    // --- textures: tiling noise fields, three densities a kind, mipmapped ---

    /** Whether the textures are ready (made off the render thread, uploaded here once). */
    private static boolean textures() {
        if (soft != null) {
            return true;
        }
        if (making == null) {
            making = CompletableFuture.supplyAsync(CloudSky::makeImages, Util.backgroundExecutor());
            return false;
        }
        if (!making.isDone()) {
            return false;
        }
        NativeImage[][] imgs = making.join();
        if (DEV) { // dev runs: the textures as files, to look at
            try {
                java.nio.file.Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
                java.nio.file.Files.createDirectories(dir);
                for (int k = 1; k < KINDS.length; k++) {
                    for (int lv = 0; lv < LEVELS; lv++) {
                        imgs[k][lv * 2].writeToFile(dir.resolve("cloudtex_" + Clouds.NAMES[k] + "_" + lv + ".png"));
                    }
                }
                imgs[0][0].writeToFile(dir.resolve("cloudtex_tower.png"));
            } catch (java.io.IOException e) {
                LotrPort.LOG.warn("[weather] couldn't write the cloud textures", e);
            }
        }
        soft = new ResourceLocation[KINDS.length][LEVELS];
        hard = new ResourceLocation[KINDS.length][LEVELS];
        for (int k = 1; k < KINDS.length; k++) {
            for (int lv = 0; lv < LEVELS; lv++) {
                soft[k][lv] = upload("cloud/" + Clouds.NAMES[k] + "_" + lv, imgs[k][lv * 2]);
                hard[k][lv] = upload("cloud/" + Clouds.NAMES[k] + "_" + lv + "_hard", imgs[k][lv * 2 + 1]);
            }
        }
        towerTex = upload("cloud/tower", imgs[0][0]);
        shaftTex = upload("cloud/shaft", imgs[0][1]);
        return true;
    }

    private static ResourceLocation upload(String name, NativeImage img) {
        ResourceLocation id = LotrPort.id(name);
        Minecraft.getInstance().getTextureManager().register(id, new Mipped(img));
        return id;
    }

    /** A tiling texture with its mip chain (far sheets are minified a long way). */
    private static final class Mipped extends AbstractTexture {
        private final NativeImage image;

        Mipped(NativeImage image) {
            this.image = image;
        }

        @Override
        public void load(ResourceManager manager) {
            int levels = 0;
            for (int w = image.getWidth(); w > 4; w >>= 1) {
                levels++;
            }
            TextureUtil.prepareImage(getId(), levels, image.getWidth(), image.getHeight());
            NativeImage level = image;
            for (int lv = 0; lv <= levels; lv++) {
                level.upload(lv, 0, 0, false);
                if (lv < levels) {
                    NativeImage next = half(level);
                    if (level != image) {
                        level.close();
                    }
                    level = next;
                }
            }
            if (level != image) {
                level.close();
            }
            setFilter(true, true);
        }

        private static NativeImage half(NativeImage in) {
            int w = in.getWidth() / 2;
            int h = in.getHeight() / 2;
            NativeImage out = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int[] sum = new int[4];
                    for (int k = 0; k < 4; k++) {
                        int p = in.getPixelRGBA(2 * x + (k & 1), 2 * y + (k >> 1));
                        for (int ch = 0; ch < 4; ch++) {
                            sum[ch] += (p >>> (ch * 8)) & 0xFF;
                        }
                    }
                    int p = 0;
                    for (int ch = 0; ch < 4; ch++) {
                        p |= (sum[ch] / 4) << (ch * 8);
                    }
                    out.setPixelRGBA(x, y, p);
                }
            }
            return out;
        }
    }

    /** A kind's tiling field: u, v in 0-1, the result 0-1 (thicker cloud higher). */
    private interface Field {
        double at(double u, double v);
    }

    /** Each kind's field, its three thresholds (scattered, broken, overcast), edge softness and core shading. */
    private record Look(Field field, double[] thresholds, double soft, double shade) {}

    private static Look look(int k) {
        return switch (k) {
            // separate heaps with lumpy edges: puffs on warped ground, billows on top
            case Clouds.CUMULUS -> new Look((u, v) -> 0.7 * puffs(u, v, 6, 0.22) + 0.3 * billow(u, v, 12),
                    new double[] {0.62, 0.52, 0.34}, 0.05, 0.35);
            // rolls and patches that merge, thin gaps
            case Clouds.STRATOCUMULUS -> new Look((u, v) -> 0.5 * puffs(u, v * 1.3, 4, 0.3) + 0.5 * billow(u, v, 6),
                    new double[] {0.6, 0.47, 0.25}, 0.08, 0.38);
            // a grey sheet, barely shaded
            case Clouds.STRATUS -> new Look((u, v) -> 0.8 * warped(u, v, 3, 0.2) + 0.2 * fbm(u, v, 12),
                    new double[] {0.58, 0.42, 0.1}, 0.22, 0.18);
            // dense and dark with ragged scud
            case Clouds.NIMBOSTRATUS -> new Look((u, v) -> 0.6 * warped(u, v, 3, 0.3) + 0.4 * billow(u, v, 10),
                    new double[] {0.55, 0.38, 0.06}, 0.18, 0.4);
            // a heavy base with mammatus-like lumps
            case Clouds.CUMULONIMBUS -> new Look((u, v) -> 0.5 * warped(u, v, 3, 0.3) + 0.5 * puffs(u, v, 10, 0.15),
                    new double[] {0.55, 0.38, 0.06}, 0.14, 0.45);
            // small cloudlets in rows: a mackerel sky
            case Clouds.ALTOCUMULUS -> new Look((u, v) -> 0.8 * puffs(u, v * 1.6, 14, 0.1) + 0.2 * fbm(u, v, 4),
                    new double[] {0.66, 0.56, 0.4}, 0.05, 0.3);
            // a greyish veil with faint striations
            case Clouds.ALTOSTRATUS -> new Look((u, v) -> 0.75 * warped(u, v, 2, 0.25)
                    + 0.25 * fbmXY(u + 0.1 * fbm(u, v, 3), v, 2, 20),
                    new double[] {0.58, 0.42, 0.12}, 0.22, 0.22);
            case Clouds.CIRRUS -> new Look((u, v) -> {
                // fibres along u, hooked and broken by a warp, in tufts
                double warp = 0.12 * fbm(u, v, 3);
                double fibres = fbmXY(u + warp, v + 0.05 * fbm(u, v, 5), 4, 18);
                return fibres * (0.55 + 0.45 * fbm(u, v, 3));
            }, new double[] {0.52, 0.45, 0.36}, 0.1, 0.05);
            // a milky veil, faintly fibrous, uneven
            case Clouds.CIRROSTRATUS -> new Look((u, v) -> 0.6 * warped(u, v, 2, 0.3)
                    + 0.4 * fbmXY(u + 0.15 * fbm(u, v, 2), v, 3, 14),
                    new double[] {0.6, 0.48, 0.3}, 0.25, 0.05);
            default -> new Look((u, v) -> 0.85 * puffs(u, v, 30, 0.06) + 0.15 * fbm(u, v, 4),
                    new double[] {0.7, 0.6, 0.48}, 0.05, 0.1); // cirrocumulus
        };
    }

    /** [kind][density*2 + hard] images; [0][0] the tower, [0][1] the rain shaft. */
    private static NativeImage[][] makeImages() {
        NativeImage[][] out = new NativeImage[KINDS.length][];
        out[0] = new NativeImage[] {tower(), shaft()};
        for (int k = 1; k < KINDS.length; k++) {
            Look l = look(k);
            double[] f = new double[TEX * TEX];
            for (int y = 0; y < TEX; y++) {
                for (int x = 0; x < TEX; x++) {
                    f[y * TEX + x] = l.field.at((x + 0.5) / TEX, (y + 0.5) / TEX);
                }
            }
            NativeImage[] set = new NativeImage[LEVELS * 2];
            for (int lv = 0; lv < LEVELS; lv++) {
                set[lv * 2] = paint(f, l.thresholds[lv], l.soft, l.shade, false);
                set[lv * 2 + 1] = paint(f, l.thresholds[lv], l.soft, l.shade, true);
            }
            out[k] = set;
        }
        return out;
    }

    private static NativeImage paint(double[] f, double thr, double soft, double shade, boolean hardEdge) {
        NativeImage img = new NativeImage(TEX, TEX, false);
        for (int y = 0; y < TEX; y++) {
            for (int x = 0; x < TEX; x++) {
                double v = f[y * TEX + x];
                double a = hardEdge ? (v > thr + soft * 0.4 ? 1 : 0) : smooth((v - thr) / soft);
                // thick cores darker from below, thin edges bright: by the field alone, so the three densities of a
                // kind agree where they overlap
                double lum = 1 - shade * smooth((v - 0.3) / 0.55);
                int l = (int) Mth.clamp(lum * 255, 0, 255);
                int al = (int) Mth.clamp(a * 255, 0, 255);
                img.setPixelRGBA(x, y, al << 24 | l << 16 | l << 8 | l);
            }
        }
        return img;
    }

    /**
     * A towering cumulus seen from afar: a flat base, a heap of round turrets climbing to a cauliflower top, sunlit
     * above and shadowed below (built from overlapping discs, so it has no straight sides).
     */
    private static NativeImage tower() {
        int w = 192;
        int h = 192;
        NativeImage img = new NativeImage(w, h, false);
        java.util.Random r = new java.util.Random(7);
        // turrets: x, y, radius (in 0-1 of the image, y up)
        List<double[]> discs = new ArrayList<>();
        int count = 34;
        for (int k = 0; k < count; k++) {
            double y = Math.pow(r.nextDouble(), 0.8) * 0.72;
            double spread = 0.34 * (1 - 0.45 * y / 0.72);
            double x = 0.5 + (r.nextDouble() * 2 - 1) * spread;
            double rad = 0.07 + 0.09 * r.nextDouble() * (1 - 0.4 * y);
            discs.add(new double[] {x, Math.max(rad * 0.6, y), rad});
        }
        for (int py = 0; py < h; py++) {
            for (int px = 0; px < w; px++) {
                double x = (px + 0.5) / w;
                double y = 1 - (py + 0.5) / h;
                double a = 0;
                double lit = 0;
                for (double[] dd : discs) {
                    double q = Math.hypot(x - dd[0], y - dd[1]) / dd[2];
                    double in = smooth((1 - q) / 0.12);
                    if (in > a) {
                        a = in;
                        // lit from above: the top of each turret bright, its underside in its own shadow
                        lit = 0.55 + 0.45 * Math.clamp((y - dd[1]) / dd[2] + 0.3, 0, 1);
                    }
                }
                a *= smooth(y / 0.02); // the flat base
                a *= 0.85 + 0.15 * billow(x, y, 16);
                double lum = (0.5 + 0.35 * y + 0.15 * (billow(x, y, 9) - 0.5)) * lit;
                int l = (int) Mth.clamp(lum * 255, 0, 255);
                int al = (int) Mth.clamp(a * 255, 0, 255);
                img.setPixelRGBA(px, py, al << 24 | l << 16 | l << 8 | l);
            }
        }
        return img;
    }

    /** Rain falling from a cloud base: soft vertical streaks, thinning toward the edges and the ground. */
    private static NativeImage shaft() {
        int w = 64;
        int h = 128;
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w;
                double v = (y + 0.5) / h;
                double streak = fbmXY(u, v * 0.25, 16, 2);
                double edge = smooth((0.5 - Math.abs(u - 0.5)) / 0.35);
                double a = edge * (0.45 + 0.55 * streak) * (1 - 0.35 * v);
                int l = 200;
                int al = (int) Mth.clamp(a * 255, 0, 255);
                img.setPixelRGBA(x, y, al << 24 | l << 16 | l << 8 | l);
            }
        }
        return img;
    }

    // --- tiling noise ---

    /** Puffs: 1 at a feature point, falling off (Worley F1), tiling every {@code period} cells. */
    static double blobs(double u, double v, int period) {
        double x = u * period;
        double y = v * period;
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double best = 9;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int cx = xi + dx;
                int cy = yi + dy;
                int wx = Math.floorMod(cx, period);
                int wy = Math.floorMod(cy, period);
                double px = cx + hash(wx, wy, 11);
                double py = cy + hash(wx, wy, 12);
                double r = 0.55 + 0.45 * hash(wx, wy, 13);
                best = Math.min(best, Math.hypot(x - px, y - py) / r);
            }
        }
        return Math.clamp(1 - best * 0.75, 0, 1);
    }

    /** Heaps: Worley puffs on ground warped by noise (no circles), each puff a little different in size. */
    static double puffs(double u, double v, int period, double warp) {
        double wu = u + warp * (fbm(u, v, 3) - 0.5);
        double wv = v + warp * (fbm(u + 0.37, v + 0.71, 3) - 0.5);
        return 0.75 * blobs(wu, wv, period) + 0.25 * blobs(wu * 2 + 0.5, wv * 2 + 0.5, period * 2);
    }

    /** Billowing noise: folded fractal noise, rounded tops (cauliflower detail). */
    static double billow(double u, double v, int period) {
        double n = fbm(u, v, period);
        return 1 - Math.abs(n - 0.5) * 2;
    }

    /** Fractal noise on warped ground: shapes with no grid in them. */
    static double warped(double u, double v, int period, double warp) {
        double wu = u + warp * (fbm(u + 0.13, v, period) - 0.5);
        double wv = v + warp * (fbm(u, v + 0.29, period) - 0.5);
        return fbm(wu, wv, period);
    }

    /** Fractal value noise tiling every {@code period} cells at the base octave. */
    static double fbm(double u, double v, int period) {
        return fbmXY(u, v, period, period);
    }

    /** Fractal value noise with its own period across and down (streaks: few across, many down). */
    static double fbmXY(double u, double v, int px, int py) {
        double sum = 0;
        double amp = 0.5;
        double norm = 0;
        for (int o = 0; o < 4; o++) {
            int f = 1 << o;
            sum += amp * wrapNoise(u * px * f, v * py * f, px * f, py * f);
            norm += amp;
            amp *= 0.5;
        }
        return sum / norm;
    }

    private static double wrapNoise(double x, double y, int px, int py) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double tx = x - xi;
        double ty = y - yi;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        double a = hash(Math.floorMod(xi, px), Math.floorMod(yi, py), 7);
        double b = hash(Math.floorMod(xi + 1, px), Math.floorMod(yi, py), 7);
        double c = hash(Math.floorMod(xi, px), Math.floorMod(yi + 1, py), 7);
        double d = hash(Math.floorMod(xi + 1, px), Math.floorMod(yi + 1, py), 7);
        double top = a + (b - a) * tx;
        return top + (c + (d - c) * tx - top) * ty;
    }

    private static double hash(int x, int y, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ salt * 0x165667B19E3779F9L;
        h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 29)) * 0x94D049BB133111EBL;
        h ^= h >>> 32;
        return (h >>> 11) * 0x1.0p-53;
    }

    private static double smooth(double x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
