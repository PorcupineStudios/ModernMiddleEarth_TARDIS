package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.gear.BlasterBolt;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** A blaster bolt: a white-hot core in an orange sheath, stretched along its flight. */
public final class BoltRenderer extends EntityRenderer<BlasterBolt> {
    private static final ResourceLocation NONE = TardisRB.id("textures/entity/sontaran/glow.png");

    public BoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(BlasterBolt bolt, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(0, bolt.getBbHeight() / 2, 0);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partial, bolt.yRotO, bolt.getYRot())));
        pose.mulPose(Axis.XP.rotationDegrees(-Mth.lerp(partial, bolt.xRotO, bolt.getXRot())));
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        beam(out, m, 0.025f, 0.55f, 255, 236, 200, 255);
        beam(out, m, 0.06f, 0.7f, 255, 120, 40, 110);
        beam(out, m, 0.11f, 0.85f, 255, 70, 20, 45);
        pose.popPose();
        super.render(bolt, yaw, partial, pose, buffers, light);
    }

    private static void beam(VertexConsumer out, Matrix4f m, float r, float half, int red, int green, int blue, int a) {
        float[][] c = {{-r, -r}, {r, -r}, {r, r}, {-r, r}};
        for (int i = 0; i < 4; i++) {
            float[] p = c[i];
            float[] q = c[(i + 1) % 4];
            out.addVertex(m, p[0], p[1], -half).setColor(red, green, blue, a);
            out.addVertex(m, p[0], p[1], half).setColor(red, green, blue, a);
            out.addVertex(m, q[0], q[1], half).setColor(red, green, blue, a);
            out.addVertex(m, q[0], q[1], -half).setColor(red, green, blue, a);
        }
        for (float z : new float[] {-half, half}) {
            for (int i = 0; i < 4; i++) {
                float[] p = c[z < 0 ? i : 3 - i];
                out.addVertex(m, p[0], p[1], z).setColor(red, green, blue, a);
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(BlasterBolt bolt) {
        return NONE;
    }
}
