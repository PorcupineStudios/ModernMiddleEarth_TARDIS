package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.ringbearer.api.client.SkyMask;
import com.porcupinestudios.ringbearer.api.weather.Weathers;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.LotrPort;
import com.porcupinestudios.ringbearer.api.weather.WeatherNet;
import com.porcupinestudios.ringbearer.api.weather.LocalWeather;
import com.porcupinestudios.ringbearer.api.weather.Storm;
import com.porcupinestudios.ringbearer.api.weather.WeatherSettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Storms you can see coming (docs/plans/weather.md, slice 2): the storms within sight (weather/Weathers sends them
 * every five seconds, and they are carried on between) drawn in the sky where they really are. A low's cold front
 * is a line of towering cells, its warm front and middle a broad layered deck, a thunderstorm a tower with an anvil;
 * each from its real cloud base (~1.2 km) to its top (up to ~10 km), so far storms sit low on the horizon and rise as
 * they come, the earth's curve hiding the bases of the farthest; grey rain curtains hang under them, distance hazes
 * them toward the horizon's colour, and lightning flashes in them with the thunder arriving after its real delay
 * (distance / 343 m/s). Fake on purpose: billboards on the sky dome, textures made from noise at start.
 *
 * <p>Drawn in the sky stage ({@code client/MiddleEarthSky}), with vanilla's textured sky shader and no depth: shader
 * packs shade it as sky (as the aurora), and Distant Horizons' far terrain, drawn after the sky, hides storms behind
 * mountains as it should. Close storms fade out (the player is under them: the local rain takes over). Client config
 * {@code vfx.skyStorms}.
 */
public final class SkyStorms {
    private static final double EARTH = 6_371_000;
    private static final float DOME = 100;
    private static ResourceLocation towerTex;
    private static ResourceLocation deckTex;
    private static ResourceLocation rainTex;
    /** Hard-edged copies for shader packs, which dither soft edges into stripes. */
    private static ResourceLocation towerHard;
    private static ResourceLocation deckHard;
    private static ResourceLocation rainHard;
    private static final Map<Integer, Seen> SEEN = new HashMap<>();
    private static final List<Pending> THUNDER = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static final boolean DEV = System.getProperty("lotr_port.devscript") != null;

    /**
     * A storm as last heard. Its drift (blocks a second of real time) is worked out from the reports' arrival times,
     * not game time: the client's game time is pulled back to the server's every second, and a lagging server moves
     * its storms less in a second, so game-time drift jumped the storms back on every correction (rubberbanding). A
     * report that disagrees with where the storm was drawn eases in over {@link #EASE} seconds instead of snapping.
     */
    private static final class Seen {
        Storm storm;
        long heardNanos;
        double vx;
        double vz;
        boolean drifting;
        /** Where it was drawn minus where the report put it, when the report came; fades out over EASE. */
        double ox;
        double oz;
        float flash;
        float flashX;
        float flashZ;

        double seconds(long nanos) {
            return (nanos - heardNanos) / 1e9;
        }

        /** How far it is drawn from the reported place at {@code nanos}: its drift plus what is left of the ease. */
        double dx(long nanos) {
            double t = seconds(nanos);
            return vx * t + ox * Math.max(0, 1 - t / EASE);
        }

        double dz(long nanos) {
            double t = seconds(nanos);
            return vz * t + oz * Math.max(0, 1 - t / EASE);
        }
    }

    /** Seconds over which a report's correction is eased in. */
    private static final double EASE = 3;

    private record Pending(long at, double x, double z, float volume) {}

    /** One cloud of a storm, in blocks and metres. */
    private record Cell(double x, double z, double half, double base, double top, float rain, boolean tower,
            boolean thunder) {}

    private SkyStorms() {}

    public static void receive(WeatherNet.Storms storms) {
        long nanos = System.nanoTime();
        Map<Integer, Seen> next = new HashMap<>();
        for (WeatherNet.StormView v : storms.storms()) {
            Seen s = SEEN.get(v.id());
            if (s == null) {
                s = new Seen();
            } else {
                double t = s.seconds(nanos);
                // where it is drawn now, kept: the gap to the report fades out instead of jumping
                double shownX = s.storm.x + s.dx(nanos);
                double shownZ = s.storm.z + s.dz(nanos);
                if (t > 0.5) {
                    double vx = (v.x() - s.storm.x) / t;
                    double vz = (v.z() - s.storm.z) / t;
                    // averaged with the last, as the weather's steps land unevenly between reports
                    s.vx = s.drifting ? 0.5 * (s.vx + vx) : vx;
                    s.vz = s.drifting ? 0.5 * (s.vz + vz) : vz;
                    s.drifting = true;
                }
                s.ox = shownX - v.x();
                s.oz = shownZ - v.z();
            }
            s.storm = v.storm();
            s.heardNanos = nanos;
            next.put(v.id(), s);
        }
        SEEN.clear();
        SEEN.putAll(next);
    }

