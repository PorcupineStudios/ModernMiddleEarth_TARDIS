package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.shadesmar.BeadSea;
import com.porcupinestudios.stormlight.shadesmar.BeadSettings;
import com.porcupinestudios.stormlight.world.Realms;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/**
 * The bead sea as seen. Under the beads you see almost nothing. On top, a heavily damped wave field round the camera:
 * bodies push dents and rims into it, heights are stepped and jittered so the beads shuffle rather than flow
 * (docs/plans/bead-ocean.md). {@link BeadSurface} draws the sea with it; where that can't run (shader packs, detail
 * turned off) the stirred cells are drawn here, over the sea's still top face.
 */
final class BeadSeaClient {
    /** Cells along a side of the field, each {@link #CELL} blocks: 32 blocks about the camera. */
    private static final int N = 128;
    private static final double CELL = 0.5;
    private static final float DAMPING = 0.965f;
    private static final float STILL = 0.012f;
    private static float[] now = new float[N * N];
    private static float[] before = new float[N * N];
    /** The field's corner, in cells. */
    private static int cornerX;
    private static int cornerZ;
    private static boolean stirred;
    @Nullable
    static ShaderInstance underBeads;

    private BeadSeaClient() {
    }

    static void register() {
        BeadSea.jumpHeld = p -> p instanceof LocalPlayer l && l.input.jumping;
        NeoForge.EVENT_BUS.addListener(BeadSeaClient::fog);
        NeoForge.EVENT_BUS.addListener(BeadSeaClient::fogColour);
        NeoForge.EVENT_BUS.addListener(BeadSeaClient::tick);
        NeoForge.EVENT_BUS.addListener(BeadSeaClient::render);
    }

