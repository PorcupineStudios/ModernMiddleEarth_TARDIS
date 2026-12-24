package com.porcupinestudios.ringbearer.api.client.variant;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.ringbearer.api.variant.MobVariants;
import java.util.Optional;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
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
        if (MobVariants.get(entity).isNone() || entity.isInvisible()) {
            return;
        }
        M model = getParentModel();
        Optional<ModelHeads.Head> head = ModelHeads.find(model);
        if (head.isEmpty() || head.get().skull() == null || !head.get().part().visible) {
            return;
        }
        VariantParts.Built parts = VariantParts.of(entity, head.get().skull());
        if (parts != null) {
            head.get().at(model, pose, () -> parts.draw(entity, pose, buffers, light));
        }
    }
}
