package com.porcupinestudios.stormlight.mixin;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps patches of the bead sea from vanishing when a shape rises. Vanilla re-sorts a chunk section's translucent faces
 * when the camera moves; if the section is being rebuilt just then, the order it uploads is the old mesh's and lands on
 * the new one. With fewer faces than before, the last of the order (the nearest faces) are never drawn, until the camera
 * moves again. An order of another length than the mesh is dropped: the rebuild brought its own.
 */
@Mixin(VertexBuffer.class)
public abstract class StaleSortMixin {
    @Shadow
    private int indexCount;
    @Shadow
    private VertexFormat.IndexType indexType;

    @Inject(method = "uploadIndexBuffer(Lcom/mojang/blaze3d/vertex/ByteBufferBuilder$Result;)V", at = @At("HEAD"),
            cancellable = true)
    private void stormlight$dropStaleOrder(ByteBufferBuilder.Result order, CallbackInfo ci) {
        if (indexType != null && order.byteBuffer().remaining() != indexCount * indexType.bytes) {
            order.close();
            ci.cancel();
        }
    }
}
