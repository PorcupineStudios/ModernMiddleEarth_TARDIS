package com.porcupinestudios.stormlight.client.fauna;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.client.rig.RigRenderer;
import com.porcupinestudios.ringbearer.api.rig.RigHost;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.entity.fauna.Axehound;
import com.porcupinestudios.stormlight.entity.fauna.Chasmfiend;
import com.porcupinestudios.stormlight.entity.fauna.Fauna;
import com.porcupinestudios.stormlight.entity.fauna.RigBits;
import com.porcupinestudios.stormlight.entity.fauna.Shalebuck;
import com.porcupinestudios.stormlight.entity.fauna.Skyeel;
import com.porcupinestudios.stormlight.entity.fauna.Whitespine;
import java.util.function.BiFunction;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** The fauna as seen: drawn on their rigs, with the spren that follow them. */
public final class FaunaClient {
    @Nullable
    private static SpriteSet luck;
    @Nullable
    private static SpriteSet smoke;

    private FaunaClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            ResourceLocation[] coats = {tex("axehound"), tex("axehound_slate"), tex("axehound_rust"), tex("axehound_sand")};
            e.registerEntityRenderer(Fauna.AXEHOUND.get(), c -> new RigEntityRenderer<Axehound>(c, 0.5f,
                    a -> coats[Math.floorMod(a.variant(), coats.length)], null));
            e.registerEntityRenderer(Fauna.CHASMFIEND.get(), c -> new RigEntityRenderer<Chasmfiend>(c, 3.5f,
                    f -> tex("chasmfiend"), tex("chasmfiend_glow")));
            e.registerEntityRenderer(Fauna.SKYEEL.get(), c -> new RigEntityRenderer<Skyeel>(c, 0.35f,
                    s -> tex("skyeel"), null));
            e.registerEntityRenderer(Fauna.WHITESPINE.get(), c -> new RigEntityRenderer<Whitespine>(c, 0.9f,
                    w -> tex("whitespine"), null));
            ResourceLocation[] shells = {tex("shalebuck_slate"), tex("shalebuck_rust"), tex("shalebuck_sand")};
            ResourceLocation young = tex("shalebuck_calf");
            // the young have no scallops, so no glow layer: theirs is a skin of another layout
            e.registerEntityRenderer(Fauna.SHALEBUCK.get(), c -> new RigEntityRenderer<Shalebuck>(c, 0.7f,
                    s -> s.isBaby() ? young : shells[s.coat()], tex("shalebuck_glow"),
                    (s, partial) -> s.isBaby() ? 0f : s.hemGlow(partial)));
        });
        modBus.addListener((RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(Fauna.LUCKSPREN.get(), sprites -> {
                luck = sprites;
                return (type, level, x, y, z, dx, dy, dz) -> new Luckspren(level, x, y, z, null, sprites);
            });
            e.registerSpriteSet(Fauna.SMOKESPREN.get(), sprites -> {
                smoke = sprites;
                return (type, level, x, y, z, dx, dy, dz) -> new Smokespren(level, x, y, z, sprites);
            });
        });
        RigBits.luckspren = FaunaClient::luckspren;
        RigBits.smokespren = FaunaClient::smokespren;
    }

    private static ResourceLocation tex(String name) {
        return StormlightArchive.id("textures/entity/" + name + ".png");
    }

    /** A little school of luckspren round a creature, now and then (more round a chasmfiend). */
    private static void luckspren(Mob mob) {
        Minecraft mc = Minecraft.getInstance();
        if (luck == null || mc.level == null || mob.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) > 64 * 64) {
            return;
        }
        boolean big = mob instanceof Chasmfiend;
        // a skyeel aloft is wrapped in a swarm (canon); grounded, only a few stay with it
        boolean swarm = mob instanceof com.porcupinestudios.stormlight.entity.fauna.Skyeel eel && eel.aloft();
        if (mob.getRandom().nextInt(big || swarm ? 2 : 3) != 0) {
            return;
        }
        int n = big ? 3 + mob.getRandom().nextInt(4) : swarm ? 3 + mob.getRandom().nextInt(3) : 1 + mob.getRandom().nextInt(2);
        Vec3 c = mob.position().add(0, mob.getBbHeight() * 0.6, 0);
        double r = mob.getBbWidth() * (big ? 1.2 : 0.9);
        double a = mob.getRandom().nextDouble() * Math.PI * 2;
        Vec3 at = c.add(Math.cos(a) * r, (mob.getRandom().nextDouble() - 0.5) * mob.getBbHeight(), Math.sin(a) * r);
        for (int i = 0; i < n; i++) {
            mc.particleEngine.add(new Luckspren(mc.level, at.x + mob.getRandom().nextGaussian() * 0.2,
                    at.y + mob.getRandom().nextGaussian() * 0.2, at.z + mob.getRandom().nextGaussian() * 0.2, mob, luck));
        }
    }

    /** Silver wisps rising out of a dead chasmfiend. */
    private static void smokespren(Mob mob) {
        Minecraft mc = Minecraft.getInstance();
        if (smoke == null || mc.level == null) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            Vec3 p = mob.position().add((mob.getRandom().nextDouble() - 0.5) * mob.getBbWidth() * 1.5,
                    mob.getBbHeight() * mob.getRandom().nextDouble(), (mob.getRandom().nextDouble() - 0.5) * mob.getBbWidth() * 1.5);
            mc.particleEngine.add(new Smokespren(mc.level, p.x, p.y, p.z, smoke));
        }
    }

    /** Draws a rigged creature (texture per creature, an optional glow layer); its name tag as any mob's. */
    static final class RigEntityRenderer<T extends Mob & RigHost> extends EntityRenderer<T> {
        private final Function<T, ResourceLocation> texture;
        @Nullable
        private final ResourceLocation glow;
        /** How strongly its glow layer shines (creature, partial tick), 0 to 1. */
        private final BiFunction<T, Float, Float> strength;

        RigEntityRenderer(EntityRendererProvider.Context context, float shadow, Function<T, ResourceLocation> texture,
                @Nullable ResourceLocation glow) {
            this(context, shadow, texture, glow, (mob, partial) -> 1f);
        }

        RigEntityRenderer(EntityRendererProvider.Context context, float shadow, Function<T, ResourceLocation> texture,
                @Nullable ResourceLocation glow, BiFunction<T, Float, Float> strength) {
            super(context);
            this.shadowRadius = shadow;
            this.texture = texture;
            this.glow = glow;
            this.strength = strength;
        }

        @Override
        public void render(T mob, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            RigRenderer.draw(mob, texture.apply(mob), glow, strength.apply(mob, partial), partial, pose, buffers, light);
            super.render(mob, yaw, partial, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(T mob) {
            return texture.apply(mob);
        }

        @Override
        protected float getShadowRadius(T mob) {
            return shadowRadius * mob.getScale();
        }
    }

    /**
     * A luckspren: a tiny darting arrowhead of blue light, schooling round its creature and drifting off to vanish
     * like smoke.
     */
    static final class Luckspren extends TextureSheetParticle {
        @Nullable
        private final Mob host;
        private final SpriteSet sprites;
        private final double phase;

        Luckspren(ClientLevel level, double x, double y, double z, @Nullable Mob host, SpriteSet sprites) {
            super(level, x, y, z);
            this.host = host;
            this.sprites = sprites;
            this.phase = random.nextDouble() * Math.PI * 2;
            lifetime = 40 + random.nextInt(50);
            quadSize = 0.06f + random.nextFloat() * 0.05f;
            hasPhysics = false;
            gravity = 0;
            friction = 0.9f;
            alpha = 0;
            setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            if (removed) {
                return;
            }
            setSprite(sprites.get((age / 2) % 4, 3)); // a flick of the tail
            if (host != null && host.isAlive()) {
                // round the creature, swirling, each its own way
                Vec3 c = host.position().add(0, host.getBbHeight() * 0.6, 0);
                double r = host.getBbWidth() * 0.9 + 0.4;
                double a = phase + age * 0.12;
                double tx = c.x + Math.cos(a) * r;
                double tz = c.z + Math.sin(a) * r;
                double ty = c.y + Math.sin(a * 1.7) * host.getBbHeight() * 0.4;
                xd += (tx - x) * 0.02 + (random.nextDouble() - 0.5) * 0.02;
                yd += (ty - y) * 0.02 + (random.nextDouble() - 0.5) * 0.01;
                zd += (tz - z) * 0.02 + (random.nextDouble() - 0.5) * 0.02;
            }
            if (age > lifetime - 15) { // drifting off, rising like a plume of smoke
                yd += 0.004;
            }
            float t = (float) age / lifetime;
            alpha = Mth.clamp(Math.min(t * 6, (1 - t) * 4), 0, 0.9f);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        @Override
        protected int getLightColor(float partial) {
            return 0xF000F0;
        }
    }

    /** A smokespren: a silver wisp rising from a dead greatshell. */
    static final class Smokespren extends TextureSheetParticle {
        private final SpriteSet sprites;

        Smokespren(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
            super(level, x, y, z);
            this.sprites = sprites;
            lifetime = 50 + random.nextInt(40);
            quadSize = 0.3f + random.nextFloat() * 0.35f;
            hasPhysics = false;
            gravity = -0.01f;
            friction = 0.95f;
            xd = (random.nextDouble() - 0.5) * 0.02;
            yd = 0.03 + random.nextDouble() * 0.03;
            zd = (random.nextDouble() - 0.5) * 0.02;
            setSpriteFromAge(sprites);
        }

        @Override
        public void tick() {
            super.tick();
            setSpriteFromAge(sprites);
            float t = (float) age / lifetime;
            alpha = Mth.clamp(Math.min(t * 5, 1 - t), 0, 0.75f);
            xd += Math.sin(age * 0.2 + x) * 0.002;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }

        @Override
        protected int getLightColor(float partial) {
            return 0xC000C0;
        }
    }
}
