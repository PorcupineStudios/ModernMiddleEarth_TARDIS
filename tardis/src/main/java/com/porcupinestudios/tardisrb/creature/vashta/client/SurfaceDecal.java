package com.porcupinestudios.tardisrb.creature.vashta.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Draws something flat onto the ground as it really is: steps, slabs and paths included, and up the sides of what
 * stands in it. Each exposed face near {@code centre} is cut in small squares, and a {@link Paint} says how dark each
 * corner is and where on the texture it lies. Plain textured quads, so shader packs treat it like a vanilla shadow.
 */
final class SurfaceDecal {
    /** What the decal is at an offset from the centre. */
    interface Paint {
        /** 0 (nothing) to 1. */
        float alpha(double dx, double dy, double dz);

        float u(double dx, double dz);

        float v(double dx, double dz);
    }

    private static final double LIFT = 0.008;

    private SurfaceDecal() {}

    /**
     * @param pose at {@code centre}
     * @param reach blocks round the centre that can be painted
     * @param up blocks above and below the centre
     * @param cuts squares per block edge
     */
    static void draw(PoseStack.Pose pose, VertexConsumer out, Level level, Vec3 centre, double reach, double up,
            int cuts, Paint paint) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        int x0 = Mth.floor(centre.x - reach), x1 = Mth.floor(centre.x + reach);
        int z0 = Mth.floor(centre.z - reach), z1 = Mth.floor(centre.z + reach);
        int y0 = Mth.floor(centre.y - up - 0.01), y1 = Mth.floor(centre.y + up);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    BlockState state = level.getBlockState(at.set(x, y, z));
                    if (state.isAir()) {
                        continue;
                    }
                    VoxelShape shape = state.getCollisionShape(level, at);
                    if (shape.isEmpty()) {
                        continue;
                    }
                    AABB b = shape.bounds().move(x - centre.x, y - centre.y, z - centre.z);
                    boolean covered = level.getBlockState(next.set(x, y + 1, z)).isSolidRender(level, next)
                            && b.maxY >= y + 1 - centre.y - 1e-4;
                    if (!covered) {
                        for (int i = 0; i < cuts; i++) {
                            for (int k = 0; k < cuts; k++) {
                                double ax = Mth.lerp(i / (double) cuts, b.minX, b.maxX);
                                double bx = Mth.lerp((i + 1) / (double) cuts, b.minX, b.maxX);
                                double az = Mth.lerp(k / (double) cuts, b.minZ, b.maxZ);
                                double bz = Mth.lerp((k + 1) / (double) cuts, b.minZ, b.maxZ);
                                double h = b.maxY + LIFT;
                                quad(pose, out, paint, ax, h, az, ax, h, bz, bx, h, bz, bx, h, az, 0, 1, 0);
                            }
                        }
                    }
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        if (!level.getBlockState(next.setWithOffset(at, d)).isSolidRender(level, next)) {
                            side(pose, out, paint, b, d, cuts);
                        }
                    }
                }
            }
        }
    }

    private static void side(PoseStack.Pose pose, VertexConsumer out, Paint paint, AABB b, Direction d, int cuts) {
        boolean alongX = d.getAxis() == Direction.Axis.Z;
        double fixed = switch (d) {
            case NORTH -> b.minZ - LIFT;
            case SOUTH -> b.maxZ + LIFT;
            case WEST -> b.minX - LIFT;
            default -> b.maxX + LIFT;
        };
        // which way round the corners go, so that the face looks outward
        boolean flip = d == Direction.NORTH || d == Direction.EAST;
        for (int i = 0; i < cuts; i++) {
            double s = i / (double) cuts, e = (i + 1) / (double) cuts;
            double from = flip ? e : s, to = flip ? s : e;
            double a = alongX ? Mth.lerp(from, b.minX, b.maxX) : Mth.lerp(from, b.minZ, b.maxZ);
            double c = alongX ? Mth.lerp(to, b.minX, b.maxX) : Mth.lerp(to, b.minZ, b.maxZ);
            for (int j = 0; j < cuts; j++) {
                double lo = Mth.lerp(j / (double) cuts, b.minY, b.maxY);
                double hi = Mth.lerp((j + 1) / (double) cuts, b.minY, b.maxY);
                double xa = alongX ? a : fixed, xc = alongX ? c : fixed;
                double za = alongX ? fixed : a, zc = alongX ? fixed : c;
                quad(pose, out, paint, xa, hi, za, xa, lo, za, xc, lo, zc, xc, hi, zc, d.getStepX(), 0, d.getStepZ());
            }
        }
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out, Paint paint, double x1, double y1, double z1,
            double x2, double y2, double z2, double x3, double y3, double z3, double x4, double y4, double z4,
            float nx, float ny, float nz) {
        float a1 = paint.alpha(x1, y1, z1), a2 = paint.alpha(x2, y2, z2);
        float a3 = paint.alpha(x3, y3, z3), a4 = paint.alpha(x4, y4, z4);
        if (a1 <= 0.01F && a2 <= 0.01F && a3 <= 0.01F && a4 <= 0.01F) {
            return;
        }
        vertex(pose, out, paint, x1, y1, z1, a1, nx, ny, nz);
        vertex(pose, out, paint, x2, y2, z2, a2, nx, ny, nz);
        vertex(pose, out, paint, x3, y3, z3, a3, nx, ny, nz);
        vertex(pose, out, paint, x4, y4, z4, a4, nx, ny, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Paint paint, double x, double y, double z,
            float alpha, float nx, float ny, float nz) {
        out.addVertex(pose, (float) x, (float) y, (float) z)
                .setColor(FastColor.ARGB32.color(Mth.clamp((int) (alpha * 255), 0, 255), 255, 255, 255))
                .setUv(paint.u(x, z), paint.v(x, z)).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, nx, ny, nz);
    }
}
