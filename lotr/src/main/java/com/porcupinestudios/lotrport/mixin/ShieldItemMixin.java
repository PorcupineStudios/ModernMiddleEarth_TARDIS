package com.porcupinestudios.lotrport.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.porcupinestudios.lotrport.client.ShieldDesigns;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A vanilla shield with a LOTR design stamped on it (shield screen) draws that design instead of its banner. */
@Mixin(BlockEntityWithoutLevelRenderer.class)
public abstract class ShieldItemMixin {
    @Inject(method = "renderByItem", at = @At("HEAD"), cancellable = true)
    private void lotr_port$shieldDesign(ItemStack stack, ItemDisplayContext context, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, CallbackInfo ci) {
        if (stack.is(Items.SHIELD) && ShieldDesigns.renderItem(stack, pose, buffers, light, overlay)) {
            ci.cancel();
        }
    }
}
