package com.porcupinestudios.lotrport.client.vfx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/**
 * The atmosphere's particles ({@code vfx/VfxParticles}), one class with a behaviour per kind. Drawn translucent from the
 * vanilla particle sheet, so an Iris shader pack draws and lights them with its own particle program; the ones that
 * give light (fireflies, embers) are full-bright, which packs treat as glowing.
 */
public final class VfxParticle extends TextureSheetParticle {
    public enum Kind { MIST, SPRAY, FIREFLY, LEAF, SAND, EMBER, STEAM, POLLEN }

    private final Kind kind;
    private final float baseAlpha;
    private final float phase;
    private final float spin;
    private final float startSize;
    private float strength = 1;

    VfxParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, Kind kind,
            SpriteSet sprites) {
        super(level, x, y, z);
        this.kind = kind;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.phase = random.nextFloat() * Mth.TWO_PI;
        pickSprite(sprites);
        float a;
        switch (kind) {
            case MIST -> {
                lifetime = 240 + random.nextInt(240);
                quadSize = 2.5f + random.nextFloat() * 2.5f;
                gravity = 0;
                friction = 0.99f;
                hasPhysics = false;
                a = 0.16f + random.nextFloat() * 0.1f;
            }
            case SPRAY -> {
                lifetime = 15 + random.nextInt(20);
                quadSize = 0.06f + random.nextFloat() * 0.06f;
                gravity = 0.5f;
                friction = 0.96f;
                a = 0.75f;
                setColor(0.85f, 0.92f, 1f);
            }
            case FIREFLY -> {
                lifetime = 80 + random.nextInt(120);
                quadSize = 0.14f + random.nextFloat() * 0.06f;
                gravity = 0;
                friction = 0.95f;
                hasPhysics = false;
                a = 1;
                setColor(0.75f, 1f, 0.35f);
            }
            case LEAF -> {
                lifetime = 160 + random.nextInt(100);
                quadSize = 0.1f + random.nextFloat() * 0.05f;
                gravity = 0.04f;
                friction = 0.96f;
                a = 1;
            }
            case SAND -> {
                lifetime = 12 + random.nextInt(14);
                quadSize = 0.07f + random.nextFloat() * 0.06f;
                gravity = 0.02f;
                friction = 0.99f;
                hasPhysics = false;
                a = 0.8f;
                setColor(0.86f, 0.74f, 0.5f);
            }
            case EMBER -> {
                lifetime = 30 + random.nextInt(40);
                quadSize = 0.03f + random.nextFloat() * 0.03f;
                gravity = -0.02f;
                friction = 0.97f;
                hasPhysics = false;
                a = 1;
                setColor(1f, 0.55f, 0.18f);
            }
            case STEAM -> {
                lifetime = 50 + random.nextInt(50);
                quadSize = 0.6f + random.nextFloat() * 0.4f;
                gravity = 0;
                friction = 0.97f;
                hasPhysics = false;
                a = 0.3f;
                setColor(0.9f, 0.9f, 0.92f);
            }
            default -> { // POLLEN
                lifetime = 120 + random.nextInt(100);
                quadSize = 0.025f + random.nextFloat() * 0.015f;
                gravity = 0;
                friction = 0.97f;
                hasPhysics = false;
                a = 0.75f;
                setColor(1f, 0.96f, 0.78f);
            }
        }
        this.baseAlpha = a;
        this.alpha = kind == Kind.MIST || kind == Kind.STEAM ? 0 : a;
        this.startSize = quadSize;
        this.spin = (random.nextFloat() - 0.5f) * (kind == Kind.LEAF ? 0.2f : 0.01f);
        this.roll = random.nextFloat() * Mth.TWO_PI;
        this.oRoll = roll;
    }

    /** Scales how strongly a particle shows (the emitting look's strength, the config's). */
    public void setStrength(float k) {
        strength = k;
        alpha *= k;
    }

    @Override
    public void tick() {
        oRoll = roll;
        roll += spin;
        float t = age / (float) lifetime;
        float[] wind = Emitters.wind();
        switch (kind) {
            case MIST -> {
                xd += (wind[0] * 0.25 - xd) * 0.02;
                zd += (wind[1] * 0.25 - zd) * 0.02;
                alpha = baseAlpha * fade(age, 60) * fade(lifetime - age, 80);
            }
            case FIREFLY -> {
                xd += (random.nextFloat() - 0.5f) * 0.006;
                yd += (random.nextFloat() - 0.5f) * 0.004;
                zd += (random.nextFloat() - 0.5f) * 0.006;
                float blink = 0.5f + 0.5f * Mth.sin(age * 0.12f + phase);
                alpha = blink * blink * fade(lifetime - age, 20);
            }
            case LEAF -> {
                if (!onGround) {
                    xd += Mth.sin(age * 0.11f + phase) * 0.004 + wind[0] * 0.02;
                    zd += Mth.cos(age * 0.09f + phase) * 0.004 + wind[1] * 0.02;
                } else {
                    roll = oRoll; // lying on the ground
                }
                alpha = baseAlpha * fade(lifetime - age, 30);
            }
            case SAND -> alpha = baseAlpha * fade(age, 3) * fade(lifetime - age, 6);
            case EMBER -> {
                xd += (random.nextFloat() - 0.5f) * 0.004;
                zd += (random.nextFloat() - 0.5f) * 0.004;
                float g = 1 - t;
                setColor(1f, 0.35f + 0.3f * g, 0.1f + 0.1f * g);
                alpha = (0.7f + 0.3f * random.nextFloat()) * fade(lifetime - age, 12);
            }
            case STEAM -> {
                quadSize = startSize * (1 + 2.2f * t);
                yd += (0.04 - yd) * 0.05;
                xd += (wind[0] * 0.3 - xd) * 0.03;
                zd += (wind[1] * 0.3 - zd) * 0.03;
                alpha = baseAlpha * fade(age, 10) * (1 - t);
            }
            case POLLEN -> {
                xd += (wind[0] * 0.15 - xd) * 0.02 + (random.nextFloat() - 0.5f) * 0.002;
                yd += Mth.sin(age * 0.05f + phase) * 0.0008;
                zd += (wind[1] * 0.15 - zd) * 0.02 + (random.nextFloat() - 0.5f) * 0.002;
                alpha = baseAlpha * fade(age, 20) * fade(lifetime - age, 30);
            }
            case SPRAY -> alpha = baseAlpha * (1 - t);
        }
        alpha *= strength;
        super.tick();
    }

    private static float fade(int ticks, int over) {
        float x = Mth.clamp(ticks / (float) over, 0, 1);
        return x * x * (3 - 2 * x);
    }

    @Override
    protected int getLightColor(float partialTick) {
        return kind == Kind.FIREFLY || kind == Kind.EMBER ? 0xF000F0 : super.getLightColor(partialTick);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    /** One provider per particle type, all made by this class. */
    public record Provider(Kind kind, SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z,
                double vx, double vy, double vz) {
            return new VfxParticle(level, x, y, z, vx, vy, vz, kind, sprites);
        }
    }
}