    /** Whether a storm in sight has its middle within {@code blocks} of a place (its towers are drawn here). */
    static boolean stormNear(double x, double z, double blocks) {
        for (Seen s : SEEN.values()) {
            if (s.storm.kind == Storm.THUNDERSTORM && Math.hypot(s.storm.x - x, s.storm.z - z) < blocks) {
                return true;
            }
        }
        return false;
    }

    /**
     * How much rain falls toward a direction (horizontal unit {@code dx, dz}) from {@code x, z}: the raining clouds of
     * the storms in sight, within {@code maxKm} and about 35 degrees of it, 0-1 (for {@link Rainbow}).
     */
    static float rainToward(double x, double z, double dx, double dz, double maxKm) {
        double perBlock = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings().metresPerBlock;
        float best = 0;
        for (Seen s : SEEN.values()) {
            for (Cell c : cells(s.storm)) {
                double ox = c.x() - x;
                double oz = c.z() - z;
                double km = Math.hypot(ox, oz) * perBlock / 1000;
                if (km < 2 || km > maxKm || c.rain() < 0.15f) {
                    continue;
                }
                double cos = (ox * dx + oz * dz) / (Math.hypot(ox, oz) + 1e-9);
                float aim = (float) Math.clamp((cos - 0.82) / 0.12, 0, 1); // ~35 degrees off fades to nothing
                best = Math.max(best, Math.min(1, c.rain() * 1.5f) * aim);
            }
        }
        return best;
    }

    /** The clouds of one storm: fronts and middle of a low, the tower of a thunderstorm. */
    private static List<Cell> cells(Storm st) {
        List<Cell> out = new ArrayList<>();
        if (st.kind == Storm.THUNDERSTORM) {
            float k = (float) st.strength();
            if (k > 0.05f) {
                out.add(new Cell(st.x, st.z, 0.45 * st.radius, 1100, 3000 + 8500 * k, k, true, k > 0.35f));
            }
            return out;
        }
        float k = (float) Math.min(1, st.depth / 25);
        for (double[] p : st.frontPoints(true, 8)) {
            float fade = (float) (p[2] < 1.15 ? 1 : Math.max(0, (1.4 - p[2]) / 0.25));
            out.add(new Cell(p[0], p[1], 0.11 * st.radius, 1200, 4000 + 6000 * k, k * fade, true, st.depth >= 15));
        }
        for (double[] p : st.frontPoints(false, 5)) {
            out.add(new Cell(p[0], p[1], 0.22 * st.radius, 2000, 4000 + 1500 * k, 0.6f * k, false, false));
        }
        // the comma head: a deck over and north-west of the middle
        double nx = st.x + (-st.mx * 0.25 + st.mz * 0.25) * st.radius;
        double nz = st.z + (-st.mz * 0.25 - st.mx * 0.25) * st.radius;
        out.add(new Cell(nx, nz, 0.4 * st.radius, 1500, 5000 + 2000 * k, 0.7f * k, false, false));
        return out;
    }

