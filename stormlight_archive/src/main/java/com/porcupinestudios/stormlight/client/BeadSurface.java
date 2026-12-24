package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.stormlight.SAContent;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * The bead sea near the eye: a sheet over the sea's flat face that heaves with a slow swell and the wave field's ripples
 * ({@link BeadSeaClient}), on which the shader {@code bead_sea} draws every bead as a ball of glass. It thins out into the
 * sea's own texture at {@link #REACH} blocks. The sheet is a mesh kept on the graphics card and built again only when
 * the eye has moved on or the sea has changed; all the movement is the shader's.
 */
final class BeadSurface {
    private static final int REACH = 72;
    private static final int N = REACH * 2;
    /** Blocks about the middle where the sheet is twice as fine. */
    private static final int FINE = 20;
    /** The eye may go this far from the middle before the sheet is moved. */
    private static final int DRIFT = 4;
    /** The shader's patterns repeat on this many blocks, to keep its numbers small. */
    private static final int WRAP = 256;
    /** The sea's flat face, below its top block's top (tools/beads.py, the model {@code beads}). */
    static final float FACE = 13 / 16f - 1;
    /** How far the swell heaves, in blocks. */
    private static final float HEAVE = 0.8f;
    /** Blocks from the shore, or a shape, over which the swell grows to its full height. */
    private static final int SHOAL = 4;

    @Nullable
    static ShaderInstance shader;
    @Nullable
    private static VertexBuffer mesh;
    private static boolean empty = true;
    private static int cornerX;
    private static int cornerZ;
    private static int top;
    private static long contents;
    @Nullable
    private static DynamicTexture ripples;

    private BeadSurface() {
    }

    /** Whether the sea is drawn by the shader now; if not, its texture and drawn ripples have to do. */
    static boolean on() {
        return shader != null && SAClient.BEAD_SEA_DETAIL.get()
                && !com.porcupinestudios.ringbearer.api.client.IrisCompat.shaderPackInUse();
    }

    /** A clock for the swell and the clouds that wraps only every 14 hours of play. */
    static float seconds(ClientLevel level, float partial) {
        return (level.getGameTime() % 1_000_000 + partial) / 20f;
    }

    static void tick(ClientLevel level, Vec3 eye) {
        int x = Mth.floor(eye.x) - REACH;
        int z = Mth.floor(eye.z) - REACH;
        boolean moved = Math.max(Math.abs(x - cornerX), Math.abs(z - cornerZ)) > DRIFT || top != level.getSeaLevel();
        if (!moved && level.getGameTime() % 5 != 0) {
            return;
        }
        if (moved) {
            cornerX = x;
            cornerZ = z;
            top = level.getSeaLevel();
        }
        build(level, moved);
    }

