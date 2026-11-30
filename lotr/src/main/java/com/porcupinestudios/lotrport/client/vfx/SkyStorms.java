package com.porcupinestudios.lotrport.client.vfx;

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
import com.porcupinestudios.lotrport.net.WeatherNet;
import com.porcupinestudios.lotrport.weather.LocalWeather;
import com.porcupinestudios.lotrport.weather.Storm;
import com.porcupinestudios.lotrport.weather.WeatherSettings;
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

    /** A storm as last heard, with its drift (blocks a tick) worked out from the last two reports. */
    private static final class Seen {
        Storm storm;
        long heard;
        double vx;
        double vz;
        float flash;
        float flashX;
        float flashZ;
    }

    private record Pending(long at, double x, double z, float volume) {}

    /** One cloud of a storm, in blocks and metres. */
    private record Cell(double x, double z, double half, double base, double top, float rain, boolean tower,
            boolean thunder) {}

    private SkyStorms() {}

    public static void receive(WeatherNet.Storms storms) {
        ClientLevel level = Minecraft.getInstance().level;
        long now = level == null ? 0 : level.getGameTime();
        Map<Integer, Seen> next = new HashMap<>();
        for (WeatherNet.StormView v : storms.storms()) {
            Seen s = SEEN.get(v.id());
            if (s == null) {
                s = new Seen();
            } else if (now > s.heard) {
                s.vx = (v.x() - s.storm.x) / (now - s.heard);
                s.vz = (v.z() - s.storm.z) / (now - s.heard);
            }
            s.storm = v.storm();
            s.heard = now;
            next.put(v.id(), s);
        }
        SEEN.clear();
        SEEN.putAll(next);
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
        if (SEEN.isEmpty() || mc.player == null || !LotrClientConfig.VFX_SKY_STORMS.get()) {
            return;
        }
        WeatherSettings s = WeatherSettings.get();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        long now = level.getGameTime();
        double eyeAlt = Math.max(0, eye.y - level.getSeaLevel()) * s.verticalScale;
        float day = Emitters.daylight(level);
        float[] fog = RenderSystem.getShaderFogColor();
        float rainHere = level.getRainLevel(partialTick);
        textures();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull(); // billboards seen from either side
        RenderSystem.setShaderColor(1, 1, 1, 1);
        List<float[]> towers = new ArrayList<>();
        List<float[]> decks = new ArrayList<>();
        List<float[]> curtains = new ArrayList<>();
        for (Seen seen : SEEN.values()) {
            double age = now - seen.heard + partialTick;
            double sx = seen.vx * age;
            double sz = seen.vz * age;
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
                (c.tower ? towers : decks).add(quad);
                if (c.rain > 0.05f) {
                    float dark = Mth.lerp(far, 0.6f * lit, fog[0]);
                    curtains.add(new float[] { hx, hz, w * 0.75f, yg, y0, dark, dark, Mth.lerp(far, 0.68f * lit, fog[2]),
                            a * Math.min(0.75f, c.rain), (float) (now * 0.002 + (c.x - c.z) * 0.0011) });
                }
                if (c.thunder && RANDOM.nextFloat() < 0.004f * c.rain && seen.flash <= 0) {
                    seen.flash = 1.2f;
                    seen.flashX = (float) c.x;
                    seen.flashZ = (float) c.z;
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
        boolean pack = com.porcupinestudios.lotrport.compat.iris.IrisCompat.shaderPackInUse();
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
        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        thunder(level, now, eye);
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

    private static double fbm(double x, double y) {
        return 0.55 * LocalWeather.noise(x, y) + 0.3 * LocalWeather.noise(x * 2.1 + 5, y * 2.1) + 0.15
                * LocalWeather.noise(x * 4.3, y * 4.3 + 9);
    }

    private static double smooth(double x) {
        x = Math.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
