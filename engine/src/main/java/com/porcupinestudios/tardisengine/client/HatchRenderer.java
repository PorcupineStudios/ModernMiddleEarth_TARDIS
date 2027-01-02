package com.porcupinestudios.tardisengine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.porcupinestudios.tardisengine.TardisEngine;
import com.porcupinestudios.tardisengine.block.HatchBlockEntity;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Gunk caked on the inside of a tank, seen while its hatch is open: the floor first, then up the walls. */
public final class HatchRenderer implements BlockEntityRenderer<HatchBlockEntity> {
    private static final RenderType GUNK = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(TardisEngine.MOD_ID, "textures/block/gunk.png"));
    private static final float OFF = 0.01f;

    public HatchRenderer(BlockEntityRendererProvider.Context c) {
    }

    @Override
    public void render(HatchBlockEntity b, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (b.gunk < 0.02f || b.cells.length == 0 || b.getLevel() == null || !b.getBlockState().getValue(BlockStateProperties.OPEN)) {
            return;
        }
        VertexConsumer v = buffers.getBuffer(GUNK);
        LongOpenHashSet cells = new LongOpenHashSet(b.cells);
        for (long c : b.cells) {
            BlockPos p = BlockPos.of(c);
            int l = LevelRenderer.getLightColor(b.getLevel(), p);
            pose.pushPose();
            pose.translate(p.getX() - b.getBlockPos().getX(), p.getY() - b.getBlockPos().getY(), p.getZ() - b.getBlockPos().getZ());
            for (Direction d : Direction.values()) {
                if (d == Direction.UP || cells.contains(p.relative(d).asLong())) {
                    continue;
                }
                float size = d == Direction.DOWN ? Math.min(1, b.gunk * 3) : Math.clamp(b.gunk * 1.5f - 0.2f, 0, 1);
                if (size > 0.05f) {
                    patch(pose.last(), v, d, size, l);
                }
            }
            pose.popPose();
        }
    }

    private static void patch(PoseStack.Pose at, VertexConsumer v, Direction d, float size, int light) {
        float a = 0.5f - size / 2;
        float z = 0.5f + size / 2;
        float[][] corners = {{a, a}, {z, a}, {z, z}, {a, z}};
        float plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 - OFF : OFF;
        for (float[] c : corners) {
            // on a wall it grows up from the floor
            float up = c[1] - a;
            float x = d.getAxis() == Direction.Axis.X ? plane : c[0];
            float y = d.getAxis() == Direction.Axis.Y ? plane : up;
            float zz = d.getAxis() == Direction.Axis.Z ? plane : d.getAxis() == Direction.Axis.X ? c[0] : c[1];
            v.addVertex(at, x, y, zz).setColor(-1).setUv(c[0], c[1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(at, -d.getStepX(), -d.getStepY(), -d.getStepZ());
        }
    }

    @Override
    public AABB getRenderBoundingBox(HatchBlockEntity b) {
        AABB box = new AABB(b.getBlockPos());
        for (long c : b.cells) {
            box = box.minmax(new AABB(BlockPos.of(c)));
        }
        return box.inflate(1);
    }
}
