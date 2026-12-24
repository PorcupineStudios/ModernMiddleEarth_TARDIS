package com.porcupinestudios.stormlight.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.porcupinestudios.ringbearer.api.client.IrisCompat;
import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

/**
 * Shadesmar's sky ({@code stormlight_archive:shadesmar}, the dimension type's {@code effects}): black, with one small,
 * far sun that never moves and long thin clouds that all point to it (canon: The Way of Kings and Oathbringer). Drawn by
 * the shader {@code shadesmar_sky}. Under a shader pack, and if the shader can't load, it is the End's sky.
 */
public final class ShadesmarSky extends DimensionSpecialEffects {
    public static final ResourceLocation ID = StormlightArchive.id("shadesmar");
    /** Towards the sun: it stands low, so the sea has a road of light on it. */
    static final Vector3f SUN = new Vector3f(-0.80f, 0.36f, -0.48f).normalize();
    @Nullable
    static ShaderInstance shader;

    private ShadesmarSky() {
        super(Float.NaN, false, SkyType.END, true, false);
    }

    static void register(RegisterDimensionSpecialEffectsEvent e) {
        e.register(ID, new ShadesmarSky());
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 colour, float brightness) {
        return colour.scale(0.62);
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view, Camera camera,
            Matrix4f projection, boolean foggy, Runnable setupFog) {
        ShaderInstance s = shader;
        if (s == null || foggy || IrisCompat.shaderPackInUse()) {
            return foggy;
        }
        float[] fog = RenderSystem.getShaderFogColor();
        s.safeGetUniform("Horizon").set(fog[0], fog[1], fog[2]);
        s.safeGetUniform("SunDir").set(SUN);
        s.safeGetUniform("Time").set(BeadSurface.seconds(level, partialTick));
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.setShader(() -> s);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        for (int axis = 0; axis < 3; axis++) { // a box round the eye
            for (int sign = -100; sign <= 100; sign += 200) {
                for (int k = 0; k < 4; k++) {
                    float u = k == 0 || k == 3 ? -100 : 100;
                    float v = k < 2 ? -100 : 100;
                    b.addVertex(axis == 0 ? sign : u, axis == 1 ? sign : axis == 0 ? u : v, axis == 2 ? sign : v);
                }
            }
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        return true;
    }
}
