package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import com.porcupinestudios.ringbearer.api.variant.VariantMark;
import java.util.Optional;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;

/** Draws a variant's 3D parts on the head of a marked mob. Added to every living entity renderer. */
final class VariantPartsLayer<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
    VariantPartsLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        VariantMark mark = MobVariants.get(entity);
        if (mark.isNone() || entity.isInvisible()) {
            return;
        }
        M model = getParentModel();
        if (model instanceof AgeableListModel<?> && model.young) {
            return; // baby heads are scaled inside the model's own render
        }
        var recipe = VariantSkins.recipe(mark.variant());
        if (recipe.isEmpty()) {
            return;
        }
        Optional<ModelHeads.Head> head = ModelHeads.find(model);
        if (head.isEmpty() || head.get().chain().isEmpty() || !head.get().part().visible) {
            return;
        }
        Optional<float[]> box = ModelHeads.box(head.get().part());
        if (box.isEmpty()) {
            return;
        }
        VariantParts.Built parts = VariantParts.get(mark.variant(), recipe.get(), box.get());
        if (parts == null) {
            return;
        }
        pose.pushPose();
        for (ModelPart p : head.get().chain()) {
            p.translateAndRotate(pose);
        }
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0);
        parts.model().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(parts.texture())), light, overlay);
        pose.popPose();
    }
}