    private static boolean under(net.minecraft.client.Camera camera) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && BeadSea.isBeads(level, camera.getBlockPosition());
    }

    private static void fog(ViewportEvent.RenderFog e) {
        if (under(e.getCamera())) {
            e.setNearPlaneDistance(0);
            e.setFarPlaneDistance((float) BeadSettings.get().fogDistance());
            e.setCanceled(true);
        }
    }

    private static void fogColour(ViewportEvent.ComputeFogColor e) {
        if (under(e.getCamera())) {
            e.setRed(0.07f);
            e.setGreen(0.08f);
            e.setBlue(0.17f);
        }
    }

    /** Beads pressed against the eyes, slipping past as you turn (the shader {@code under_beads}). */
    static void overlay(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !under(mc.gameRenderer.getMainCamera())) {
            return;
        }
        ShaderInstance s = underBeads;
        if (s == null) {
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xF0060612);
            return;
        }
        var camera = mc.gameRenderer.getMainCamera();
        float side = mc.getWindow().getWidth() / (float) Math.max(1, mc.getWindow().getHeight());
        s.safeGetUniform("Look").set((float) Math.toRadians(camera.getYRot()), (float) Math.toRadians(camera.getXRot()));
        s.safeGetUniform("Aspect").set(side);
        s.safeGetUniform("Depth").set((float) Math.max(0, mc.level.getSeaLevel() - camera.getPosition().y));
        s.safeGetUniform("Time").set(BeadSurface.seconds(mc.level, delta.getGameTimeDeltaPartialTick(false)));
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> s);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    // ------------------------------------------------------------------ the wave field

    private static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        if (mc.level == null || mc.player == null || !Realms.isShadesmar(mc.level)) {
            if (stirred) {
                now = new float[N * N];
                before = new float[N * N];
                stirred = false;
            }
            return;
        }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        moveTo(Mth.floor(eye.x / CELL) - N / 2, Mth.floor(eye.z / CELL) - N / 2);
        int top = mc.level.getSeaLevel(); // the height of the beads' top face
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.getY() < top + 0.1 && e.getY() + e.getBbHeight() > top - 0.5 && !e.isSpectator()
                    && BeadSea.isBeads(mc.level, BlockPos.containing(e.getX(), top - 0.5, e.getZ()))) {
                double dx = e.getX() - e.xOld;
                double dy = e.getY() - e.yOld;
                double dz = e.getZ() - e.zOld;
                double speed = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (speed > 0.01) {
                    push(e.getX(), e.getZ(), Math.max(0.5, e.getBbWidth() * 0.75), (float) Math.min(0.5, 0.1 + speed * 2.5));
                    if (e == mc.player && e.tickCount % 7 == 0) {
                        mc.level.playLocalSound(e.getX(), top, e.getZ(), SoundEvents.AMETHYST_BLOCK_STEP,
                                SoundSource.BLOCKS, 0.5f, 0.6f + mc.level.random.nextFloat() * 0.5f, false);
                    }
                }
            }
        }
        if (stirred) {
            step();
        }
        if (BeadSurface.on()) {
            BeadSurface.ripples(now, N);
            BeadSurface.tick(mc.level, eye);
        }
    }

    /** Keeps the field round the camera, carrying what is in it along. */
    private static void moveTo(int x, int z) {
        int dx = x - cornerX;
        int dz = z - cornerZ;
        if (dx == 0 && dz == 0) {
            return;
        }
        cornerX = x;
        cornerZ = z;
        if (stirred) {
            now = shifted(now, dx, dz);
            before = shifted(before, dx, dz);
        }
    }

    private static float[] shifted(float[] f, int dx, int dz) {
        float[] out = new float[N * N];
        for (int j = Math.max(0, -dz); j < Math.min(N, N - dz); j++) {
            int from = Math.max(0, -dx);
            int to = Math.min(N, N - dx);
            if (to > from) {
                System.arraycopy(f, (j + dz) * N + from + dx, out, j * N + from, to - from);
            }
        }
        return out;
    }

    /** A body presses the beads down under it. */
    private static void push(double x, double z, double radius, float depth) {
        double cx = x / CELL - cornerX;
        double cz = z / CELL - cornerZ;
        double r = radius / CELL;
        for (int j = Math.max(1, Mth.floor(cz - r)); j <= Math.min(N - 2, Mth.ceil(cz + r)); j++) {
            for (int i = Math.max(1, Mth.floor(cx - r)); i <= Math.min(N - 2, Mth.ceil(cx + r)); i++) {
                double d = Math.hypot(i - cx, j - cz) / r;
                if (d < 1) {
                    now[j * N + i] = Math.min(now[j * N + i], (float) (-depth * (1 - d * d)));
                    stirred = true;
                }
            }
        }
    }

    /** One step of the damped wave equation (two buffers); the field's edge stays still. */
    private static void step() {
        float most = 0;
        for (int j = 1; j < N - 1; j++) {
            for (int i = 1; i < N - 1; i++) {
                int k = j * N + i;
                float h = ((now[k - 1] + now[k + 1] + now[k - N] + now[k + N]) * 0.5f - before[k]) * DAMPING;
                before[k] = h;
                most = Math.max(most, Math.abs(h));
            }
        }
        float[] t = now;
        now = before;
        before = t;
        if (most < 1e-3f) {
            stirred = false;
            java.util.Arrays.fill(now, 0);
            java.util.Arrays.fill(before, 0);
        }
    }

    /** A corner's drawn height: stepped by a bead's width, with each place's own jitter while it moves. */
    private static float height(int i, int j) {
        float h = (now[j * N + i] + now[j * N + i - 1] + now[(j - 1) * N + i] + now[(j - 1) * N + i - 1]) * 0.25f;
        int hash = (i + cornerX) * 73428767 ^ (j + cornerZ) * 91227153;
        float jitter = ((hash >>> 7 & 15) / 15f - 0.5f) * Math.min(0.05f, Math.abs(h) * 0.5f);
        return Math.round((h + jitter) * 24) / 24f;
    }

    private static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (BeadSurface.on()) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS && level != null
                    && Realms.isShadesmar(level) && !under(event.getCamera())) {
                BeadSurface.render(event, level, cornerX * CELL, cornerZ * CELL, (float) (N * CELL));
            }
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !stirred) {
            return;
        }
        if (level == null || !Realms.isShadesmar(level) || under(event.getCamera())) {
            return;
        }
        int top = level.getSeaLevel();
        TextureAtlasSprite sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(StormlightArchive.id("block/beads"));
        var buffers = mc.renderBuffers().bufferSource();
        RenderType type = RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer out = buffers.getBuffer(type);
        Vec3 eye = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, top + BeadSurface.FACE - eye.y, 0); // x and z are taken off below: far out, floats are too coarse
        PoseStack.Pose last = pose.last();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int j = 1; j < N - 1; j++) {
            for (int i = 1; i < N - 1; i++) {
                float a = now[j * N + i];
                if (Math.abs(a) < STILL) {
                    continue;
                }
                double x = (i + cornerX) * CELL;
                double z = (j + cornerZ) * CELL;
                p.set(Mth.floor(x), top - 1, Mth.floor(z));
                if (!level.getBlockState(p).is(SAContent.BEADS.get()) || !level.getBlockState(p.move(0, 1, 0)).isAir()) {
                    continue;
                }
                int light = LevelRenderer.getLightColor(level, p);
                float h00 = height(i, j);
                float h01 = height(i, j + 1);
                float h11 = height(i + 1, j + 1);
                float h10 = height(i + 1, j);
                // the tilt lights one side of a ripple and shades the other; a dent is darker
                float slope = (h00 + h01 - h10 - h11) * 1.6f + (h00 + h10 - h01 - h11) * 0.9f;
                int shade = Mth.clamp((int) (200 + slope * 260 + a * 220), 70, 255);
                float u = (float) (x - Mth.floor(x));
                float v = (float) (z - Mth.floor(z));
                float c = (float) CELL;
                vertex(out, last, sprite, x - eye.x, z - eye.z, h00, u, v, shade, light);
                vertex(out, last, sprite, x - eye.x, z + CELL - eye.z, h01, u, v + c, shade, light);
                vertex(out, last, sprite, x + CELL - eye.x, z + CELL - eye.z, h11, u + c, v + c, shade, light);
                vertex(out, last, sprite, x + CELL - eye.x, z - eye.z, h10, u + c, v, shade, light);
            }
        }
        pose.popPose();
        buffers.endBatch(type);
    }

    /** Dents are drawn on the still face itself (it can't be cut into), rims above it. */
    private static void vertex(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite sprite, double x, double z,
            float h, float u, float v, int shade, int light) {
        out.addVertex(pose, (float) x, 0.004f + Math.max(0, h), (float) z).setColor(shade, shade, shade, 255)
                .setUv(sprite.getU(u), sprite.getV(v)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, 0, 1, 0);
    }
}
