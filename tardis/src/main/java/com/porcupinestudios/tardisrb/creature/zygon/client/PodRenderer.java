package com.porcupinestudios.tardisrb.creature.zygon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.porcupinestudios.ringbearer.api.disguise.Puppets;
import com.porcupinestudios.tardisrb.creature.zygon.SpecimenPodBlock;
import com.porcupinestudios.tardisrb.creature.zygon.SpecimenPodBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/** Whoever is asleep in a pod, drawn by their own renderer behind the amber, swaying a little, shrunk to fit. */
public class PodRenderer implements BlockEntityRenderer<SpecimenPodBlockEntity> {
    private static final float TALL = 1.42f;
    private static final float WIDE = 0.5f;

    public PodRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SpecimenPodBlockEntity pod, float partial, PoseStack pose, MultiBufferSource buffers, int light,
            int overlay) {
        if (pod.look().isNone() || pod.getLevel() == null) {
            return;
        }
        if (pod.drawn == null) {
            LivingEntity made = Puppets.make(pod.getLevel(), pod.look());
            pod.drawn = made == null ? pod : made; // the pod itself: nothing to draw, don't try again
        }
        if (!(pod.drawn instanceof LivingEntity sleeper)) {
            return;
        }
        float fit = Math.min(1, Math.min(TALL / sleeper.getBbHeight(), WIDE / sleeper.getBbWidth()));
        float time = (pod.getLevel().getGameTime() % 24000) + partial + pod.getBlockPos().hashCode() % 100;
        float yaw = pod.getBlockState().getValue(SpecimenPodBlock.FACING).toYRot();
        sleeper.setYRot(0);
        sleeper.yBodyRot = sleeper.yBodyRotO = 0;
        sleeper.yHeadRot = sleeper.yHeadRotO = Mth.sin(time * 0.013f) * 6;
        sleeper.setXRot(24);
        sleeper.xRotO = 24;
        pose.pushPose();
        pose.translate(0.5, 0.16 + Mth.sin(time * 0.03f) * 0.02, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.021f) * 1.5f));
        pose.scale(fit, fit, fit);
        Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(sleeper)
                .render(sleeper, 0, 0, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(SpecimenPodBlockEntity pod) {
        return new AABB(pod.getBlockPos()).expandTowards(0, 1, 0);
    }
}
