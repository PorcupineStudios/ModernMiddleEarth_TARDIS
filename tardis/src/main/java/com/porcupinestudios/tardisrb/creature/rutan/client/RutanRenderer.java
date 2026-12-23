package com.porcupinestudios.tardisrb.creature.rutan.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.rutan.Rutan;
import com.porcupinestudios.tardisrb.creature.rutan.Rutans;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Vector3f;

/**
 * Draws a Rutan, worked out each frame from the time: a bright heart in a heaving translucent skin, and feelers that lie
 * on the ground and trail behind as it moves. Discharges are jagged arcs that jump about while they last.
 */
public final class RutanRenderer extends EntityRenderer<Rutan> {
    private static final ResourceLocation TEXTURE = TardisRB.id("textures/entity/rutan/jelly.png");
    private static final int ROWS = 12;
    private static final int COLUMNS = 18;
    private static final int FEELERS = 11;
    private static final int JOINTS = 9;
    private static final float HEIGHT = 0.62f;

    public RutanRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.6f;
    }

    @Override
    public void render(Rutan rutan, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float time = rutan.tickCount + partial + rutan.getId() * 37 % 1000;
        float glow = rutan.glow(partial);
        float dying = rutan.deathTime > 0 ? Mth.clamp((rutan.deathTime + partial) / 20f, 0, 1) : 0;
        int overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(rutan.hurtTime > 0));
        pose.pushPose();
        pose.scale(1 + dying * 0.7f, 1 - dying * 0.9f, 1 + dying * 0.7f); // it runs out over the ground
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucentEmissive(TEXTURE));
        blob(pose.last(), out, time * 1.6f, 0.27f + glow * 0.09f, 0.05f, shade(glow, 255, 255, 190), 255, overlay);
        Vec3 drift = new Vec3(rutan.xo - rutan.getX(), rutan.yo - rutan.getY(), rutan.zo - rutan.getZ());
        for (int i = 0; i < FEELERS; i++) {
            feeler(pose.last(), out, i, time, drift, glow, overlay);
        }
        blob(pose.last(), out, time, 0.5f, 0.09f, shade(glow, 150, 255, 140), 170, overlay);
        pose.popPose();
        List<Vec3> arc = rutan.arc();
        if (arc.size() > 1) {
            arc(rutan, arc, partial, pose, buffers.getBuffer(RenderType.lightning()));
        }
        super.render(rutan, yaw, partial, pose, buffers, light);
    }

    /** The colour, whiter as it charges. */
    private static int[] shade(float glow, int r, int g, int b) {
        return new int[] {(int) Mth.lerp(glow, r, 255), g, (int) Mth.lerp(glow, b, 235)};
    }

    /** The heaving surface: a flattened ball whose skin rolls with a few slow waves. */
    private static Vector3f skin(float row, float col, float time, float radius, float heave) {
        float down = Mth.PI * row / ROWS;
        float round = Mth.TWO_PI * col / COLUMNS;
        float x = Mth.sin(down) * Mth.sin(round);
        float y = Mth.cos(down);
        float z = Mth.sin(down) * Mth.cos(round);
        float roll = Mth.sin(x * 4 + time * 0.09f) + Mth.sin(y * 5 - time * 0.07f + z * 3) + Mth.sin(z * 5 + time * 0.11f);
        float r = radius + heave * roll * 0.5f;
        float squat = y < 0 ? 0.95f : 0.88f + 0.08f * Mth.sin(time * 0.08f);
        return new Vector3f(x * r * 1.08f, HEIGHT + y * r * squat, z * r * 1.08f);
    }

    private static void blob(PoseStack.Pose pose, VertexConsumer out, float time, float radius, float heave, int[] c,
            int alpha, int overlay) {
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                for (int[] k : new int[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}}) {
                    float r = row + k[0];
                    float n = col + k[1];
                    Vector3f p = skin(r, n, time, radius, heave);
                    vertex(pose, out, p, n / COLUMNS * 2, r / ROWS, c, alpha, overlay);
                }
            }
        }
    }

    /** One feeler: out of the skin's underside, down to the ground, and off along it, winding. */
    private static void feeler(PoseStack.Pose pose, VertexConsumer out, int i, float time, Vec3 drift, float glow,
            int overlay) {
        float round = Mth.TWO_PI * i / FEELERS + Mth.sin(i * 7.3f) * 0.3f;
        float reach = 0.75f + 0.35f * Mth.sin(i * 12.9f);
        float cos = Mth.cos(round);
        float sin = Mth.sin(round);
        int[] c = shade(glow, 170, 255, 130);
        Vector3f before = null;
        for (int k = 0; k <= JOINTS; k++) {
            float s = (float) k / JOINTS;
            float side = Mth.sin(time * 0.13f + i * 2.1f - s * 5.5f) * 0.16f * s;
            float far = 0.3f + reach * s;
            float lift = 0.04f + 0.42f * (1 - s) * (1 - s) + Math.max(0, Mth.sin(time * 0.1f + i * 1.7f - s * 4)) * 0.12f
                    * s;
            Vector3f at = new Vector3f(sin * far + cos * side + (float) drift.x * s * 5,
                    lift + (float) Mth.clamp(drift.y * s * 3, -0.2, 0.8),
                    cos * far - sin * side + (float) drift.z * s * 5);
            if (before != null) {
                tube(pose, out, before, at, 0.075f * (1 - (s - 1f / JOINTS)) + 0.012f, 0.075f * (1 - s) + 0.012f, s, c,
                        overlay);
            }
            before = at;
        }
    }

    private static void tube(PoseStack.Pose pose, VertexConsumer out, Vector3f a, Vector3f b, float ra, float rb,
            float s, int[] c, int overlay) {
        Vector3f along = new Vector3f(b).sub(a);
        Vector3f u = new Vector3f(along).cross(0, 1, 0);
        if (u.lengthSquared() < 1e-6f) {
            u.set(1, 0, 0);
        }
        u.normalize();
        Vector3f v = new Vector3f(along).cross(u).normalize();
        for (int k = 0; k < 4; k++) {
            float p = Mth.HALF_PI * k;
            float q = Mth.HALF_PI * (k + 1);
            vertex(pose, out, rim(a, u, v, ra, p), k * 0.25f, s, c, 235, overlay);
            vertex(pose, out, rim(b, u, v, rb, p), k * 0.25f, s + 0.1f, c, 235, overlay);
            vertex(pose, out, rim(b, u, v, rb, q), k * 0.25f + 0.25f, s + 0.1f, c, 235, overlay);
            vertex(pose, out, rim(a, u, v, ra, q), k * 0.25f + 0.25f, s, c, 235, overlay);
        }
    }

    private static Vector3f rim(Vector3f at, Vector3f u, Vector3f v, float r, float angle) {
        return new Vector3f(at).add(new Vector3f(u).mul(Mth.cos(angle) * r)).add(new Vector3f(v).mul(Mth.sin(angle) * r));
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Vector3f p, float u, float v, int[] c,
            int alpha, int overlay) {
        out.addVertex(pose, p.x, p.y, p.z).setColor(c[0], c[1], c[2], alpha).setUv(u, v).setOverlay(overlay)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    // ---------------------------------------------------------------- the discharge

    private static void arc(Rutan rutan, List<Vec3> path, float partial, PoseStack pose, VertexConsumer out) {
        Vec3 here = rutan.getPosition(partial);
        float strength = rutan.arcStrength(partial);
        RandomSource random = RandomSource.create(rutan.tickCount / 2 * 341873128712L + rutan.getId());
        for (int i = 0; i + 1 < path.size(); i++) {
            Vector3f from = path.get(i).subtract(here).toVector3f();
            Vector3f to = path.get(i + 1).subtract(here).toVector3f();
            int steps = Math.max(3, (int) (from.distance(to) * 2.2f));
            Vector3f before = from;
            for (int k = 1; k <= steps; k++) {
                Vector3f at = new Vector3f(from).lerp(to, (float) k / steps);
                if (k < steps) {
                    at.add((random.nextFloat() - 0.5f) * 0.55f, (random.nextFloat() - 0.5f) * 0.55f,
                            (random.nextFloat() - 0.5f) * 0.55f);
                }
                beam(pose.last(), out, before, at, 0.022f, 235, 255, 220, (int) (255 * strength));
                beam(pose.last(), out, before, at, 0.07f, 90, 255, 90, (int) (120 * strength));
                before = at;
            }
        }
    }

    private static void beam(PoseStack.Pose pose, VertexConsumer out, Vector3f a, Vector3f b, float r, int red,
            int green, int blue, int alpha) {
        for (Vector3f side : new Vector3f[] {new Vector3f(0, r, 0), new Vector3f(r, 0, 0), new Vector3f(0, 0, r)}) {
            Vector3f[] quad = {new Vector3f(a).sub(side), new Vector3f(b).sub(side), new Vector3f(b).add(side),
                    new Vector3f(a).add(side)};
            for (int k = 0; k < 8; k++) { // both faces
                Vector3f p = quad[k < 4 ? k : 7 - k];
                out.addVertex(pose, p.x, p.y, p.z).setColor(red, green, blue, alpha);
            }
        }
    }

    @Override
    public boolean shouldRender(Rutan rutan, net.minecraft.client.renderer.culling.Frustum view, double x, double y,
            double z) {
        if (super.shouldRender(rutan, view, x, y, z)) {
            return true;
        }
        AABB all = rutan.getBoundingBox();
        for (Vec3 p : rutan.arc()) {
            all = all.minmax(new AABB(p, p));
        }
        return !rutan.arc().isEmpty() && view.isVisible(all);
    }

    @Override
    public ResourceLocation getTextureLocation(Rutan rutan) {
        return TEXTURE;
    }

    /** Registers it. */
    @EventBusSubscriber(modid = TardisRB.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(Rutans.RUTAN.get(), RutanRenderer::new);
        }
    }
}
