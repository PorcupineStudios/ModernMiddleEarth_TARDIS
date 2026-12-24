package com.porcupinestudios.stormlight.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.client.model.data.ModelData;

/** An object seen from the front, for its soul's shape to be painted with: read from the game's own block textures. */
final class SoulPicture {
    private static final Map<ResourceLocation, SoulPicture> PICTURES = new ConcurrentHashMap<>();
    /** The most blocks of a shape one picture of the object is stretched over. */
    private static final float MOST = 5;

    private final int width;
    private final int height;
    /** RGB, the top row first; -1 where the object has a hole. */
    private final int[] pixels;

    private SoulPicture(int width, int height, int[] pixels) {
        this.width = width;
        this.height = height;
        this.pixels = pixels;
    }

    static SoulPicture of(ResourceLocation object) {
        return PICTURES.computeIfAbsent(object, id -> draw(BuiltInRegistries.BLOCK.get(id)));
    }

    /** Textures have changed: draw them again. */
    static void forget() {
        PICTURES.clear();
    }

    /** The colour at a point of a shape {@code w} by {@code h} blocks, from its bottom left. */
    int at(float x, float y, int w, int h) {
        float u;
        float v;
        if (height > width) { // two blocks tall: one picture over the whole shape
            u = x / w;
            v = y / h;
        } else {
            float size = Math.min(w, h);
            size /= Math.max(1, Math.round(size / MOST)); // square pictures, whole ones along the short side
            u = x / size;
            v = y / size;
        }
        int px = Math.floorMod((int) Math.floor(u * width), width);
        int py = height - 1 - Math.floorMod((int) Math.floor(v * height), height);
        int c = pixels[py * width + px];
        return c >= 0 ? c : 0x1C1A3A; // a hole is filled with the sea's own dark glass
    }

    private static SoulPicture draw(Block block) {
        BlockState state = block.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            SoulPicture top = one(state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            SoulPicture bottom = one(state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
            if (top.width == bottom.width && top.height == bottom.height) {
                int[] both = java.util.Arrays.copyOf(top.pixels, top.pixels.length * 2);
                System.arraycopy(bottom.pixels, 0, both, top.pixels.length, bottom.pixels.length);
                return new SoulPicture(top.width, top.height * 2, both);
            }
        }
        return one(state);
    }

    /** The biggest face of the block's model, in the order front, back, any other side, top; else its particle texture. */
    private static SoulPicture one(BlockState state) {
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        TextureAtlasSprite sprite = null;
        for (Direction side : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP}) {
            for (Direction culled : new Direction[] {side, null}) {
                List<BakedQuad> quads = model.getQuads(state, culled, RandomSource.create(42), ModelData.EMPTY, null);
                for (BakedQuad q : quads) {
                    if (sprite == null && q.getDirection() == side) {
                        sprite = q.getSprite();
                    }
                }
            }
        }
        int tint = 0xFFFFFF;
        if (sprite == null) {
            sprite = model.getParticleIcon(ModelData.EMPTY);
            if (state.getRenderShape() == RenderShape.ENTITYBLOCK_ANIMATED) { // beds and the like: only planks to go by
                tint = state.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col;
            }
        }
        SpriteContents contents = sprite.contents();
        int w = contents.width();
        int h = contents.height();
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int abgr = contents.getOriginalImage().getPixelRGBA(x, y);
                int r = (abgr & 255) * (tint >> 16 & 255) / 255;
                int g = (abgr >> 8 & 255) * (tint >> 8 & 255) / 255;
                int b = (abgr >> 16 & 255) * (tint & 255) / 255;
                pixels[y * w + x] = (abgr >>> 24) < 32 ? -1 : r << 16 | g << 8 | b;
            }
        }
        return new SoulPicture(w, h, pixels);
    }
}
