package com.porcupinestudios.ringbearer.harness.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.ringbearer.harness.HarnessMod;
import com.porcupinestudios.ringbearer.harness.sail.SailBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * A sail's canvas (harness/docs/sails.md): a fore-and-aft sail streams aft from its mast, swung to the trim the
 * server sends and bellied to leeward as it fills; a square sail hangs across the ship from its yard, braced round by
 * half that. Two quads each side of white wool; no model, no animation system: cheap enough for a ship of sails.
 */
public class SailRenderer implements BlockEntityRenderer<SailBlockEntity> {
    private static final ResourceLocation WOOL = ResourceLocation.withDefaultNamespace("block/white_wool");

    public SailRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SailBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        Direction bow = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        boolean square = be.getBlockState().is(HarnessMod.SQUARE_SAIL.get());
        float trim = Mth.lerp(partialTick, be.clientTrimO, be.clientTrim);
        double fx = bow.getStepX();
        double fz = bow.getStepZ();
        double sx = -fz; // starboard
        double sz = fx;
        double a = Math.toRadians(square ? trim * 0.5 : trim);
        // the canvas's run from the mast: aft (fore-and-aft) or to starboard (square), swung by the trim
        double rx = square ? sx * Math.cos(a) + fx * Math.sin(a) : -fx * Math.cos(a) + sx * Math.sin(a);
        double rz = square ? sz * Math.cos(a) + fz * Math.sin(a) : -fz * Math.cos(a) + sz * Math.sin(a);
        // the belly: across the canvas, to leeward
        double lee = Math.signum(trim == 0 ? 1 : trim) * 0.14 * be.fill;
        double bx = -rz * lee;
        double bz = rx * lee;
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WOOL);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        var last = pose.last();
        float y0 = square ? 0.05f : 0.0f;
        float y1 = square ? 0.85f : 1.0f;
        double start = square ? -0.5 : 0.1; // a square sail spans either side of its mast
        double end = square ? 0.5 : 1.05;
        double mid = (start + end) / 2;
        double[][] pts = {
            {0.5 + rx * start, 0.5 + rz * start},
            {0.5 + rx * mid + bx, 0.5 + rz * mid + bz},
            {0.5 + rx * end, 0.5 + rz * end}};
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        float nx = (float) -rz;
        float nz = (float) rx;
        for (int k = 0; k < 2; k++) {
            double[] p = pts[k];
            double[] q = pts[k + 1];
            float ua = Mth.lerp(k / 2f, u0, u1);
            float ub = Mth.lerp((k + 1) / 2f, u0, u1);
            quad(vc, last, p, q, y0, y1, ua, ub, v0, v1, light, nx, nz);
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose last, double[] p, double[] q, float y0, float y1,
                             float ua, float ub, float v0, float v1, int light, float nx, float nz) {
        vc.addVertex(last, (float) p[0], y0, (float) p[1]).setColor(240, 235, 225, 255).setUv(ua, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, nx, 0, nz);
        vc.addVertex(last, (float) q[0], y0, (float) q[1]).setColor(240, 235, 225, 255).setUv(ub, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, nx, 0, nz);
        vc.addVertex(last, (float) q[0], y1, (float) q[1]).setColor(240, 235, 225, 255).setUv(ub, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, nx, 0, nz);
        vc.addVertex(last, (float) p[0], y1, (float) p[1]).setColor(240, 235, 225, 255).setUv(ua, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, nx, 0, nz);
    }
}
