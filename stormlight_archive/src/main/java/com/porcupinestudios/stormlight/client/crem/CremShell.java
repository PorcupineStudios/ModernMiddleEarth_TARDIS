package com.porcupinestudios.stormlight.client.crem;

import com.porcupinestudios.stormlight.StormlightArchive;
import com.porcupinestudios.stormlight.weather.crem.CremCoat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.ints.Int2ShortMap;
import it.unimi.dsi.fastutil.ints.Int2ShortOpenHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.AddSectionGeometryEvent;
import net.neoforged.neoforge.client.model.lighting.QuadLighter;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;

/**
 * One section's soft crem, baked into its mesh. A coated face gets a sheet over the block's outline boxes: up to level 6
 * flat patches (the textures {@code crem_coat/1-6} are one noise cut at rising heights, eight blocks across and laid by
 * world position, so patches run on from block to block and spread as the level climbs), from 7 a full sheet standing
 * 1, 2, then 3 pixels off the block, its edges closed where the block beside isn't coated as thickly.
 */
final class CremShell {
    /** Patch textures; the full sheet comes after them. */
    private static final int PATCHES = 6;
    /** The textures span this many blocks. */
    private static final int SPAN = 8;
    /** More boxes than this and a shape is coated as its bounding box. */
    private static final int MAX_BOXES = 6;
    private static final float FLAT = 0.004f;

    private final BlockPos origin;
    private final Int2ShortOpenHashMap[] coats;

    /** @param coats this chunk's coat, then those west, east, north and south */
    CremShell(BlockPos origin, Int2ShortOpenHashMap[] coats) {
        this.origin = origin;
        this.coats = coats;
    }

    static float thickness(int level) {
        return level <= PATCHES ? FLAT : (1 + (level - PATCHES - 1) / 3) / 16f;
    }

    private short coat(int x, int y, int z) {
        int dx = (x >> 4) - (origin.getX() >> 4);
        int dz = (z >> 4) - (origin.getZ() >> 4);
        int i = dx < 0 ? 1 : dx > 0 ? 2 : dz < 0 ? 3 : dz > 0 ? 4 : 0;
        return coats[i].get(CremCoat.key(x, y, z));
    }

    void render(AddSectionGeometryEvent.SectionRenderingContext context) {
        BlockAndTintGetter region = context.getRegion();
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        VertexConsumer out = context.getOrCreateChunkBuffer(RenderType.cutout());
        QuadLighter lighter = context.getQuadLighter(Minecraft.useAmbientOcclusion());
        PoseStack pose = context.getPoseStack();
        for (Int2ShortMap.Entry e : coats[0].int2ShortEntrySet()) {
            int y = CremCoat.keyY(e.getIntKey());
            int level = CremCoat.level(e.getShortValue());
            if (y >> 4 != origin.getY() >> 4 || level == 0) {
                continue;
            }
            BlockPos pos = new BlockPos(origin.getX() + (e.getIntKey() & 15), y, origin.getZ() + (e.getIntKey() >> 4 & 15));
            BlockState state = region.getBlockState(pos);
            if (state.isAir()) {
                continue; // just broken: the server's word is on its way
            }
            VoxelShape shape = state.getShape(region, pos);
            if (shape.isEmpty()) {
                continue;
            }
            List<AABB> boxes = shape.toAabbs();
            if (boxes.size() > MAX_BOXES) {
                boxes = List.of(shape.bounds());
            }
            TextureAtlasSprite sprite = atlas.apply(StormlightArchive.id("block/crem_coat/"
                    + (level <= PATCHES ? String.valueOf(level) : "full")));
            lighter.setup(region, pos, state);
            pose.pushPose();
            pose.translate(pos.getX() - origin.getX(), y - origin.getY(), pos.getZ() - origin.getZ());
            for (AABB box : boxes) {
                box(region, pos, e.getShortValue(), box, sprite, quad -> lighter.process(out, pose.last(), quad,
                        OverlayTexture.NO_OVERLAY));
            }
            pose.popPose();
        }
        lighter.reset();
    }

