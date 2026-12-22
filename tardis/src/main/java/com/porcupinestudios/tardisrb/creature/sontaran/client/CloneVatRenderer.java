package com.porcupinestudios.tardisrb.creature.sontaran.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlock;
import com.porcupinestudios.tardisrb.creature.sontaran.vat.CloneVatBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/** The clone in the tank, curled and pale at first, and the green fluid round it with bubbles rising. */
public final class CloneVatRenderer implements BlockEntityRenderer<CloneVatBlockEntity> {
    private static final ResourceLocation FLUID = TardisRB.id("textures/entity/sontaran/vat_fluid.png");
    private static final float R = 0.36f;
    private static final float LOW = 0.34f;
    private static final float HIGH = 1.7f;
    private final SontaranModel model;

    public CloneVatRenderer(BlockEntityRendererProvider.Context context) {
        model = new SontaranModel(context.bakeLayer(SontaranModel.LAYER));
    }

    @Override
    public void render(CloneVatBlockEntity vat, float partial, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay) {
        float growth = vat.growth(partial);
        float time = vat.getLevel() == null ? 0 : vat.getLevel().getGameTime() % 24000 + partial;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-vat.getBlockState().getValue(CloneVatBlock.FACING).toYRot()));
        if (growth >= 0) {
            clone(vat, growth, time, pose, buffers, Math.max(light, LightTexture.pack(8, 0)));
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(FLUID));
        fluid(pose, out, growth >= 0 ? HIGH : LOW + 0.18f, time, growth >= 0 ? LightTexture.FULL_BRIGHT : light);
        pose.popPose();
    }

    private void clone(CloneVatBlockEntity vat, float growth, float time, PoseStack pose, MultiBufferSource buffers,
            int light) {
        float size = Mth.lerp(growth, 0.16f, 0.72f);
        pose.pushPose();
        pose.translate(0, Mth.lerp(growth, 0.95f, LOW + 0.04f) + Mth.sin(time * 0.06f) * 0.025f, 0);
        pose.mulPose(Axis.YP.rotationDegrees(180 + Mth.sin(time * 0.021f) * 12 * (1.3f - growth)));
        pose.scale(-size, -size, size);
        pose.translate(0, -1.501f, 0);
        model.poseClone(growth, time);
        // the skin gets its colour as it grows
        int c = (int) Mth.lerp(growth, 150, 255);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TardisRB.id(
                "textures/entity/sontaran/" + vat.look() + ".png"))), light, OverlayTexture.NO_OVERLAY,
                FastColor.ARGB32.color(255, c, 255, c));
        pose.popPose();
    }

    private static void fluid(PoseStack pose, VertexConsumer out, float top, float time, int light) {
        float v = -time * 0.004f;
        float tall = (top - LOW) * 0.55f;
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(90 * i));
            PoseStack.Pose p = pose.last();
            float u = i * 0.25f;
            vertex(p, out, -R, LOW, R, u, v + tall, light, 0, 1);
            vertex(p, out, R, LOW, R, u + 0.25f, v + tall, light, 0, 1);
            vertex(p, out, R, top, R, u + 0.25f, v, light, 0, 1);
            vertex(p, out, -R, top, R, u, v, light, 0, 1);
            pose.popPose();
        }
        PoseStack.Pose p = pose.last();
        vertex(p, out, -R, top, R, 0, 0, light, 1, 0);
        vertex(p, out, R, top, R, 0.25f, 0, light, 1, 0);
        vertex(p, out, R, top, -R, 0.25f, 0.25f, light, 1, 0);
        vertex(p, out, -R, top, -R, 0, 0.25f, light, 1, 0);
    }

    private static void vertex(PoseStack.Pose p, VertexConsumer out, float x, float y, float z, float u, float v,
            int light, float ny, float nz) {
        out.addVertex(p, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(p, 0, ny, nz);
    }

    @Override
    public AABB getRenderBoundingBox(CloneVatBlockEntity vat) {
        return AABB.encapsulatingFullBlocks(((BlockEntity) vat).getBlockPos(), vat.getBlockPos().above());
    }
}
