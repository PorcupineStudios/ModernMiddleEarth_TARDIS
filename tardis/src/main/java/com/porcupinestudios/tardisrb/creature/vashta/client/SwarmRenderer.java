package com.porcupinestudios.tardisrb.creature.vashta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaSwarm;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * A swarm: a shadow with nothing casting it. Its edge crawls, and it stretches a finger towards what it hunts. The
 * outline is worked out each frame from its mass, its id and the time.
 */
final class SwarmRenderer extends EntityRenderer<VashtaSwarm> {
    static final ResourceLocation SHADOW = TardisRB.id("textures/entity/vashta/swarm.png");

    SwarmRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(VashtaSwarm swarm) {
        return SHADOW;
    }

    @Override
    public boolean shouldRender(VashtaSwarm swarm, Frustum frustum, double x, double y, double z) {
        return swarm.shouldRender(x, y, z) && frustum.isVisible(swarm.getBoundingBox().inflate(swarm.reach() + 1.5));
    }

    @Override
    public void render(VashtaSwarm swarm, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
            int light) {
        float fade = 1 - Mth.clamp((swarm.deathTime + (swarm.isAlive() ? 0 : partial)) / 10F, 0, 1);
        Entity prey = swarm.hunting();
        float towards = prey == null ? 0 : (float) Mth.atan2(prey.getZ() - swarm.getZ(), prey.getX() - swarm.getX());
        float stretch = prey == null ? 0 : (float) Mth.clamp(1.4 - prey.distanceTo(swarm) / 12, 0.2, 1);
        SurfaceDecal.draw(pose.last(), buffers.getBuffer(RenderType.entityShadow(SHADOW)), swarm.level(),
                swarm.getPosition(partial), swarm.reach() * 1.6, 1.6, 3,
                new Blot(swarm.reach(), swarm.getId() * 1.7F, swarm.tickCount + partial, towards, stretch, fade * 0.96F));
    }

    /** A crawling blot: {@code radius} blocks wide on average, reaching out at angle {@code towards}. */
    record Blot(float radius, float seed, float time, float towards, float stretch, float strength)
            implements SurfaceDecal.Paint {
        @Override
        public float alpha(double dx, double dy, double dz) {
            float a = (float) Mth.atan2(dz, dx);
            float edge = 1 + 0.13F * Mth.sin(a * 3 + seed + time * 0.035F) + 0.09F * Mth.sin(a * 7 - seed - time * 0.06F)
                    + 0.05F * Mth.sin(a * 13 + time * 0.11F);
            float to = Mth.cos(a - towards);
            if (stretch > 0 && to > 0) {
                float finger = to * to;
                finger *= finger * finger;
                edge += finger * stretch * 0.5F * (0.85F + 0.15F * Mth.sin(time * 0.15F));
            }
            // on walls it climbs less than it spreads
            double d = Math.sqrt(dx * dx + dz * dz + dy * dy * 1.5) / (radius * edge);
            return strength * Mth.clamp((float) (1 - d) * 3.2F, 0, 1);
        }

        @Override
        public float u(double dx, double dz) {
            return wrap(dx * 0.12 + 0.5 + 0.06 * Mth.sin(time * 0.02F + seed));
        }

        @Override
        public float v(double dx, double dz) {
            return wrap(dz * 0.12 + 0.5 + 0.06 * Mth.cos(time * 0.017F + seed));
        }

        /** The shadow shader doesn't repeat textures; ours covers more than any swarm. */
        private static float wrap(double t) {
            return (float) Mth.clamp(t, 0, 1);
        }
    }
}