    private void box(BlockAndTintGetter region, BlockPos pos, short coat, AABB box, TextureAtlasSprite sprite,
            java.util.function.Consumer<net.minecraft.client.renderer.block.model.BakedQuad> out) {
        float t = thickness(CremCoat.level(coat));
        float[] min = {(float) box.minX, (float) box.minY, (float) box.minZ};
        float[] max = {(float) box.maxX, (float) box.maxY, (float) box.maxZ};
        for (Direction face : Direction.values()) {
            if (!CremCoat.coats(coat, face)) {
                continue;
            }
            if (atEdge(min, max, face) && region.getBlockState(pos.relative(face)).isSolidRender(region, pos.relative(face))) {
                continue; // built over since
            }
            float[] lo = min.clone();
            float[] hi = max.clone();
            int axis = face.getAxis().ordinal();
            boolean up = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            for (Direction side : Direction.values()) {
                if (side.getAxis() == face.getAxis()) {
                    continue;
                }
                if (CremCoat.coats(coat, side)) { // meets the sheet round the corner
                    if (side.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
                        hi[side.getAxis().ordinal()] += t;
                    } else {
                        lo[side.getAxis().ordinal()] -= t;
                    }
                }
            }
            if (up) {
                lo[axis] = hi[axis] = max[axis] + t;
            } else {
                lo[axis] = hi[axis] = min[axis] - t;
            }
            quad(pos, face, face, lo, hi, sprite, out);
            if (t <= FLAT) {
                continue;
            }
            for (Direction side : Direction.values()) { // the sheet's edges
                if (side.getAxis() == face.getAxis() || CremCoat.coats(coat, side)) {
                    continue;
                }
                if (atEdge(min, max, side)) {
                    BlockPos next = pos.relative(side);
                    short beside = coat(next.getX(), next.getY(), next.getZ());
                    if (CremCoat.coats(beside, face) && thickness(CremCoat.level(beside)) >= t
                            || region.getBlockState(next).isSolidRender(region, next)
                            && !CremCoat.coats(beside, face)
                            && region.getBlockState(next.relative(face)).isSolidRender(region, next.relative(face))) {
                        continue;
                    }
                }
                float[] a = lo.clone();
                float[] b = hi.clone();
                int s = side.getAxis().ordinal();
                a[s] = b[s] = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? hi[s] : lo[s];
                if (up) {
                    a[axis] = max[axis];
                } else {
                    b[axis] = min[axis];
                }
                quad(pos, side, face, a, b, sprite, out); // lit as the sheet: beside it is the next block, dark
            }
        }
    }

    private static boolean atEdge(float[] min, float[] max, Direction d) {
        int a = d.getAxis().ordinal();
        return d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? max[a] > 0.999f : min[a] < 0.001f;
    }

    /** A flat rectangle from {@code lo} to {@code hi} facing {@code face}, lit as {@code lit}, textured by world position. */
    private static void quad(BlockPos pos, Direction face, Direction lit, float[] lo, float[] hi, TextureAtlasSprite sprite,
            java.util.function.Consumer<net.minecraft.client.renderer.block.model.BakedQuad> out) {
        int n = face.getAxis().ordinal();
        int u = n == 0 ? 2 : 0;  // the texture runs along z on east and west faces, else along x
        int v = n == 1 ? 2 : 1;  // and up the sides, else along z
        int[] at = {pos.getX(), pos.getY(), pos.getZ()};
        // the corners, counter-clockwise seen from outside
        boolean flip = switch (face) {
            case UP, WEST, SOUTH -> false;
            default -> true;
        };
        // (u, v) corners that wind counter-clockwise for UP (x, z), WEST (z, y) and SOUTH (x, y)
        float[][] corners = n == 1
                ? new float[][] {{lo[u], lo[v]}, {lo[u], hi[v]}, {hi[u], hi[v]}, {hi[u], lo[v]}}
                : new float[][] {{lo[u], hi[v]}, {lo[u], lo[v]}, {hi[u], lo[v]}, {hi[u], hi[v]}};
        QuadBakingVertexConsumer baker = new QuadBakingVertexConsumer();
        baker.setDirection(face);
        baker.setSprite(sprite);
        baker.setShade(true);
        baker.setHasAmbientOcclusion(true);
        for (int i = 0; i < 4; i++) {
            float[] c = corners[flip ? 3 - i : i];
            float[] p = new float[3];
            p[n] = lo[n];
            p[u] = c[0];
            p[v] = c[1];
            // the block's cell of the texture, held inside it where a sheet reaches past the block
            float tu = (Math.floorMod(at[u], SPAN) + Math.clamp(c[0], 0f, 1f)) / SPAN;
            float tv = (Math.floorMod(at[v], SPAN) + Math.clamp(c[1], 0f, 1f)) / SPAN;
            baker.addVertex(p[0], p[1], p[2]).setColor(255, 255, 255, 255).setUv(sprite.getU(tu), sprite.getV(tv))
                    .setUv2(0, 0).setNormal(lit.getStepX(), lit.getStepY(), lit.getStepZ());
        }
        out.accept(baker.bakeQuad());
    }
}
