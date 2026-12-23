package com.porcupinestudios.tardisrb.creature.angel.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.porcupinestudios.tardisrb.creature.angel.AngelStatueBlock;
import com.porcupinestudios.tardisrb.creature.angel.AngelStatueBlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.AABB;

/** Draws a statue exactly as {@link AngelRenderer} draws an angel: from the look of it nobody can tell. */
final class AngelStatueRenderer implements BlockEntityRenderer<AngelStatueBlockEntity> {
    private final AngelModel model;

    AngelStatueRenderer(BlockEntityRendererProvider.Context context) {
        model = new AngelModel(context.bakeLayer(AngelRenderer.LAYER));
    }

    @Override
    public void render(AngelStatueBlockEntity s, float partialTick, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - RotationSegment.convertToDegrees(s.getBlockState()
                .getValue(AngelStatueBlock.ROTATION))));
        pose.scale(-0.5F, -0.5F, 0.5F);
        pose.translate(0, -1.501F, 0);
        model.stand(s.angelPose());
        // lit as a creature is, by the light at its head
        int at = s.getLevel() == null ? light : LevelRenderer.getLightColor(s.getLevel(), s.getBlockPos().above());
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(AngelRenderer.skin(s.wear()))), at,
                OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(AngelStatueBlockEntity s) {
        return new AABB(s.getBlockPos()).inflate(1, 0, 1).expandTowards(0, 1.5, 0);
    }
}
