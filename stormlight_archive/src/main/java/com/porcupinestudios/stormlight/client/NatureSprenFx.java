package com.porcupinestudios.stormlight.client;

import com.google.gson.JsonParser;
import com.porcupinestudios.ringbearer.api.client.ClientWeather;
import com.porcupinestudios.ringbearer.api.provider.Providers;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.spren.NatureSpren;
import java.io.Reader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/**
 * Draws nature spren round the player on Roshar (spren/NatureSpren decides where): each tick a few random spots near
 * the player are sampled, and a spot that draws a spren gets one. Lifespren: tiny green motes bobbing and drifting up;
 * windspren: pale ribbons streaking along the wind with a swirl; rainspren: blue candles standing still on the ground.
 * All glow (full bright). Numbers in {@code assets/stormlight_archive/spren/nature.json}.
 */
public final class NatureSprenFx {
    private NatureSprenFx() {
    }

    private static volatile NatureSpren.Settings settings = NatureSpren.Settings.DEFAULT;
    private static final RandomSource RANDOM = RandomSource.create();
    private static final double LUCK_RANGE = 40;

    public static final ResourceManagerReloadListener RELOAD = NatureSprenFx::reload;

    private static void reload(ResourceManager rm) {
        var id = StormlightArchive.id("spren/nature.json");
        var res = rm.getResource(id);
        if (res.isEmpty()) {
            settings = NatureSpren.Settings.DEFAULT;
            return;
        }
        try (Reader r = res.get().openAsReader()) {
            settings = NatureSpren.Settings.of(JsonParser.parseReader(r).getAsJsonObject());
        } catch (Exception e) {
            StormlightArchive.LOG.warn("Couldn't read {}: {}; using built-in spren numbers", id, e.toString());
            settings = NatureSpren.Settings.DEFAULT;
        }
    }

    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null || mc.isPaused()
                || !level.dimension().location().equals(StormlightArchive.id("roshar"))) {
            return;
        }
        NatureSpren.Settings s = settings;
        float[] w = ClientWeather.wind();
        double east, south;
        if (w != null) {
            east = w[0];
            south = w[1];
        } else {
            var wind = Providers.wind(level, player.getX(), player.getY(), player.getZ());
            east = wind.east();
            south = wind.south();
        }
        double speed = Math.sqrt(east * east + south * south);
        // the highstorm: ticks since its front passed the player (negative while it comes; NaN if none is in sight)
        double stormTicks = Double.NaN;
        double front = HighstormSky.front(0);
        double rate = HighstormSky.rate();
        if (!Double.isNaN(front) && rate < -1e-6) {
            stormTicks = (player.getX() - front) / -rate;
        }
        // luckspren dart round the great beasts in the way they travel
        if (level.getGameTime() % 3 == 0) {
            for (var host : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                    player.getBoundingBox().inflate(LUCK_RANGE), NatureSpren::lucksprenHost)) {
                var box = host.getBoundingBox();
                int n = Math.max(1, Math.min(6, (int) (box.getXsize() * box.getZsize() / 4)));
                var v = host.getDeltaMovement();
                for (int i = 0; i < n; i++) {
                    double x = box.minX - 0.5 + RANDOM.nextDouble() * (box.getXsize() + 1);
                    double y = box.minY + RANDOM.nextDouble() * (box.getYsize() + 0.5);
                    double z = box.minZ - 0.5 + RANDOM.nextDouble() * (box.getZsize() + 1);
                    level.addParticle(NatureSpren.LUCKSPREN.get(), x, y, z, v.x * 1.3 + (RANDOM.nextDouble() - 0.5) * 0.06,
                            (RANDOM.nextDouble() - 0.5) * 0.03, v.z * 1.3 + (RANDOM.nextDouble() - 0.5) * 0.06);
                }
            }
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // fires are few and small, so flamespren get their own close sampling round the player
        for (int i = 0; i < s.flameSamples(); i++) {
            p.set(player.getBlockX() + RANDOM.nextInt(2 * s.flameRadius() + 1) - s.flameRadius(),
                    player.getBlockY() + RANDOM.nextInt(6) - 2,
                    player.getBlockZ() + RANDOM.nextInt(2 * s.flameRadius() + 1) - s.flameRadius());
            if (level.isLoaded(p) && NatureSpren.flameAt(level, p, RANDOM.nextDouble(), s)) {
                level.addParticle(NatureSpren.FLAMESPREN.get(), p.getX() + 0.3 + RANDOM.nextDouble() * 0.4,
                        p.getY() + 0.55 + RANDOM.nextDouble() * 0.4, p.getZ() + 0.3 + RANDOM.nextDouble() * 0.4, 0, 0.01, 0);
            }
        }
        for (int i = 0; i < s.samples(); i++) {
            p.set(player.getBlockX() + RANDOM.nextInt(2 * s.radius() + 1) - s.radius(),
                    player.getBlockY() + RANDOM.nextInt(9) - 3,
                    player.getBlockZ() + RANDOM.nextInt(2 * s.radius() + 1) - s.radius());
            if (!level.isLoaded(p)) {
                continue;
            }
            boolean sky = level.canSeeSky(p);
            var c = new NatureSpren.Conditions(sky, level.getBrightness(LightLayer.SKY, p) - level.getSkyDarken(),
                    speed, level.isRainingAt(p), stormTicks, level.getBiome(p).is(NatureSpren.WARM_WATER));
            NatureSpren.Kind k = NatureSpren.pick(level, p, RANDOM.nextDouble(), s, c);
            if (k == null) {
                continue;
            }
            double x = p.getX() + RANDOM.nextDouble(), y = p.getY() + RANDOM.nextDouble() * 0.6,
                    z = p.getZ() + RANDOM.nextDouble();
            switch (k) {
                case LIFE -> level.addParticle(NatureSpren.LIFESPREN.get(), x, y, z, 0, 0.004, 0);
                case WIND -> {
                    double ex = east, sz = south, n = Math.max(0.001, speed);
                    double v = Math.min(0.6, 0.05 + speed * 0.03);
                    if (n < 0.5) {                     // at a storm front in still air: fly with the storm, west
                        ex = -1;
                        sz = 0;
                        n = 1;
                        v = 0.4;
                    }
                    level.addParticle(NatureSpren.WINDSPREN.get(), x, y + 1 + RANDOM.nextDouble() * 2, z,
                            ex / n * v, 0, sz / n * v);
                }
                case RAIN -> level.addParticle(NatureSpren.RAINSPREN.get(), x, p.getY(), z, 0, 0, 0);
                case RIVER -> {
                    double a = RANDOM.nextDouble() * Math.PI * 2;
                    level.addParticle(NatureSpren.RIVERSPREN.get(), x, p.getY() + 0.92, z,
                            Math.cos(a) * 0.03, 0, Math.sin(a) * 0.03);
                }
                case STEAM -> level.addParticle(NatureSpren.STEAM.get(), x, p.getY() + 0.1, z,
                        east * 0.002, 0.02, south * 0.002);
                case FLAME -> { }                   // sampled above, close to the player
            }
        }
    }

    public static void providers(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(NatureSpren.LIFESPREN.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 0));
        e.registerSpriteSet(NatureSpren.WINDSPREN.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 1));
        e.registerSpriteSet(NatureSpren.RAINSPREN.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 2));
        e.registerSpriteSet(NatureSpren.RIVERSPREN.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 3));
        e.registerSpriteSet(NatureSpren.LUCKSPREN.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 5));
        e.registerSpriteSet(NatureSpren.FLAMESPREN.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 6));
        e.registerSpriteSet(NatureSpren.CUSICESH.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 7));
        e.registerSpriteSet(NatureSpren.CUSICESH_FACE.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 8));
        e.registerSpriteSet(NatureSpren.STEAM.get(), sprites -> (SimpleParticleType t, ClientLevel l, double x,
                double y, double z, double dx, double dy, double dz) -> new Spren(l, x, y, z, dx, dy, dz, sprites, 4));
    }

    /** One spren: kind 0 life, 1 wind, 2 rain, 3 river, 5 luck, 6 flame (changes shape as it dances); 4 is warm steam (not a spren: lit by the world, grows, fades). */
    static final class Spren extends TextureSheetParticle {
        private final int kind;
        private final float phase;
        private final SpriteSet sprites;
        /** Windspren only: 0 a ribbon of light, 1 a leaf, 2 a little figure (canon: they take many shapes). */
        private final int shape;

        Spren(ClientLevel level, double x, double y, double z, double dx, double dy, double dz, SpriteSet sprites, int kind) {
            super(level, x, y, z);
            this.kind = kind;
            this.sprites = sprites;
            this.phase = random.nextFloat() * Mth.TWO_PI;
            double r = random.nextDouble();
            NatureSpren.Settings st = settings;
            this.shape = kind != 1 ? 0 : r < st.windFigureShare() ? 2 : r < st.windFigureShare() + st.windLeafShare() ? 1 : 0;
            this.xd = dx;
            this.yd = dy;
            this.zd = dz;
            this.gravity = 0;
            this.hasPhysics = false;
            this.friction = 1;
            switch (kind) {
                case 0 -> { lifetime = 50 + random.nextInt(60); quadSize = 0.07f + random.nextFloat() * 0.05f; }
                case 1 -> { lifetime = 30 + random.nextInt(30); quadSize = 0.12f + random.nextFloat() * 0.08f; }
                case 3 -> { lifetime = 60 + random.nextInt(60); quadSize = 0.3f + random.nextFloat() * 0.15f; }
                case 4 -> { lifetime = 60 + random.nextInt(50); quadSize = 0.25f + random.nextFloat() * 0.15f; }
                case 5 -> { lifetime = 20 + random.nextInt(25); quadSize = 0.07f + random.nextFloat() * 0.04f; }
                case 6 -> { lifetime = 25 + random.nextInt(30); quadSize = 0.13f + random.nextFloat() * 0.06f; }
                case 7 -> { lifetime = 18 + random.nextInt(14); quadSize = 1.6f + random.nextFloat() * 1.8f; }
                case 8 -> { lifetime = 5; quadSize = (float) Math.max(0.5, dx); xd = 0; }   // dx carries its size
                default -> { lifetime = 80 + random.nextInt(120); quadSize = 0.18f; }
            }
            this.alpha = 0;
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            float t = age / (float) lifetime;
            alpha = Math.min(1, Math.min(t * 6, (1 - t) * 4)) * (kind == 1 ? 0.75f : kind == 3 ? 0.9f : kind == 4 ? 0.35f
                    : kind == 7 ? 0.45f : 0.9f);
            if (kind == 8) {
                alpha = 0.85f;                      // a face shows whole, then the next takes its place
            }
            switch (kind) {
                case 0 -> { xd = Mth.sin(phase + age * 0.15f) * 0.006; zd = Mth.cos(phase + age * 0.13f) * 0.006; }
                case 1 -> yd = Mth.sin(phase + age * 0.35f) * 0.05;
                case 3 -> yd = 0;
                case 4 -> quadSize += 0.006f;
                case 5 -> { }                       // keeps the darting velocity it was given
                case 7 -> { }                       // Cusicesh's light drifts up as it was given
                case 6 -> {                         // a little dance; a new shape every few ticks (canon: they shift form)
                    xd = Mth.sin(phase + age * 0.6f) * 0.012;
                    zd = Mth.cos(phase + age * 0.5f) * 0.012;
                    yd = 0.006;
                    if (age % 4 == 0) {
                        pickSprite(sprites);
                    }
                }
                default -> { xd = 0; yd = 0; zd = 0; }
            }
            if (kind == 1) {                        // four frames of its shape, twelve frames in all
                setSprite(sprites.get(shape * 4 + (age / 3) % 4, 11));
                if (shape == 1) {
                    yd += Mth.sin(phase + age * 0.5f) * 0.02;   // a leaf tumbles
                } else if (shape == 2) {
                    yd = Math.abs(Mth.sin(phase + age * 0.3f)) * 0.06; // a figure skips along
                }
            } else if (kind == 3) {
                setSpriteFromAge(sprites);
            }
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        @Override
        protected int getLightColor(float partialTick) {
            return kind == 4 ? super.getLightColor(partialTick) : 0xF000F0;
        }
    }
}
