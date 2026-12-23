package com.porcupinestudios.tardisrb.creature.kantrofarri.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Supplier;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The dream dimension's sky, fog and light: whatever those of the place dreamt of are. */
final class DreamSky extends DimensionSpecialEffects {
    private final Supplier<DimensionType> like;

    DreamSky(Supplier<DimensionType> like) {
        super(OverworldEffects.CLOUD_LEVEL, true, SkyType.NORMAL, false, false);
        this.like = like;
    }

    private DimensionSpecialEffects real() {
        DimensionSpecialEffects e = forType(like.get());
        return e == this ? new OverworldEffects() : e;
    }

    /**
     * The real place's ambient light and lack of skylight: a dimension's type is fixed, so a dark or evenly lit world's
     * light is worked out again here, as {@link LightTexture} does it.
     */
    @Override
    public void adjustLightmapColors(ClientLevel level, float partial, float skyDarken, float flicker, float skyLight,
            int block, int sky, Vector3f colors) {
        DimensionType t = like.get();
        if (!real().forceBrightLightmap() && (t.ambientLight() != level.dimensionType().ambientLight()
                || t.hasSkyLight() != level.dimensionType().hasSkyLight())) {
            float s = LightTexture.getBrightness(t, t.hasSkyLight() ? sky : 0) * (skyDarken * 0.95F + 0.05F);
            float b = LightTexture.getBrightness(t, block) * flicker;
            colors.set(b, b * ((b * 0.6F + 0.4F) * 0.6F + 0.4F), b * (b * b * 0.6F + 0.4F));
            colors.add(new Vector3f(skyDarken, skyDarken, 1).lerp(new Vector3f(1, 1, 1), 0.35F).mul(s));
            colors.lerp(new Vector3f(0.75F, 0.75F, 0.75F), 0.04F);
        }
        real().adjustLightmapColors(level, partial, skyDarken, flicker, skyLight, block, sky, colors);
    }

    @Override
    public float[] getSunriseColor(float timeOfDay, float partial) {
        return real().getSunriseColor(timeOfDay, partial);
    }

    @Override
    public float getCloudHeight() {
        return real().getCloudHeight();
    }

    @Override
    public boolean hasGround() {
        return real().hasGround();
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 colour, float brightness) {
        return real().getBrightnessDependentFogColor(colour, brightness);
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return real().isFoggyAt(x, y);
    }

    @Override
    public SkyType skyType() {
        return real().skyType();
    }

    @Override
    public boolean forceBrightLightmap() {
        return real().forceBrightLightmap();
    }

    @Override
    public boolean constantAmbientLight() {
        return real().constantAmbientLight();
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partial, PoseStack stack, double x, double y,
            double z, Matrix4f view, Matrix4f projection) {
        return real().renderClouds(level, ticks, partial, stack, x, y, z, view, projection);
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partial, Matrix4f view, Camera camera,
            Matrix4f projection, boolean foggy, Runnable fog) {
        return real().renderSky(level, ticks, partial, view, camera, projection, foggy, fog);
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partial, LightTexture light, double x, double y,
            double z) {
        return real().renderSnowAndRain(level, ticks, partial, light, x, y, z);
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return real().tickRain(level, ticks, camera);
    }
}