    /** Builds the sheet, unless the sea and the light on it are as they were. */
    private static void build(ClientLevel level, boolean moved) {
        int[] light = new int[N * N]; // -1 where there is no open sea
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        long sum = 1;
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                p.set(cornerX + i, top - 1, cornerZ + j);
                int l = -1;
                if (level.getBlockState(p).is(SAContent.BEADS.get()) && !level.getBlockState(p.move(0, 1, 0)).is(SAContent.BEADS.get())
                        && !level.getBlockState(p).isSolidRender(level, p)) {
                    l = LevelRenderer.getLightColor(level, p);
                }
                light[j * N + i] = l;
                sum = sum * 31 + l;
            }
        }
        if (!moved && sum == contents) {
            return;
        }
        contents = sum;
        float[] open = openness(light);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                int l = light[j * N + i];
                if (l < 0) {
                    continue;
                }
                boolean fine = Math.max(Math.abs(i - REACH), Math.abs(j - REACH)) < FINE;
                float step = fine ? 0.5f : 1;
                for (float v = j; v < j + 1; v += step) {
                    for (float u = i; u < i + 1; u += step) {
                        vertex(b, open, u, v, l);
                        vertex(b, open, u, v + step, l);
                        vertex(b, open, u + step, v + step, l);
                        vertex(b, open, u + step, v, l);
                    }
                }
            }
        }
        MeshData data = b.build();
        empty = data == null;
        if (data != null) {
            if (mesh == null) {
                mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            }
            mesh.bind();
            mesh.upload(data);
            VertexBuffer.unbind();
        }
    }

    /** For each corner of the grid, 0 at the shore or a shape's side to 1 on the open sea. */
    private static float[] openness(int[] light) {
        int m = N + 1;
        int[] far = new int[m * m];
        Arrays.fill(far, SHOAL);
        for (int j = 0; j < N; j++) {
            for (int i = 0; i < N; i++) {
                if (light[j * N + i] < 0) {
                    far[j * m + i] = far[j * m + i + 1] = far[(j + 1) * m + i] = far[(j + 1) * m + i + 1] = 0;
                }
            }
        }
        for (int j = 0; j < m; j++) {
            for (int i = 0; i < m; i++) {
                int k = j * m + i;
                far[k] = Math.min(far[k], 1 + Math.min(i > 0 ? far[k - 1] : SHOAL, j > 0 ? far[k - m] : SHOAL));
            }
        }
        for (int j = m - 1; j >= 0; j--) {
            for (int i = m - 1; i >= 0; i--) {
                int k = j * m + i;
                far[k] = Math.min(far[k], 1 + Math.min(i < m - 1 ? far[k + 1] : SHOAL, j < m - 1 ? far[k + m] : SHOAL));
            }
        }
        float[] out = new float[m * m];
        for (int k = 0; k < out.length; k++) {
            float t = far[k] / (float) SHOAL;
            out[k] = t * t * (3 - 2 * t);
        }
        return out;
    }

    private static void vertex(BufferBuilder b, float[] open, float u, float v, int light) {
        int i = Math.min((int) u, N - 1);
        int j = Math.min((int) v, N - 1);
        int m = N + 1;
        float a = (float) Mth.lerp2(u - i, v - j, open[j * m + i], open[j * m + i + 1], open[(j + 1) * m + i], open[(j + 1) * m + i + 1]);
        b.addVertex(u, 0, v).setColor(a, 0f, 0f, 1f).setUv(0, 0).setLight(light);
    }

    /** Hands the wave field to the shader, as a texture. */
    static void ripples(float[] field, int side) {
        if (ripples == null) {
            ripples = new DynamicTexture(side, side, false);
            ripples.setFilter(true, false);
        }
        var pixels = ripples.getPixels();
        if (pixels == null) {
            return;
        }
        for (int j = 0; j < side; j++) {
            for (int i = 0; i < side; i++) {
                int h = Mth.clamp(Math.round(field[j * side + i] * 255) + 128, 0, 255);
                pixels.setPixelRGBA(i, j, 0xFF000000 | h);
            }
        }
        ripples.upload();
    }

    /** @param fieldX the wave field's corner in blocks, {@code fieldSize} its side */
    static void render(RenderLevelStageEvent event, ClientLevel level, double fieldX, double fieldZ, float fieldSize) {
        ShaderInstance s = shader;
        if (s == null || mesh == null || empty || ripples == null || top != level.getSeaLevel()) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        s.safeGetUniform("Corner").set((float) (cornerX - eye.x), (float) (top + FACE + 0.006 - eye.y), (float) (cornerZ - eye.z));
        s.safeGetUniform("Wrapped").set((float) Math.floorMod(cornerX, WRAP), (float) Math.floorMod(cornerZ, WRAP));
        s.safeGetUniform("RippleBox").set((float) (fieldX - cornerX), (float) (fieldZ - cornerZ), fieldSize);
        s.safeGetUniform("SunDir").set(ShadesmarSky.SUN);
        s.safeGetUniform("Time").set(seconds(level, partial));
        s.safeGetUniform("Heave").set(HEAVE);
        s.safeGetUniform("Clearing").set((float) Mth.clamp(1 - (eye.y - top - 0.9) / 0.8, 0, 1));
        s.safeGetUniform("Reach").set((float) REACH - DRIFT);
        s.setSampler("Ripples", ripples);
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        mesh.bind();
        mesh.drawWithShader(event.getModelViewMatrix(), event.getProjectionMatrix(), s);
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        Minecraft.getInstance().gameRenderer.lightTexture().turnOffLightLayer();
    }
}
