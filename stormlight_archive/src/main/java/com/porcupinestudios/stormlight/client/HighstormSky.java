package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.client.IrisCompat;
import com.porcupinestudios.ringbearer.api.client.SkyMask;
import com.porcupinestudios.stormlight.client.highstorm.HighstormLook;
import com.porcupinestudios.stormlight.client.highstorm.HighstormTextures;
import com.porcupinestudios.stormlight.world.Realms;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * A highstorm as the player sees it (the shared model's storm walls, sent with the local weather: ringbearer_api
 * {@code client/ClientWeather.wall}, {@code wallAhead}). Looks from {@code assets/stormlight_archive/highstorm/sky.json}
 * ({@code client/highstorm/HighstormLook}).
 *
 * <p>Coming: the stormwall, standing over the land to the east and closing at its speed: a dark foot of water and
 * debris, and behind it towering masses of cloud stacked higher and higher, painted with hard edges
 * ({@code HighstormTextures}). Its sheets are real heights at real distances, so it sits low on the horizon from afar
 * and fills half the sky when close. Lightning flickers blue inside the masses, lighting them from within, and bolts
 * strike under it; thunder comes after its real delay.
 *
 * <p>Drawn in the sky pass (ringbearer_api {@code client/SkyLayers}), with the textured sky shader and no depth: the
 * terrain, Distant Horizons' too, stands in front of it. Within the view distance the foot is drawn again in the
 * world, with depth, so land behind the wall is hidden by it; beyond, Distant Horizons draws the foot among its far
 * terrain ({@code compat/dh/DhHighstorm}). Under a shader pack the sheets and bolts are drawn over the finished frame
 * where the sky shows (ringbearer_api {@code client/SkyMask}): in the sky pass the pack lit them as the sun, tinted its
 * colour, and its fog swallowed the bolts. Here, in the storm: the fog closes to a few dozen blocks, dark slate,
 * flaring blue with the lightning. Roshar only.
 */
public final class HighstormSky {
    private static final float DOME = 100;
    private static final int COLUMNS = 64;
    private static final int ROWS = 10;
    private static final double SWEEP = 1.5; // radians each side of due east
    private static final Random RANDOM = new Random();

    // where the front is: heard each second, carried on between
    private static float lastRaw = -2;
    private static double heardFront = Double.NaN;
    /** When the last report came (System.nanoTime): the front is carried on in real time, since the client's game
     * time is pulled back to the server's every second and a lagging server moves the wall less in a second. */
    private static long heardAt;
    /** Blocks a second. */
    private static double rate;
    /** Where the front was drawn minus the report, when it came; eased out over a second instead of snapping. */
    private static double ease;

    // lightning
    private record Flash(double x, double z, double y, double radius, long at, float strength) {}

    private record Bolt(List<float[]> segments, long at) {}

    private record Thunder(long at, double x, double y, double z, float volume, float pitch) {}

    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final List<Bolt> BOLTS = new ArrayList<>();
    private static final List<Thunder> THUNDER = new ArrayList<>();
    private static float fogFlash;
    private static final Matrix4f PV = new Matrix4f();
    private static final Matrix4f SKY = new Matrix4f();
    private static final Matrix4f PROJ = new Matrix4f();
    private static final float[] FOG = { 0.5f, 0.5f, 0.55f };
    private static int pvFrame = -1;
    private static int frame;

    private HighstormSky() {}

    private static boolean inRoshar() {
        var level = Minecraft.getInstance().level;
        return level != null && Realms.isRoshar(level);
    }

    /** The world x of the front at the player's z, carried on from the last report; NaN when none is in sight. */
    public static double front(float partialTick) {
        var level = Minecraft.getInstance().level;
        if (level == null || Double.isNaN(heardFront)) {
            return Double.NaN;
        }
        double t = (System.nanoTime() - heardAt) / 1e9;
        return heardFront + rate * t + ease * Math.max(0, 1 - t);
    }