    public static void render(ClientLevel level, Matrix4f sky, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        boolean cellsOn = LotrClientConfig.VFX_SKY_STORMS.get();
        long frameNanos = System.nanoTime();
        WeatherSettings s = com.porcupinestudios.lotrport.weather.MiddleEarthWeather.settings();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        long now = level.getGameTime();
        double eyeAlt = Math.max(0, eye.y - level.getSeaLevel()) * s.verticalScale;
        float day = Emitters.daylight(level);
        float[] fog = RenderSystem.getShaderFogColor();
        float rainHere = level.getRainLevel(partialTick);
        textures();
        lastView = new Matrix4f(sky);
        lastProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        Rainbow.render(level, sky, partialTick);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull(); // billboards seen from either side
        RenderSystem.setShaderColor(1, 1, 1, 1);
        List<float[]> towers = new ArrayList<>();
        List<float[]> decks = new ArrayList<>();
        List<float[]> curtains = new ArrayList<>();
        for (Seen seen : cellsOn ? SEEN.values() : List.<Seen>of()) {
            double sx = seen.dx(frameNanos);
            double sz = seen.dz(frameNanos);
            if (seen.flash > 0) {
                seen.flash = Math.max(0, seen.flash - 0.12f);
            }
            for (Cell c : cells(seen.storm)) {
                double dxb = c.x + sx - eye.x;
                double dzb = c.z + sz - eye.z;
                double db = Math.hypot(dxb, dzb);
                double d = db * s.metresPerBlock;
                double halfM = c.half * s.metresPerBlock;
                // under it: the local weather takes over; far off: hazed out
                float near = (float) Mth.clamp((d - 1.2 * halfM) / (1.5 * halfM), 0, 1);
                float haze = (float) Math.exp(-d / (s.sightKm * 1000 * 0.6));
                float a = near * haze * (1 - 0.7f * rainHere);
                if (a < 0.02f || d > s.sightKm * 1000) {
                    continue;
                }
                double drop = d * d / (2 * EARTH); // the earth's curve
                double base = Math.atan2(c.base - eyeAlt - drop, d);
                double top = Math.atan2(c.top - eyeAlt - drop, d);
                double ground = Math.atan2(-eyeAlt - drop, d);
                double half = Math.atan2(halfM, d);
                if (top <= ground) {
                    continue;
                }
                float hx = (float) (dxb / db);
                float hz = (float) (dzb / db);
                float w = (float) (DOME * Math.tan(Math.min(1.2, half)));
                float y0 = (float) (DOME * Math.tan(Math.clamp(base, -1.2, 1.3)));
                float y1 = (float) (DOME * Math.tan(Math.clamp(top, -1.2, 1.3)));
                float yg = (float) (DOME * Math.tan(Math.clamp(ground, -1.2, 1.3)));
                // lit by the day, darker below; hazed toward the horizon's colour with distance
                float flash = seen.flash > 0 && Math.abs(c.x - seen.flashX) + Math.abs(c.z - seen.flashZ) < 1 ? seen.flash : 0;
                // a storm is a dark mass, its towers' tops catching the light (the texture's own shading)
                float lit = (c.tower ? 0.06f + 0.5f * day : 0.05f + 0.42f * day) + flash;
                float far = (1 - haze) * 0.6f;
                float r = Mth.lerp(far, lit, fog[0]);
                float g = Mth.lerp(far, lit, fog[1]);
                float b = Mth.lerp(far, lit * 1.03f, fog[2]);
                float[] quad = { hx, hz, w, y0, y1, r, g, b, a, (float) ((c.x + c.z) * 0.0007) };
                // the cloud sky draws the decks when it is on, and the towers too when its shader does
                if (c.tower ? !CloudSky.shaderDrawn() : !CloudSky.active()) {
                    (c.tower ? towers : decks).add(quad);
                }
                if (c.rain > 0.05f && !CloudSky.shaderDrawn()) {
                    float dark = Mth.lerp(far, 0.6f * lit, fog[0]);
                    curtains.add(new float[] { hx, hz, w * 0.75f, yg, y0, dark, dark, Mth.lerp(far, 0.68f * lit, fog[2]),
                            a * Math.min(0.75f, c.rain), (float) (now * 0.002 + (c.x - c.z) * 0.0011) });
                }
                if (c.thunder && RANDOM.nextFloat() < 0.004f * c.rain && seen.flash <= 0) {
                    seen.flash = 1.2f;
                    seen.flashX = (float) c.x;
                    seen.flashZ = (float) c.z;
                    bolt(hx, hz, Math.max(y0, yg + 2), yg, d);
                    if (d < 30000) { // heard within ~30 km, after the sound has come
                        long delay = (long) (d / 343 * 20);
                        THUNDER.add(new Pending(now + delay, eye.x + hx * 16, eye.z + hz * 16,
                                (float) Mth.clamp(6000 / d, 0.08, 1)));
                    }
                }
            }
        }
        if (DEV && now % 200 == 0) {
            LotrPort.LOG.info("[weather] sky: {} storms in sight, {} towers, {} decks, {} curtains", SEEN.size(),
                    towers.size(), decks.size(), curtains.size());
        }
        boolean pack = com.porcupinestudios.ringbearer.api.client.IrisCompat.shaderPackInUse();
        if (pack) { // packs square a mod's sky colour (Complementary's "custom sky"): give the root
            for (List<float[]> l : List.of(curtains, decks, towers)) {
                for (float[] q : l) {
                    q[5] = (float) Math.sqrt(q[5]);
                    q[6] = (float) Math.sqrt(q[6]);
                    q[7] = (float) Math.sqrt(q[7]);
                }
            }
        }
        draw(sky, curtains, pack ? rainHard : rainTex, true);
        draw(sky, decks, pack ? deckHard : deckTex, false);
        draw(sky, towers, pack ? towerHard : towerTex, false);
        if (LotrClientConfig.VFX_STORM_STYLE.get()) {
            styleLayers(level, sky, eye, now, day, fog, pack);
        }
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        thunder(level, now, eye);
    }

    // --- the storm overhead (client/vfx/StormStyle's data): rain veils, the low ceiling, bolts ---

    /** A bolt on the sky dome: bearing, top and bottom (dome units), distance (m), shape seed, frames left. */
    private static final class Bolt {
        float hx;
        float hz;
        float top;
        float bottom;
        double metres;
        long seed;
        /** When it ends (System.nanoTime) and how long it lasts (s). */
        long ends;
        float seconds;
        /** Its strokes, {lateral 0, height 0, lateral 1, height 1, width} in dome units, made once from the seed. */
        List<float[]> segments;
    }

