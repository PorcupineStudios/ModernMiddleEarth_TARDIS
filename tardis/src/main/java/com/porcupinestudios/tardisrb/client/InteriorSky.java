package com.porcupinestudios.tardisrb.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The TARDIS interior's sky (dimension type effects {@code tardis_rb:interior}; Kayla 2026-12-09: "the skybox of the
 * Tardis dimension needs to be appropriate for a Tardis dimension", seen through the dead TARDIS's holes). Before,
 * it borrowed the End's. The space between moments: deep blue-black, a slow swirl of the vortex's blue and amber
 * round the zenith, and faint stars. Drawn with vanilla's position-colour shader, as the vanilla sky is, so shader
 * packs treat it as sky.
 */
public final class InteriorSky extends DimensionSpecialEffects {
    private static final float R = 100;

    public InteriorSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fog, float brightness) {
        return new Vec3(0.03, 0.04, 0.10);
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelView, Camera camera,
            Matrix4f projection, boolean isFoggy, Runnable setupFog) {
        float t = (ticks + partialTick) / 20F;
        Matrix4f m = new Matrix4f(modelView);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        dome(b, m);
        swirl(b, m, t);
        stars(b, m, t);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        return true;
    }

    /** The background: a sphere of quads, navy at the zenith, near black below, a faint teal band at the horizon. */
    private static void dome(BufferBuilder b, Matrix4f m) {
        int rings = 12;
        int segs = 24;
        for (int i = 0; i < rings; i++) {
            float p0 = -90 + 180F * i / rings;
            float p1 = -90 + 180F * (i + 1) / rings;
            for (int j = 0; j < segs; j++) {
                float a0 = 360F * j / segs;
                float a1 = 360F * (j + 1) / segs;
                quad(b, m, sphere(p0, a0), sphere(p0, a1), sphere(p1, a1), sphere(p1, a0), back(p0), back(p0), back(p1),
                        back(p1));
            }
        }
    }

    private static float[] back(float pitch) {
        float up = Mth.clamp((pitch + 90) / 180F, 0, 1);
        float band = (float) Math.exp(-Math.pow(pitch / 14F, 2));
        return new float[] {0.01F + 0.03F * up + 0.02F * band, 0.012F + 0.04F * up + 0.06F * band,
            0.03F + 0.11F * up + 0.07F * band, 1F};
    }

    /** Spiral arms round the zenith turning slowly, additive blue and amber. */
    private static void swirl(BufferBuilder b, Matrix4f m, float t) {
        int arms = 3;
        for (int arm = 0; arm < arms; arm++) {
            for (int k = 0; k < 40; k++) {
                float s0 = k / 40F;
                float s1 = (k + 1) / 40F;
                float turn = t * 1.5F + arm * 360F / arms;
                float pitch0 = 88 - s0 * 70;
                float pitch1 = 88 - s1 * 70;
                float yaw0 = turn + s0 * 300;
                float yaw1 = turn + s1 * 300;
                float w = 3 + s0 * 9;
                float fade = (1 - s0) * Math.min(1, s0 * 6) * 0.22F;
                float[] c = arm % 2 == 0 ? new float[] {0.25F, 0.45F, 1F, fade} : new float[] {1F, 0.62F, 0.25F,
                    fade * 0.7F};
                float[] e = {c[0], c[1], c[2], 0};
                quad(b, m, sphere(pitch0, yaw0 - w), sphere(pitch0, yaw0), sphere(pitch1, yaw1), sphere(pitch1, yaw1 - w),
                        e, c, c, e);
                quad(b, m, sphere(pitch0, yaw0), sphere(pitch0, yaw0 + w), sphere(pitch1, yaw1 + w), sphere(pitch1, yaw1),
                        c, e, e, c);
            }
        }
    }

    /** Faint stars that twinkle a little. */
    private static void stars(BufferBuilder b, Matrix4f m, float t) {
        RandomSource r = RandomSource.create(1963L);
        for (int i = 0; i < 700; i++) {
            float pitch = (float) Math.toDegrees(Math.asin(r.nextFloat() * 2 - 1));
            float yaw = r.nextFloat() * 360;
            float size = 0.15F + r.nextFloat() * 0.25F;
            float a = (0.35F + 0.5F * r.nextFloat()) * (0.8F + 0.2F * Mth.sin(t * (0.5F + r.nextFloat()) + i));
            float[] c = {0.8F, 0.85F, 1F, a};
            quad(b, m, sphere(pitch - size, yaw - size), sphere(pitch - size, yaw + size),
                    sphere(pitch + size, yaw + size), sphere(pitch + size, yaw - size), c, c, c, c);
        }
    }

    private static float[] sphere(float pitch, float yaw) {
        double p = Math.toRadians(pitch);
        double y = Math.toRadians(yaw);
        return new float[] {(float) (Math.cos(p) * Math.cos(y) * R), (float) (Math.sin(p) * R),
            (float) (Math.cos(p) * Math.sin(y) * R)};
    }

    private static void quad(BufferBuilder b, Matrix4f m, float[] p0, float[] p1, float[] p2, float[] p3, float[] c0,
            float[] c1, float[] c2, float[] c3) {
        b.addVertex(m, p0[0], p0[1], p0[2]).setColor(c0[0], c0[1], c0[2], c0[3]);
        b.addVertex(m, p1[0], p1[1], p1[2]).setColor(c1[0], c1[1], c1[2], c1[3]);
        b.addVertex(m, p2[0], p2[1], p2[2]).setColor(c2[0], c2[1], c2[2], c2[3]);
        b.addVertex(m, p3[0], p3[1], p3[2]).setColor(c3[0], c3[1], c3[2], c3[3]);
    }
}
