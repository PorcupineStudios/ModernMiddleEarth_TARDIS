package com.porcupinestudios.stormlight.client.spren;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;

/** A {@link Brush} into the world: light through the glowing translucent type, hard things lit by the place, halos added. */
final class WorldBrush implements Brush {
    private static final RenderType SOLID = RenderType.entityCutoutNoCull(SprenClient.texture("white"));
    private static final RenderType LIGHT = RenderType.eyes(SprenClient.texture("light"));

    private final PoseStack.Pose pose;
    private final MultiBufferSource buffers;
    private final Vec3 eye;
    private final int light;
    private final double halo;

    /**
     * @param eye where it is seen from, in the space of {@code pose}
     * @param halo how bright its halos are: less by day, when they would only bleach what is behind
     */
    WorldBrush(PoseStack.Pose pose, MultiBufferSource buffers, Vec3 eye, int light, double halo) {
        this.pose = pose;
        this.buffers = buffers;
        this.eye = eye;
        this.light = light;
        this.halo = halo;
    }

    @Override
    public Vec3 eye() {
        return eye;
    }

    @Override
    public void soft(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
        put(buffers.getBuffer(SprenFigures.GLOW), a, b, c, d, ca, cb, cc, cd, LightTexture.FULL_BRIGHT, SoftShapes.UP);
    }

    @Override
    public void lit(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 out, int color) {
        put(buffers.getBuffer(SOLID), a, b, c, d, color, color, color, color, light, out);
    }

    @Override
    public void halo(Vec3 at, double size, int rgb, double bright) {
        Vec3 to = eye.subtract(at).normalize();
        Vec3 right = SoftShapes.square(to).scale(size);
        Vec3 up = to.cross(right);
        int color = 0xFF000000 | SprenWisps.scale(rgb, bright * halo);
        put(buffers.getBuffer(LIGHT), at.subtract(right).subtract(up), at.add(right).subtract(up), at.add(right).add(up),
                at.subtract(right).add(up), color, color, color, color, LightTexture.FULL_BRIGHT, SoftShapes.UP);
    }

    private void put(VertexConsumer to, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd, int light, Vec3 out) {
        SprenFigures.corner(pose, to, a, 0, 0, ca, light, out);
        SprenFigures.corner(pose, to, b, 1, 0, cb, light, out);
        SprenFigures.corner(pose, to, c, 1, 1, cc, light, out);
        SprenFigures.corner(pose, to, d, 0, 1, cd, light, out);
    }
}
