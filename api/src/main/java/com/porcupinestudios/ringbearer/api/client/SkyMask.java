package com.porcupinestudios.ringbearer.api.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Drawing over a shader pack's finished frame, but only where the sky shows. Under a pack, things in the sky
 * (lightning, rainbows) are drawn over the frame after it is done, because the pack's fog would hide them in the sky
 * pass; drawn flat over the frame they also covered the trees and hills in front. The world's depth is still in the
 * main target's depth buffer after the level (Iris renders into it), but the GUI pass clears it, so it is copied here
 * at the end of the level; {@link #begin()} binds the copy, and anything drawn at the far plane ({@link #FAR}, in
 * clip space with identity matrices) passes the depth test only on sky pixels. {@link #end()} adds the result onto
 * the frame. Without a pack or a copy, callers draw as before.
 */
public final class SkyMask {
    /** Normalised device depth to draw at: just in front of the cleared depth of the sky. */
    public static final float FAR = 0.99999f;
    private static TextureTarget target;
    private static boolean have;
    private static Matrix4f savedProj;
    private static boolean over;
    private static VertexSorting savedSorting;

    private SkyMask() {}

    /** At the end of the level, under a pack: copies the world's depth. */
    public static void afterLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        have = false;
        if (!IrisCompat.shaderPackInUse()) {
            return;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int w = main.width;
        int h = main.height;
        if (target == null) {
            target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_NEAREST);
        } else if (target.width != w || target.height != h) {
            target.resize(w, h, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL30.GL_DEPTH_BUFFER_BIT, GL30.GL_NEAREST);
        have = GL11.glGetError() == GL11.GL_NO_ERROR;
        main.bindWrite(true);
    }

    /**
     * Starts drawing masked to the sky: vertices in normalised device coordinates (x, y in -1..1, y up; z
     * {@link #FAR}), additive. False when there is no depth copy this frame (then draw as before).
     */
    public static boolean begin() {
        return begin(false);
    }

    /**
     * Starts drawing masked to the sky with ordinary blending ({@code over}: dark things too, such as a storm's wall,
     * not only light added): colour is kept premultiplied by its coverage and laid over the frame at {@link #end()}.
     * To add light within it, use {@link #additive()}.
     */
    public static boolean beginOver() {
        return begin(true);
    }

    /** Within {@link #beginOver()}: what is drawn next adds light (lightning) without covering what is behind. */
    public static void additive() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }

    private static boolean begin(boolean over) {
        SkyMask.over = over;
        if (!have || target == null) {
            return false;
        }
        target.setClearColor(0, 0, 0, 0);
        target.bindWrite(true);
        RenderSystem.clearColor(0, 0, 0, 0);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        savedSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        if (over) {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        } else {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        }
        return true;
    }

    /** Ends masked drawing: adds what was drawn onto the frame and puts the matrices back. */
    public static void end() {
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(savedProj, savedSorting);
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        main.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,
                over ? GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA : GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(-1, -1, 0).setUv(0, 0);
        b.addVertex(1, -1, 0).setUv(1, 0);
        b.addVertex(1, 1, 0).setUv(1, 1);
        b.addVertex(-1, 1, 0).setUv(0, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(savedProj, savedSorting);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
    }
}
