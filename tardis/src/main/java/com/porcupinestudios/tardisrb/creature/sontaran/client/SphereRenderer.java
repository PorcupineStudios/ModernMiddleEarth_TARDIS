package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.war.ScoutSphere;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Draws the scout sphere: a ball of pressed plates, each with a raised rim and a sunken middle, a hatch of plates that
 * swings down as a ramp, and a lit cabin inside. The mesh is worked out here; the texture is four plate tiles
 * ({@code tardis/tools/sontaran.py}).
 */
public final class SphereRenderer extends EntityRenderer<ScoutSphere> {
    private static final ResourceLocation TEXTURE = TardisRB.id("textures/entity/sontaran/sphere.png");
    private static final float RADIUS = 1.65f;
    private static final int ROWS = 11;
    private static final int COLUMNS = 18;
    /** The hatch: these rows (from the top) and columns either side of the front. */
    private static final int HATCH_TOP = 4;
    private static final int HATCH_BOTTOM = 8;
    private static final int HATCH_HALF = 2;
    private static final float DIMPLE = 0.055f;

    private enum Tile { PLATE, WORN, HATCH, CABIN }

    public SphereRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 1.6f;
    }

    @Override
    public void render(ScoutSphere sphere, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
            int light) {
        pose.pushPose();
        pose.translate(0, RADIUS - 0.08f, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-sphere.getYRot()));
        ScoutSphere.State state = sphere.state();
        if (state == ScoutSphere.State.FALLING) {
            pose.mulPose(Axis.XP.rotationDegrees((sphere.tickCount + partial) * 9));
        } else if (state == ScoutSphere.State.WRECK) {
            pose.mulPose(Axis.ZP.rotationDegrees(7));
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        float open = sphere.hatch(partial);
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                if (!hatch(row, col)) {
                    int h = (row * 31 + col * 17) * 2654435;
                    plate(pose, out, row, col, (h >>> 7) % 5 == 0 ? Tile.WORN : Tile.PLATE, light);
                }
            }
        }
        pose.pushPose(); // the hatch turns about its lower edge
        float hinge = Mth.PI * HATCH_BOTTOM / ROWS;
        float hy = Mth.cos(hinge) * RADIUS;
        float hz = Mth.sin(hinge) * RADIUS;
        pose.translate(0, hy, hz);
        pose.mulPose(Axis.XP.rotationDegrees(open * 118));
        pose.translate(0, -hy, -hz);
        for (int row = HATCH_TOP; row < HATCH_BOTTOM; row++) {
            for (int col = -HATCH_HALF; col < HATCH_HALF; col++) {
                plate(pose, out, row, Math.floorMod(col, COLUMNS), Tile.HATCH, light);
            }
        }
        pose.popPose();
        if (open > 0.01f) {
            cabin(pose, out, state == ScoutSphere.State.WRECK ? light : LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
        super.render(sphere, yaw, partial, pose, buffers, light);
    }

    private static boolean hatch(int row, int col) {
        int c = col >= COLUMNS / 2 ? col - COLUMNS : col;
        return row >= HATCH_TOP && row < HATCH_BOTTOM && c >= -HATCH_HALF && c < HATCH_HALF;
    }

    /** A point on the ball: row and column lines, column 0 at the front (+z). */
    private static Vector3f at(float row, float col, float radius) {
        float down = Mth.PI * row / ROWS;
        float round = Mth.TWO_PI * col / COLUMNS;
        return new Vector3f(Mth.sin(down) * Mth.sin(round), Mth.cos(down), Mth.sin(down) * Mth.cos(round)).mul(radius);
    }

    private static void plate(PoseStack pose, VertexConsumer out, int row, int col, Tile tile, int light) {
        float in = 0.17f;
        Vector3f[] rim = {at(row, col, RADIUS), at(row + 1, col, RADIUS), at(row + 1, col + 1, RADIUS),
                at(row, col + 1, RADIUS)};
        float deep = RADIUS - DIMPLE;
        Vector3f[] mid = {at(row + in, col + in, deep), at(row + 1 - in, col + in, deep),
                at(row + 1 - in, col + 1 - in, deep), at(row + in, col + 1 - in, deep)};
        float u = (tile.ordinal() % 2) * 0.5f;
        float v = (tile.ordinal() / 2) * 0.5f;
        float[][] outer = {{u, v}, {u, v + 0.5f}, {u + 0.5f, v + 0.5f}, {u + 0.5f, v}};
        float a = 0.5f * in;
        float[][] inner = {{u + a, v + a}, {u + a, v + 0.5f - a}, {u + 0.5f - a, v + 0.5f - a}, {u + 0.5f - a, v + a}};
        quad(pose, out, mid[0], mid[1], mid[2], mid[3], inner[0], inner[1], inner[2], inner[3], light);
        for (int i = 0; i < 4; i++) { // the pressed slopes from rim to middle catch the light differently
            int j = (i + 1) % 4;
            quad(pose, out, rim[i], rim[j], mid[j], mid[i], outer[i], outer[j], inner[j], inner[i], light);
        }
    }

    /** The cabin: the back half of a smaller ball seen through the hatch. */
    private static void cabin(PoseStack pose, VertexConsumer out, int light) {
        for (int row = 2; row < ROWS - 1; row++) {
            for (int col = 4; col < COLUMNS - 4; col++) {
                float r = RADIUS - 0.16f;
                quad(pose, out, at(row, col + 1, r), at(row + 1, col + 1, r), at(row + 1, col, r), at(row, col, r),
                        new float[] {0.5f, 0.5f}, new float[] {0.5f, 1}, new float[] {1, 1}, new float[] {1, 0.5f}, light);
            }
        }
    }

    private static void quad(PoseStack pose, VertexConsumer out, Vector3f a, Vector3f b, Vector3f c, Vector3f d,
            float[] ua, float[] ub, float[] uc, float[] ud, int light) {
        Vector3f n = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
        if (n.lengthSquared() < 1e-8f) {
            return;
        }
        n.normalize();
        PoseStack.Pose p = pose.last();
        Vector3f[] at = {a, b, c, d};
        float[][] uv = {ua, ub, uc, ud};
        for (int i = 0; i < 4; i++) {
            out.addVertex(p, at[i].x, at[i].y, at[i].z).setColor(255, 255, 255, 255).setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n.x, n.y, n.z);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(ScoutSphere sphere) {
        return TEXTURE;
    }
}