    /** The camera's matrices in the sky pass, for drawing bolts over a shader pack's frame. */
    private static Matrix4f lastView = new Matrix4f();
    private static Matrix4f lastProj = new Matrix4f();

    private static final List<Bolt> BOLTS = new ArrayList<>();
    private static ResourceLocation ceilingTex;
    private static ResourceLocation whiteTex;
    private static double ceilingU;
    private static double ceilingV;
    private static long lastNanos;

    /** A strike {@code km} away in the direction the camera faces (dev scripts' {@code bolt}: shots of the drawing). */
    public static void strikeAhead(double km) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        double yaw = Math.toRadians(mc.player.getYRot());
        float hx = (float) -Math.sin(yaw);
        float hz = (float) Math.cos(yaw);
        double d = km * 1000;
        bolt(hx, hz, (float) (DOME * Math.tan(Math.atan2(1000, d))), (float) (DOME * Math.tan(Math.atan2(-30, d))), d);
    }

    private static void bolt(float hx, float hz, float top, float bottom, double metres) {
        Bolt b = new Bolt();
        b.hx = hx;
        b.hz = hz;
        b.top = top;
        b.bottom = bottom;
        b.metres = metres;
        b.seed = RANDOM.nextLong();
        // half a second or so (a strike's few return strokes); dev script runs keep it longer, for the shots
        b.seconds = (0.35f + 0.3f * RANDOM.nextFloat()) * (DEV ? 12 : 1);
        b.ends = System.nanoTime() + (long) (b.seconds * 1e9);
        BOLTS.add(b);
        StormStyle.flash((float) Mth.clamp(5000 / metres, 0.15, 1));
    }

    private static void styleLayers(ClientLevel level, Matrix4f sky, Vec3 eye, long now, float day, float[] fog,
            boolean pack) {
        long nanos = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(0.1f, (nanos - lastNanos) / 1e9f);
        lastNanos = nanos;
        float rain = com.porcupinestudios.ringbearer.api.client.ClientWeather.rain();
        float thunder = com.porcupinestudios.ringbearer.api.client.ClientWeather.thunder();
        float cloud = com.porcupinestudios.ringbearer.api.client.ClientWeather.cloud();
        float flash = StormStyle.flash();
        // rain veils ringing the horizon while it rains here
        if (rain > 0.08f) {
            int count = (int) StormStyle.num("veils", "count", 14);
            float[] km = StormStyle.pair("veils", "km", 5, 12);
            List<float[]> veils = new ArrayList<>();
            for (int k = 0; k < count; k++) {
                double ang = (k + 0.37 * Math.sin(k * 12.9898)) / count * Math.PI * 2;
                double dist = (km[0] + (km[1] - km[0]) * (0.5 + 0.5 * Math.sin(k * 78.233))) * 1000;
                float hx = (float) Math.cos(ang);
                float hz = (float) Math.sin(ang);
                float w = (float) (DOME * Math.tan(Math.atan2(1800, dist)));
                float y0 = (float) (DOME * Math.tan(Math.atan2(1100, dist)));
                float yg = (float) (DOME * Math.tan(Math.atan2(-40, dist)));
                float lit = 0.12f + 0.5f * day + flash * 0.6f;
                float a = rain * StormStyle.num("veils", "alpha", 0.55f) * (0.6f + 0.4f * (float) Math.sin(now * 0.01 + k));
                veils.add(new float[] { hx, hz, w, yg, y0, lit * 0.8f, lit * 0.85f, lit * 0.95f, a,
                        (float) (now * 0.003 + k * 0.37) });
            }
            root(veils, pack);
            draw(sky, veils, pack ? rainHard : rainTex, true);
        }
        // the low ceiling: a dark deck overhead, drifting with the wind, fading into the horizon
        float overcast = Math.max(rain, smooth((cloud - 0.45f) / 0.4f));
        float ca = CloudSky.active() ? 0 : overcast * StormStyle.num("ceiling", "alpha", 0.92f);
        if (ca > 0.02f) {
            float[] wind = com.porcupinestudios.ringbearer.api.client.ClientWeather.wind();
            if (wind != null) {
                double repeats = StormStyle.num("ceiling", "repeats", 8);
                ceilingU += wind[0] * dt * repeats * 0.0012; // drifting with the wind
                ceilingV += wind[1] * dt * repeats * 0.0012;
                ceilingU -= Math.floor(ceilingU);
                ceilingV -= Math.floor(ceilingV);
            }
            float[] col = StormStyle.rgba(GsonHelperLite.array(StormStyle.data(), "ceiling", "color"), 0.22f, 0.25f, 0.31f, 1);
            float light = 0.25f + 0.75f * day;
            float r = Math.min(1, col[0] * light * 1.6f + flash * 0.55f);
            float g = Math.min(1, col[1] * light * 1.6f + flash * 0.6f);
            float b = Math.min(1, col[2] * light * 1.6f + flash * 0.7f);
            if (pack) {
                r = (float) Math.sqrt(r);
                g = (float) Math.sqrt(g);
                b = (float) Math.sqrt(b);
            }
            ceiling(sky, eye, StormStyle.num("ceiling", "height", 18), StormStyle.num("ceiling", "radius", 220),
                    StormStyle.num("ceiling", "repeats", 8), StormStyle.num("ceiling", "world_height", 160), r, g, b,
                    ca);
        }
        // bolts nearby while it thunders here
        float perMinute = StormStyle.num("bolts", "per_minute", 7);
        if (thunder > 0.25f && RANDOM.nextFloat() < perMinute / 60f * dt * thunder) {
            float[] km = StormStyle.pair("bolts", "near_km", 1.5f, 6);
            double dist = (km[0] + RANDOM.nextFloat() * (km[1] - km[0])) * 1000;
            double ang = RANDOM.nextDouble() * Math.PI * 2;
            float hx = (float) Math.cos(ang);
            float hz = (float) Math.sin(ang);
            float top = (float) (DOME * Math.tan(Math.atan2(1000, dist)));
            float bottom = (float) (DOME * Math.tan(Math.atan2(-30, dist)));
            bolt(hx, hz, top, bottom, dist);
            THUNDER.add(new Pending(now + (long) (dist / 343 * 20), eye.x + hx * 16, eye.z + hz * 16,
                    (float) Mth.clamp(6000 / dist, 0.3, 1)));
        }
        drawBolts(sky);
    }

    /** Packs square a mod's sky colour: give them the root. */
    private static void root(List<float[]> quads, boolean pack) {
        if (!pack) {
            return;
        }
        for (float[] q : quads) {
            q[5] = (float) Math.sqrt(q[5]);
            q[6] = (float) Math.sqrt(q[6]);
            q[7] = (float) Math.sqrt(q[7]);
        }
    }

    /**
     * A grid of quads at {@code height} over the camera, out to {@code radius}, alpha fading toward the edge. It is
     * drawn on the sky dome (each corner pushed out to {@link #DOME} along its direction), so it shows no parallax a
     * near layer would (view bobbing shook it against the shader pack's clouds), and its texture is fixed to the
     * world as a deck {@code worldHeight} blocks up would be: walking passes under it rather than carrying it along.
     */
    private static void ceiling(Matrix4f m, Vec3 eye, float height, float radius, float tile, float worldHeight,
            float r, float g, float b, float a) {
        RenderSystem.setShaderTexture(0, ceilingTex);
        // texture units per block walked: the layer's units per block (height / worldHeight) over its tile size
        double perBlock = height / Math.max(1, worldHeight) / (2 * radius) * tile;
        float u0 = (float) (Math.floorMod((long) Math.floor(eye.x * perBlock * 4096), 4096L) / 4096.0 + ceilingU);
        float v0 = (float) (Math.floorMod((long) Math.floor(eye.z * perBlock * 4096), 4096L) / 4096.0 + ceilingV);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int n = 24;
        float step = 2 * radius / n;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                float x0 = -radius + i * step;
                float z0 = -radius + j * step;
                float[][] corners = { { x0, z0 }, { x0 + step, z0 }, { x0 + step, z0 + step }, { x0, z0 + step } };
                for (float[] c : corners) {
                    float d = (float) Math.hypot(c[0], c[1]) / radius;
                    float fade = Math.max(0, 1 - d * d);
                    // the deck bows down toward the horizon, as a low layer seen in perspective does
                    float y = height - height * 0.6f * d * d;
                    float k = DOME / (float) Math.sqrt(c[0] * c[0] + y * y + c[1] * c[1]);
                    buf.addVertex(m, c[0] * k, y * k, c[1] * k)
                            .setUv(c[0] / (2 * radius) * tile + u0, c[1] / (2 * radius) * tile + v0)
                            .setColor(r, g, b, a * fade);
                }
            }
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** Each bolt as jagged strokes from the cloud base to the ground with branches; a glow, then the core. */
    private static void drawBolts(Matrix4f m) {
        if (BOLTS.isEmpty()) {
            return;
        }
        for (Bolt bolt : BOLTS) {
            if (bolt.segments == null) {
                bolt.segments = new ArrayList<>();
                float width = (float) Mth.clamp(0.12 * 4000 / bolt.metres, 0.05, 0.35);
                stroke(bolt.segments, new Random(bolt.seed), 0, bolt.top, bolt.bottom, width * 0.5f, 30, 3);
            }
        }
        // under a shader pack the pack's fog would hide them: drawn over its frame instead (overlay)
        if (!com.porcupinestudios.ringbearer.api.client.IrisCompat.shaderPackInUse()) {
            RenderSystem.setShaderTexture(0, whiteTex);
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                    DefaultVertexFormat.POSITION_TEX_COLOR);
            for (Bolt bolt : BOLTS) {
                if (!on(bolt)) {
                    continue;
                }
                float rx = -bolt.hz;
                float rz = bolt.hx;
                for (float[] sg : bolt.segments) {
                    for (int pass = 0; pass < 2; pass++) { // a soft blue glow, then the white core
                        float w = pass == 0 ? sg[4] * 3.5f : sg[4];
                        quadSegment(buf, m, bolt, rx, rz, sg[0], sg[1], sg[2], sg[3], w, pass == 0 ? 0.55f : 1,
                                pass == 0 ? 0.65f : 1, 1, pass == 0 ? 0.35f : 1);
                    }
                }
            }
            MeshData mesh = buf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
            RenderSystem.defaultBlendFunc();
            BOLTS.removeIf(b -> System.nanoTime() > b.ends);
        }
    }

    /** Lit now: solid at first, then flickering out (the return strokes). */
    private static boolean on(Bolt bolt) {
        float left = (bolt.ends - System.nanoTime()) / 1e9f / bolt.seconds;
        return left > 0 && (left > 0.45f || ((int) (left * 14)) % 2 == 0);
    }

    /**
     * The bolts over a shader pack's finished frame (client/ColorGrade's layer over packs): each stroke projected with
     * the camera of the sky pass and drawn full-bright in screen space, so the pack's fog doesn't swallow them.
     */
    public static void overlay(net.minecraft.client.gui.GuiGraphics g) {
        Rainbow.overlay(g, new Matrix4f(lastProj).mul(lastView));
        if (BOLTS.isEmpty()) {
            return;
        }
        Matrix4f pv = new Matrix4f(lastProj).mul(lastView);
        int gw = g.guiWidth();
        int gh = g.guiHeight();
        // only where the sky shows (SkyMask): GUI pixels to clip space at the far plane; else flat over the frame
        boolean masked = SkyMask.begin();
        Matrix4f gm = masked ? new Matrix4f().translate(-1, 1, SkyMask.FAR).scale(2f / gw, -2f / gh, 1)
                : g.pose().last().pose();
        if (!masked) {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            RenderSystem.disableCull(); // strokes wind either way
            RenderSystem.disableDepthTest();
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        org.joml.Vector4f v = new org.joml.Vector4f();
        for (Bolt bolt : BOLTS) {
            if (bolt.segments == null || !on(bolt)) {
                continue;
            }
            float rx = -bolt.hz;
            float rz = bolt.hx;
            for (float[] sg : bolt.segments) {
                float[] a = screen(pv, v, bolt, rx, rz, sg[0], sg[1], gw, gh);
                float[] b = screen(pv, v, bolt, rx, rz, sg[2], sg[3], gw, gh);
                float[] edge = screen(pv, v, bolt, rx, rz, sg[0] + sg[4], sg[1], gw, gh);
                if (a == null || b == null || edge == null) {
                    continue;
                }
                float px = Math.clamp((float) Math.hypot(edge[0] - a[0], edge[1] - a[1]) * 0.35f, 0.6f, 2.2f);
                line(buf, gm, a, b, px * 6, 0.45f, 0.55f, 1, 0.12f); // the glow
                line(buf, gm, a, b, px * 2.2f, 0.7f, 0.8f, 1, 0.45f);
                line(buf, gm, a, b, px, 1, 1, 1, 1); // the core
            }
        }
        MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        if (masked) {
            SkyMask.end();
        } else {
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
        }
        BOLTS.removeIf(b -> System.nanoTime() > b.ends);
    }

    private static float[] screen(Matrix4f pv, org.joml.Vector4f v, Bolt bolt, float rx, float rz, float lat, float y,
            int gw, int gh) {
        v.set(bolt.hx * DOME + rx * lat, y, bolt.hz * DOME + rz * lat, 1).mul(pv);
        if (v.w <= 0.001f) {
            return null;
        }
        return new float[] { (v.x / v.w * 0.5f + 0.5f) * gw, (1 - (v.y / v.w * 0.5f + 0.5f)) * gh };
    }

    private static void line(BufferBuilder buf, Matrix4f m, float[] a, float[] b, float w, float r, float g, float bl,
            float al) {
        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-3f) {
            return;
        }
        float nx = -dy / len * w / 2;
        float ny = dx / len * w / 2;
        buf.addVertex(m, a[0] - nx, a[1] - ny, 0).setColor(r, g, bl, al);
        buf.addVertex(m, b[0] - nx, b[1] - ny, 0).setColor(r, g, bl, al);
        buf.addVertex(m, b[0] + nx, b[1] + ny, 0).setColor(r, g, bl, al);
        buf.addVertex(m, a[0] + nx, a[1] + ny, 0).setColor(r, g, bl, al);
    }

    /** A jagged stroke from {@code top} to {@code bottom} with branches, into {@code out}. */
    private static void stroke(List<float[]> out, Random r, float x, float top, float bottom, float width, int segments,
            int branches) {
        float px = x;
        float py = top;
        float span = top - bottom;
        for (int k = 1; k <= segments; k++) {
            float y = top - span * k / segments;
            // sharp zig-zags: each step kinks sideways, now and then hard
            float kink = (r.nextFloat() - 0.5f) * span / segments * (r.nextFloat() < 0.25f ? 5f : 2.2f);
            float nx = px + kink;
            out.add(new float[] { px, py, nx, y, width });
            if (branches > 0 && k > 1 && k < segments - 3 && r.nextFloat() < 0.28f) {
                stroke(out, new Random(r.nextLong()), nx, y, y - span * (0.12f + 0.3f * r.nextFloat()), width * 0.55f, 7,
                        branches - 1);
            }
            px = nx;
            py = y;
        }
    }

    private static void quadSegment(BufferBuilder buf, Matrix4f m, Bolt bolt, float rx, float rz, float x0, float y0,
            float x1, float y1, float w, float cr, float cg, float cb, float a) {
        float cx = bolt.hx * DOME;
        float cz = bolt.hz * DOME;
        float h = w / 2;
        buf.addVertex(m, cx + rx * (x0 - h), y0, cz + rz * (x0 - h)).setUv(0, 0).setColor(cr, cg, cb, a);
        buf.addVertex(m, cx + rx * (x0 + h), y0, cz + rz * (x0 + h)).setUv(1, 0).setColor(cr, cg, cb, a);
        buf.addVertex(m, cx + rx * (x1 + h), y1, cz + rz * (x1 + h)).setUv(1, 1).setColor(cr, cg, cb, a);
        buf.addVertex(m, cx + rx * (x1 - h), y1, cz + rz * (x1 - h)).setUv(0, 1).setColor(cr, cg, cb, a);
    }

    private static float smooth(float x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** Reads a nested array from the style data without throwing. */
    private static final class GsonHelperLite {
        static com.google.gson.JsonArray array(com.google.gson.JsonObject o, String group, String key) {
            if (!o.has(group) || !o.get(group).isJsonObject()) {
                return null;
            }
            var g = o.getAsJsonObject(group);
            return g.has(key) && g.get(key).isJsonArray() ? g.getAsJsonArray(key) : null;
        }
    }

    private static void thunder(ClientLevel level, long now, Vec3 eye) {
        THUNDER.removeIf(p -> {
            if (now < p.at) {
                return false;
            }
            level.playLocalSound(p.x, eye.y, p.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, p.volume * 3,
                    0.55f + RANDOM.nextFloat() * 0.25f, false);
            return true;
        });
    }

    /** Billboards {hx, hz, half width, y bottom, y top, r, g, b, a, u offset} on the sky dome. */
    private static void draw(Matrix4f m, List<float[]> quads, ResourceLocation tex, boolean scroll) {
        if (quads.isEmpty()) {
            return;
        }
        RenderSystem.setShaderTexture(0, tex);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (float[] q : quads) {
            float cx = q[0] * DOME;
            float cz = q[1] * DOME;
            float rx = -q[1] * q[2];
            float rz = q[0] * q[2];
            float u0 = scroll ? 0 : 0;
            float vs = scroll ? q[9] : 0;
            b.addVertex(m, cx - rx, q[4], cz - rz).setUv(u0, vs).setColor(q[5], q[6], q[7], q[8]);
            b.addVertex(m, cx + rx, q[4], cz + rz).setUv(1, vs).setColor(q[5], q[6], q[7], q[8]);
            b.addVertex(m, cx + rx, q[3], cz + rz).setUv(1, vs + 1).setColor(q[5], q[6], q[7], q[8]);
            b.addVertex(m, cx - rx, q[3], cz - rz).setUv(u0, vs + 1).setColor(q[5], q[6], q[7], q[8]);
        }
        MeshData mesh = b.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    // --- textures, made once from noise ---

    private static void textures() {
        if (towerTex != null) {
            return;
        }
        ceilingTex = make("storm_ceiling", 256, 256, (u, v) -> {
            // a low storm deck seen from below: dark bellies, lighter breaks, seamless (wraps every 4 cells)
            double x = (u + 1) / 2 * 4;
            double y = v * 4;
            double n = 0.55 * wrapNoise(x, y, 4) + 0.3 * wrapNoise(x * 2, y * 2, 8) + 0.15 * wrapNoise(x * 4, y * 4, 16);
            double a = 0.35 + 0.65 * smoothD((n - 0.25) / 0.5);
            double lum = 0.35 + 0.95 * Math.pow(1 - n, 1.5); // dark bellies, light breaks
            return new double[] { lum, a };
        });
        whiteTex = make("storm_white", 4, 4, (u, v) -> new double[] { 1, 1 });
        towerTex = make("storm_tower", 128, 128, TOWER);
        deckTex = make("storm_deck", 256, 64, DECK);
        rainTextures();
    }

    private static final Shape TOWER = (u, v) -> {
        // a cumulonimbus: a lumpy tower widening upward from a flat base, an anvil spreading downwind (+u) near
        // the top, a small overshooting dome over the updraught
        double lumps = 0.11 * (fbm(v * 9, u > 0 ? 3 : 7) - 0.5) + 0.05 * (fbm(v * 22 + 5, u * 3) - 0.5);
        double w = 0.36 + 0.14 * v + lumps;
        double anvil = smooth((v - 0.68) / 0.12);
        double shift = 0.22 * smooth((v - 0.66) / 0.2);
        double au = u - shift;
        double aw = Mth.lerp(anvil, w, 0.78 + 0.06 * (fbm(u * 5, v * 3) - 0.5));
        double inside = (v < 0.68 ? w - Math.abs(u) : aw - Math.abs(au)) / 0.06;
        double top = (0.9 - v) / 0.025 + 1.5 * (fbm(u * 6, 2) - 0.5);
        double dome = 0.16 - Math.hypot(u * 1.3, (v - 0.9) * 2.2);
        double a = Math.max(smooth(inside) * smooth(top), smooth(dome / 0.03)) * smooth((v - 0.03) / 0.03);
        // sunlit tops and the upper left, shadowed base
        double lum = 0.45 + 0.4 * v + 0.15 * (fbm(u * 8 + 4, v * 8) - 0.5) - 0.12 * u;
        return new double[] { lum, a };
    };

    private static final Shape DECK = (u, v) -> {
        // a layered deck: wide, ragged top, darker flat underside
        double n = fbm(u * 4, v * 2.5);
        double top = 0.75 + 0.25 * n;
        double a = smooth((top - v) / 0.12) * smooth((v - 0.05) / 0.08) * smooth((1 - Math.abs(u)) / 0.25);
        double lum = 0.6 + 0.35 * v * (0.6 + 0.4 * fbm(u * 9, v * 5 + 3));
        return new double[] { lum, a * (0.75 + 0.25 * n) };
    };

    private static void rainTextures() {
        Shape rain = (u, v) -> {
            // a rain shaft: a soft grey veil, faint streaks, thinning to the sides and toward the ground
            double streak = 0.75 + 0.25 * fbm(u * 14, v * 0.6);
            double a = streak * smooth((1 - Math.abs(u)) / 0.6) * (0.35 + 0.65 * v);
            return new double[] { 0.85, a * 0.85 };
        };
        rainTex = make("storm_rain", 64, 64, rain);
        rainHard = make("storm_rain", 64, 64, (u, v) -> {
            double[] p = rain.at(u, v);
            return new double[] { p[0], p[1] * 1.6 };
        }, true);
        towerHard = make("storm_tower", 128, 128, TOWER, true);
        deckHard = make("storm_deck", 256, 64, DECK, true);
    }

    private interface Shape {
        /** u -1..1 across, v 0 (bottom) .. 1 (top): {luminance, alpha}. */
        double[] at(double u, double v);
    }

    private static ResourceLocation make(String name, int w, int h, Shape shape) {
        return make(name, w, h, shape, false);
    }

    private static ResourceLocation make(String name, int w, int h, Shape shape, boolean hard) {
        NativeImage img = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double u = (x + 0.5) / w * 2 - 1;
                double v = 1 - (y + 0.5) / h;
                double[] p = shape.at(u, v);
                double alpha = hard ? smooth((p[1] - 0.3) / 0.25) * 0.95 : p[1];
                int l = (int) Mth.clamp(p[0] * 255, 0, 255);
                int a = (int) Mth.clamp(alpha * 255, 0, 255);
                img.setPixelRGBA(x, y, a << 24 | l << 16 | l << 8 | l);
            }
        }
        return Minecraft.getInstance().getTextureManager().register(LotrPort.MOD_ID + "_" + name + (hard ? "_hard" : ""),
                new DynamicTexture(img));
    }

    /** Value noise that repeats every {@code period} cells. */
    private static double wrapNoise(double x, double y, int period) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double tx = x - xi;
        double ty = y - yi;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        double a = cellHash(xi, yi, period) + (cellHash(xi + 1, yi, period) - cellHash(xi, yi, period)) * tx;
        double b = cellHash(xi, yi + 1, period) + (cellHash(xi + 1, yi + 1, period) - cellHash(xi, yi + 1, period)) * tx;
        return a + (b - a) * ty;
    }

    private static double cellHash(int x, int y, int period) {
        x = Math.floorMod(x, period);
        y = Math.floorMod(y, period);
        long h = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ period;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }

    private static double smoothD(double x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static double fbm(double x, double y) {
        return 0.55 * LocalWeather.noise(x, y) + 0.3 * LocalWeather.noise(x * 2.1 + 5, y * 2.1) + 0.15
                * LocalWeather.noise(x * 4.3, y * 4.3 + 9);
    }

    private static double smooth(double x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