    /** Flicker of a flash or bolt by its age in ticks: a stroke, a dark gap, return strokes, a fading glow. */
    private static float flicker(double age) {
        if (age < 0) {
            return 0;
        }
        int a = (int) age;
        return switch (a) {
            case 0, 1 -> 1;
            case 2 -> 0.15f;
            case 3 -> 0.9f;
            case 4 -> 0.55f;
            case 5 -> 0.8f;
            case 6, 7 -> 0.3f;
            case 8, 9 -> 0.12f;
            default -> 0;
        };
    }

    // --- every tick: follow the front, throw lightning, play thunder ---

    static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || !inRoshar()) {
            heardFront = Double.NaN;
            lastRaw = -2;
            FLASHES.clear();
            BOLTS.clear();
            THUNDER.clear();
            fogFlash = 0;
            return;
        }
        long now = level.getGameTime();
        float raw = ClientWeather.wallAhead();
        if (raw <= 0) {
            heardFront = Double.NaN;
        } else if (raw != lastRaw) {
            double f = mc.player.getX() + raw;
            long nanos = System.nanoTime();
            double t = (nanos - heardAt) / 1e9;
            double shown = front(0);
            if (!Double.isNaN(heardFront) && t > 0.25 && Math.abs(f - shown) < 400) {
                rate = Mth.clamp((f - heardFront) / t, -80, 80);
                ease = shown - f;
            } else {
                if (Double.isNaN(heardFront)) {
                    rate = 0;
                }
                ease = 0;
            }
            heardFront = f;
            heardAt = nanos;
        }
        lastRaw = raw;
        HighstormLook look = HighstormLook.get();
        FLASHES.removeIf(f -> now - f.at > 12);
        BOLTS.removeIf(b -> now - b.at > 12);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double front = front(0);
        if (!Double.isNaN(front)) {
            double d = front - eye.x;
            float seen = (float) Mth.clamp((look.sight() - d) / (0.25 * look.sight()), 0, 1);
            if (d > 0 && RANDOM.nextFloat() < look.lightning().perSecond() / 20 * seen) {
                strike(level, look, eye, front, now);
            }
        }
        // in the storm: the fog flares with lightning, and the thunder is close
        float wall = ClientWeather.wall();
        fogFlash = Math.max(0, fogFlash - 0.18f);
        if (wall > 0.3f && RANDOM.nextFloat() < look.fog().flashesPerSecond() / 20 * wall) {
            fogFlash = 0.6f + 0.4f * RANDOM.nextFloat();
            THUNDER.add(new Thunder(now + 4 + RANDOM.nextInt(30), eye.x + RANDOM.nextGaussian() * 20, eye.y + 10,
                    eye.z + RANDOM.nextGaussian() * 20, 0.6f + 0.4f * wall, 0.7f + 0.3f * RANDOM.nextFloat()));
        }
        for (var it = THUNDER.iterator(); it.hasNext();) {
            Thunder t = it.next();
            if (now >= t.at) {
                level.playLocalSound(t.x, t.y, t.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, t.volume,
                        t.pitch, false);
                it.remove();
            }
        }
    }

    /** Dev scripts: a flash with a bolt in the wall now, in front of the camera. */
    static void devStrike() {
        Minecraft mc = Minecraft.getInstance();
        double front = front(0);
        if (mc.level == null || Double.isNaN(front)) {
            return;
        }
        HighstormLook look = HighstormLook.get();
        HighstormLook.Lightning l = look.lightning();
        HighstormLook always = new HighstormLook(look.sight(), look.layers(), look.night(), look.haze(), look.dimFrom(),
                look.dim(), new HighstormLook.Lightning(l.perSecond(), 1, 0, l.glow(), l.bolt(), l.glowRadius(),
                        l.thunderWithin()), look.fog(), look.dhFoot());
        strike(mc.level, always, mc.gameRenderer.getMainCamera().getPosition(), front, mc.level.getGameTime());
    }

    /** A flash somewhere along the wall, lighting a mass from within; often a bolt with it, and its thunder. */
    private static void strike(ClientLevel level, HighstormLook look, Vec3 eye, double front, long now) {
        List<HighstormLook.Layer> layers = look.layers();
        // the nearer masses more often: they fill more of the sky
        HighstormLook.Layer mass = null;
        for (int i = layers.size() - 1; i >= 0; i--) {
            HighstormLook.Layer l = layers.get(i);
            if (!l.foot() && (mass == null || RANDOM.nextFloat() < 0.45f)) {
                mass = l;
            }
        }
        if (mass == null) {
            return;
        }
        double sea = level.getSeaLevel();
        double d = front + mass.behind() - eye.x;
        double angle = (RANDOM.nextDouble() * 2 - 1) * 1.15;
        double z = eye.z + d * Math.tan(angle);
        double x = front + mass.behind();
        double y = sea + mass.height() * (0.3 + 0.4 * RANDOM.nextDouble());
        double radius = mass.height() * look.lightning().glowRadius() * (0.6 + 0.8 * RANDOM.nextDouble());
        FLASHES.add(new Flash(x, z, y, radius, now, 0.6f + 0.4f * RANDOM.nextFloat()));
        double roll = RANDOM.nextDouble();
        if (roll < look.lightning().boltChance()) {
            BOLTS.add(new Bolt(groundBolt(eye, front, x, y, z, sea, mass.height()), now));
        } else if (roll < look.lightning().boltChance() + look.lightning().crawlerChance()) {
            BOLTS.add(new Bolt(crawler(eye, x, y, z, mass.height()), now));
        }
        double dist = Math.sqrt((x - eye.x) * (x - eye.x) + (z - eye.z) * (z - eye.z));
        if (dist < look.lightning().thunderWithin()) {
            double ux = (x - eye.x) / dist;
            double uz = (z - eye.z) / dist;
            THUNDER.add(new Thunder(now + (long) (dist / 343 * 20), eye.x + ux * 24, eye.y + 6, eye.z + uz * 24,
                    (float) Mth.clamp(600 / dist, 0.12, 1), 0.6f + 0.25f * RANDOM.nextFloat()));
        }
    }

    /** Cloud to ground: a jagged channel from inside the mass down to the land under the foot, with forks. */
    private static List<float[]> groundBolt(Vec3 eye, double front, double x, double y, double z, double sea,
            double height) {
        List<float[]> out = new ArrayList<>();
        double gx = front + 6 * RANDOM.nextGaussian();
        double gz = z + height * 0.15 * RANDOM.nextGaussian();
        List<double[]> main = jag(new double[] { x, y, z }, new double[] { gx, sea - 2, gz }, 22, height * 0.035);
        add(out, eye, main, 1);
        int forks = 2 + RANDOM.nextInt(4);
        for (int i = 0; i < forks; i++) {
            double[] from = main.get(2 + RANDOM.nextInt(main.size() - 6));
            double len = (y - sea) * (0.2 + 0.35 * RANDOM.nextDouble());
            double side = (RANDOM.nextBoolean() ? 1 : -1) * len * (0.4 + 0.5 * RANDOM.nextDouble());
            double[] to = { from[0] + 6 * RANDOM.nextGaussian(), Math.max(sea, from[1] - len), from[2] + side };
            add(out, eye, jag(from, to, 9, height * 0.02), 0.45f);
        }
        return out;
    }

    /** Spider lightning: a channel crawling sideways through the mass, branching. */
    private static List<float[]> crawler(Vec3 eye, double x, double y, double z, double height) {
        List<float[]> out = new ArrayList<>();
        double dir = RANDOM.nextBoolean() ? 1 : -1;
        double len = height * (0.6 + 0.9 * RANDOM.nextDouble());
        List<double[]> main = jag(new double[] { x, y, z }, new double[] { x + 10 * RANDOM.nextGaussian(),
                y + height * 0.12 * RANDOM.nextGaussian(), z + dir * len }, 20, height * 0.04);
        add(out, eye, main, 0.8f);
        for (int i = 0; i < 4; i++) {
            double[] from = main.get(1 + RANDOM.nextInt(main.size() - 3));
            double[] to = { from[0], from[1] + height * 0.15 * RANDOM.nextGaussian(),
                    from[2] + dir * len * (0.15 + 0.25 * RANDOM.nextDouble()) };
            add(out, eye, jag(from, to, 7, height * 0.025), 0.4f);
        }
        return out;
    }

    /** A jagged path: steps along the line, each kinked sideways, now and then hard. */
    private static List<double[]> jag(double[] a, double[] b, int steps, double kink) {
        List<double[]> pts = new ArrayList<>();
        double ox = 0;
        double oy = 0;
        double oz = 0;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            if (i > 0 && i < steps) {
                double k = RANDOM.nextFloat() < 0.2f ? 2.5 : 1;
                ox += RANDOM.nextGaussian() * kink * 0.3 * k;
                oy += RANDOM.nextGaussian() * kink * 0.3 * k;
                oz += RANDOM.nextGaussian() * kink * k;
                ox *= 0.8;
                oy *= 0.8;
                oz *= 0.8;
            } else {
                ox = oy = oz = 0;
            }
            pts.add(new double[] { Mth.lerp(t, a[0], b[0]) + ox, Mth.lerp(t, a[1], b[1]) + oy,
                    Mth.lerp(t, a[2], b[2]) + oz });
        }
        return pts;
    }

    /** Segments as directions from the eye on the dome: {ax, ay, az, bx, by, bz, weight}. */
    private static void add(List<float[]> out, Vec3 eye, List<double[]> pts, float weight) {
        for (int i = 0; i + 1 < pts.size(); i++) {
            float[] a = dome(pts.get(i)[0] - eye.x, pts.get(i)[1] - eye.y, pts.get(i)[2] - eye.z);
            float[] b = dome(pts.get(i + 1)[0] - eye.x, pts.get(i + 1)[1] - eye.y, pts.get(i + 1)[2] - eye.z);
            out.add(new float[] { a[0], a[1], a[2], b[0], b[1], b[2], weight });
        }
    }

    private static float[] dome(double x, double y, double z) {
        double l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-6) {
            return new float[] { DOME, 0, 0 };
        }
        return new float[] { (float) (x / l * DOME), (float) (y / l * DOME), (float) (z / l * DOME) };
    }

    // --- the sky pass ---

    /** Daylight on the storm, {@code night} at night to 1 at noon. */
    private static float light(ClientLevel level, float partialTick, HighstormLook look) {
        float sky = level.getSkyDarken(partialTick); // 0.2 (night) .. 1 (day)
        return Mth.lerp(Mth.clamp((sky - 0.2f) / 0.8f, 0, 1), look.night(), 1);
    }

    /**
     * The wall's sheets and bolts on the sky dome ({@code client/SkyLayers}). Under a shader pack only the matrices and
     * the fog's colour are kept: the pack would light the sheets as the sun (tinting them its colour) and fog the
     * bolts away, so both are drawn over its finished frame instead ({@link #overlay}).
     */
    public static void drawSky(ClientLevel level, Matrix4f sky, Matrix4f projection, float partialTick) {
        frame++;
        SKY.set(sky);
        PROJ.set(projection);
        PV.set(projection).mul(sky);
        pvFrame = frame;
        float[] fog = RenderSystem.getShaderFogColor();
        FOG[0] = fog[0];
        FOG[1] = fog[1];
        FOG[2] = fog[2];
        if (!Realms.isRoshar(level) || IrisCompat.shaderPackInUse()) {
            return;
        }
        long now = level.getGameTime();
        FogRenderer.setupNoFog();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        wall(level, sky, partialTick);
        boltsNdc(now, partialTick, false);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
    }

    /** The wall's sheets on the dome through {@code sky}, with the blending already set up. */
    private static void wall(ClientLevel level, Matrix4f sky, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        HighstormLook look = HighstormLook.get();
        double front = front(partialTick);
        if (Double.isNaN(front) || front - eye.x <= 0.5 || front - eye.x >= look.sight()) {
            return;
        }
        HighstormTextures.ensure();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        float light = light(level, partialTick, look);
        double d0 = front - eye.x;
        float fade = (float) Mth.clamp((look.sight() - d0) / (0.2 * look.sight()), 0, 1);
        long now = level.getGameTime();
        for (HighstormLook.Layer layer : look.layers()) {
            sheet(sky, level, look, layer, eye, front, now, partialTick, light, FOG, fade, false, false);
            sheet(sky, level, look, layer, eye, front, now, partialTick, light, FOG, fade, false, true);
        }
        RenderSystem.enableCull();
    }

    /**
     * One sheet of the wall, {@code behind} blocks east of the front, from under the horizon to its height. On the sky
     * dome ({@code world} false: vertices are directions, {@code m} the sky's rotation) or in the world ({@code world}
     * true: camera-relative positions, {@code m} the view). {@code haze}: the second pass, the haze of distance laid
     * over the sheet's shape in the fog's colour.
     */
    private static void sheet(Matrix4f m, ClientLevel level, HighstormLook look, HighstormLook.Layer layer, Vec3 eye,
            double front, long now, float partialTick, float light, float[] fog, float fade, boolean world,
            boolean haze) {
        double d = front + layer.behind() - eye.x;
        if (d <= 0.5) {
            return;
        }
        double sea = level.getSeaLevel();
        float hazed = (float) (look.haze() * Math.pow(Mth.clamp(d / look.sight(), 0, 1), 1.1));
        if (haze && hazed < 0.02f) {
            return;
        }
        float[] c = layer.colour();
        float r0 = haze ? fog[0] : c[0] * light;
        float g0 = haze ? fog[1] : c[1] * light;
        float b0 = haze ? fog[2] : c[2] * light;
        float a0 = haze ? fade * hazed : fade;
        float[] glow = look.lightning().glow();
        double bottom = (world ? level.getMinBuildHeight() : sea - 40) - eye.y;
        double top = sea + layer.height() - eye.y;
        double scroll = layer.scroll() * (now + partialTick) / 20;
        RenderSystem.setShaderTexture(0, haze ? (layer.foot() ? HighstormTextures.footMask : HighstormTextures.massMask)
                : layer.foot() ? HighstormTextures.foot : HighstormTextures.mass);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int columns = world ? 48 : COLUMNS;
        double reach = world ? Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 * 1.5 : 0;
        // the flashes in or near this sheet, at their flicker now
        List<double[]> lit = new ArrayList<>();
        for (Flash f : haze ? List.<Flash>of() : FLASHES) {
            float s = flicker(now - f.at + partialTick) * f.strength;
            if (s > 0.01f && Math.abs(f.x - (front + layer.behind())) < f.radius * 1.5) {
                lit.add(new double[] { f.z, f.y, f.radius, s });
            }
        }
        float[][] col = new float[ROWS + 1][];
        for (int j = 0; j < columns; j++) {
            double za = world ? -reach + 2 * reach * j / columns : d * Math.tan(-SWEEP + 2 * SWEEP * j / columns);
            double zb = world ? -reach + 2 * reach * (j + 1) / columns
                    : d * Math.tan(-SWEEP + 2 * SWEEP * (j + 1) / columns);
            double ua = (eye.z + za) / layer.tile() + scroll;
            double ub = (eye.z + zb) / layer.tile() + scroll;
            for (int k = 0; k < ROWS; k++) {
                double fy0 = (double) k / ROWS;
                double fy1 = (double) (k + 1) / ROWS;
                double y0 = Mth.lerp(fy0, bottom, top);
                double y1 = Mth.lerp(fy1, bottom, top);
                vertex(b, m, world, d, y0, za, ua, texV(fy0), r0, g0, b0, a0, lit, eye, glow);
                vertex(b, m, world, d, y0, zb, ub, texV(fy0), r0, g0, b0, a0, lit, eye, glow);
                vertex(b, m, world, d, y1, zb, ub, texV(fy1), r0, g0, b0, a0, lit, eye, glow);
                vertex(b, m, world, d, y1, za, ua, texV(fy1), r0, g0, b0, a0, lit, eye, glow);
            }
        }
        MeshData mesh = b.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** The texture's v for a height share: half a pixel in from both edges, so linear filtering doesn't wrap. */
    private static double texV(double share) {
        return 0.002 + (1 - share) * 0.996;
    }

    private static void vertex(BufferBuilder b, Matrix4f m, boolean world, double x, double y, double z, double u,
            double v, float r, float g, float bl, float a, List<double[]> lit, Vec3 eye, float[] glow) {
        for (double[] f : lit) { // lightning inside the cloud, lighting it from within
            double dz = (eye.z + z - f[0]) / f[2];
            double dy = (eye.y + y - f[1]) / (f[2] * 0.8);
            double k = f[3] * Math.exp(-(dz * dz + dy * dy) * 2.2);
            r += (float) (glow[0] * k);
            g += (float) (glow[1] * k);
            bl += (float) (glow[2] * k);
        }
        r = Math.min(1, r);
        g = Math.min(1, g);
        bl = Math.min(1, bl);
        float px;
        float py;
        float pz;
        if (world) {
            px = (float) x;
            py = (float) y;
            pz = (float) z;
        } else {
            float[] p = dome(x, y, z);
            px = p[0];
            py = p[1];
            pz = p[2];
        }
        b.addVertex(m, px, py, pz).setUv((float) u, (float) v).setColor(r, g, bl, a);
    }

    // --- the foot in the world, within the view distance ---

    static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || !inRoshar()) {
            return;
        }
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        double front = front(pt);
        Vec3 eye = e.getCamera().getPosition();
        double view = mc.options.getEffectiveRenderDistance() * 16;
        if (Double.isNaN(front) || front - eye.x <= 0.5 || front - eye.x > view) {
            return;
        }
        HighstormLook look = HighstormLook.get();
        HighstormTextures.ensure();
        Matrix4f m = new Matrix4f(e.getModelViewMatrix());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().identity();
        RenderSystem.applyModelViewMatrix();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        for (boolean haze : new boolean[] { false, true }) {
            sheet(m, level, look, look.foot(), eye, front, level.getGameTime(), pt, light(level, pt, look), fog, 1, true,
                    haze);
        }
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    // --- bolts ---

    /**
     * The bolts in normalised device coordinates from the sky pass's matrices: thin bright cores in a wide blue glow,
     * added onto what is there. {@code masked}: inside {@link SkyMask#begin()} (its state is set up already).
     */
    private static void boltsNdc(long now, float partialTick, boolean masked) {
        if (BOLTS.isEmpty() || pvFrame != frame) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float w = mc.getWindow().getWidth();
        float h = mc.getWindow().getHeight();
        float px = h / 720f; // widths in pixels at 720p
        float[] colour = HighstormLook.get().lightning().bolt();
        Matrix4f savedProj = null;
        VertexSorting savedSorting = null;
        if (!masked) {
            savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
            savedSorting = RenderSystem.getVertexSorting();
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.getModelViewStack().pushMatrix().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.disableCull();
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vector4f va = new Vector4f();
        Vector4f vb = new Vector4f();
        for (Bolt bolt : BOLTS) {
            float s = flicker(now - bolt.at + partialTick);
            if (s <= 0.01f) {
                continue;
            }
            for (float[] seg : bolt.segments) {
                PV.transform(va.set(seg[0], seg[1], seg[2], 1));
                PV.transform(vb.set(seg[3], seg[4], seg[5], 1));
                if (va.w <= 0.01f || vb.w <= 0.01f) {
                    continue;
                }
                float ax = va.x / va.w;
                float ay = va.y / va.w;
                float bx = vb.x / vb.w;
                float by = vb.y / vb.w;
                float k = seg[6] * s;
                // glow, then core
                line(b, ax, ay, bx, by, w, h, 9 * px * seg[6], colour[0], colour[1], colour[2], 0.22f * k);
                line(b, ax, ay, bx, by, w, h, 3.2f * px * seg[6], colour[0], colour[1], colour[2], 0.6f * k);
                line(b, ax, ay, bx, by, w, h, 1.3f * px * Math.max(0.6f, seg[6]), 1, 1, 1, 0.95f * k);
            }
        }
        MeshData mesh = b.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
        if (!masked) {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(savedProj, savedSorting);
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
        }
    }

    /** A line {@code width} pixels wide between two points in device coordinates, at the far plane. */
    private static void line(BufferBuilder b, float ax, float ay, float bx, float by, float w, float h, float width,
            float r, float g, float bl, float a) {
        float dx = (bx - ax) * w / 2;
        float dy = (by - ay) * h / 2;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-4f) {
            return;
        }
        float nx = -dy / len * width / 2 * 2 / w;
        float ny = dx / len * width / 2 * 2 / h;
        // a little longer at both ends, so the kinks join
        float ex = dx / len * width / 2 * 2 / w * 0.5f;
        float ey = dy / len * width / 2 * 2 / h * 0.5f;
        float z = SkyMask.FAR;
        b.addVertex(ax - nx - ex, ay - ny - ey, z).setColor(r, g, bl, a);
        b.addVertex(bx - nx + ex, by - ny + ey, z).setColor(r, g, bl, a);
        b.addVertex(bx + nx + ex, by + ny + ey, z).setColor(r, g, bl, a);
        b.addVertex(ax + nx - ex, ay + ny - ey, z).setColor(r, g, bl, a);
    }

    /**
     * Over a shader pack's finished frame, where the sky shows (a GUI layer under everything): the wall's sheets through
     * the sky pass's matrices, flattened onto the far plane so the sky mask lets them through, then the bolts.
     */
    static void overlay(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || pvFrame != frame || !IrisCompat.shaderPackInUse() || !inRoshar()) {
            return;
        }
        long now = mc.level.getGameTime();
        float pt = delta.getGameTimeDeltaPartialTick(false);
        double front = front(pt);
        if (Double.isNaN(front) && BOLTS.isEmpty()) {
            return;
        }
        if (!SkyMask.beginOver()) {
            return; // no depth to mask with: drawn over the hills it would be worse than nothing
        }
        // every vertex onto the far plane: depth ends up FAR, x and y as the sky pass saw them
        Matrix4f flat = new Matrix4f(PROJ);
        flat.m02(SkyMask.FAR * flat.m03()).m12(SkyMask.FAR * flat.m13()).m22(SkyMask.FAR * flat.m23())
                .m32(SkyMask.FAR * flat.m33());
        Matrix4f ndc = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderSystem.setProjectionMatrix(flat, VertexSorting.DISTANCE_TO_ORIGIN);
        wall(mc.level, SKY, pt);
        RenderSystem.setProjectionMatrix(ndc, VertexSorting.ORTHOGRAPHIC_Z);
        SkyMask.additive();
        boltsNdc(now, pt, true);
        SkyMask.end();
    }

    // --- fog ---

    static void fog(ViewportEvent.RenderFog e) {
        float w = ClientWeather.wall();
        if (w <= 0.01f || !inRoshar()) {
            return;
        }
        float k = Math.min(1, w * 1.3f);
        e.setNearPlaneDistance(Mth.lerp(k, e.getNearPlaneDistance(), 0));
        e.setFarPlaneDistance(Mth.lerp(k, e.getFarPlaneDistance(), HighstormLook.get().fog().distance()));
        e.setCanceled(true);
    }

    static void fogColor(ViewportEvent.ComputeFogColor e) {
        if (!inRoshar()) {
            return;
        }
        HighstormLook look = HighstormLook.get();
        float w = ClientWeather.wall();
        float ahead = ClientWeather.wallAhead();
        float k = Math.min(0.85f, w * 1.2f);
        if (ahead > 0) { // the sky dims as the wall comes on
            k = Math.max(k, look.dim() * (float) Mth.clamp(1 - ahead / look.dimFrom(), 0, 1));
        }
        if (k <= 0.01f) {
            return;
        }
        float[] c = look.fog().colour();
        float r = Mth.lerp(k, e.getRed(), c[0]);
        float g = Mth.lerp(k, e.getGreen(), c[1]);
        float b = Mth.lerp(k, e.getBlue(), c[2]);
        if (fogFlash > 0) {
            float[] f = look.fog().flash();
            float s = fogFlash * w;
            r = Mth.lerp(s, r, f[0]);
            g = Mth.lerp(s, g, f[1]);
            b = Mth.lerp(s, b, f[2]);
        }
        e.setRed(r);
        e.setGreen(g);
        e.setBlue(b);
    }

    /** For the GUI layer's id. */
    static final ResourceLocation OVERLAY = com.porcupinestudios.stormlight.StormlightArchive.id("highstorm_bolts");
}
