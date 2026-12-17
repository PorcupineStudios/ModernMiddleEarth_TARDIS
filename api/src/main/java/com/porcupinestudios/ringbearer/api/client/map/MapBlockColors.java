package com.porcupinestudios.ringbearer.api.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * A block's colour seen from above, as Xaero's maps do: the average of its top face's texture (the model's own, so
 * any mod's blocks and resource packs come out right), tinted like the game tints it (grass and leaves by biome).
 * The texture average is cached per block state; tints are asked for each column. Main thread only.
 */
public final class MapBlockColors {
    private record Top(int argb, int tintIndex) {
    }

    private static final Map<BlockState, Top> CACHE = new ConcurrentHashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private MapBlockColors() {}

    /** Forget the cache (resource reload). */
    public static void clear() {
        CACHE.clear();
    }

    /** ARGB of the block's top at a place, 0 if it shows nothing from above. */
    public static int color(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        Top top = CACHE.computeIfAbsent(state, MapBlockColors::top);
        int c = top.argb();
        if (c == 0) {
            return 0;
        }
        if (top.tintIndex() >= 0) {
            int tint = Minecraft.getInstance().getBlockColors().getColor(state, level, pos, top.tintIndex());
            if (tint != -1) {
                c = multiply(c, tint);
            }
        }
        return c;
    }

    private static Top top(BlockState state) {
        try {
            BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getBlockModel(state);
            RANDOM.setSeed(42);
            List<BakedQuad> quads = model.getQuads(state, Direction.UP, RANDOM, ModelData.EMPTY, null);
            if (quads.isEmpty()) {
                RANDOM.setSeed(42);
                quads = model.getQuads(state, null, RANDOM, ModelData.EMPTY, null);
            }
            TextureAtlasSprite sprite = quads.isEmpty() ? model.getParticleIcon(ModelData.EMPTY) : quads.get(0).getSprite();
            int tint = quads.isEmpty() || !quads.get(0).isTinted() ? -1 : quads.get(0).getTintIndex();
            int avg = average(sprite.contents());
            if (avg == 0) {
                avg = 0xFF000000 | state.getMapColor(null, BlockPos.ZERO).col;
            }
            return new Top(avg, tint);
        } catch (RuntimeException e) {
            // a model that can't be asked without a level: the vanilla map colour
            try {
                return new Top(0xFF000000 | state.getMapColor(null, BlockPos.ZERO).col, -1);
            } catch (RuntimeException e2) {
                return new Top(0xFF808080, -1);
            }
        }
    }

    /** Average colour of the first frame's visible pixels, 0 if none. */
    static int average(SpriteContents contents) {
        NativeImage img = contents.getOriginalImage();
        int w = Math.min(contents.width(), img.getWidth());
        int h = Math.min(contents.height(), img.getHeight());
        long r = 0;
        long g = 0;
        long b = 0;
        long n = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int abgr = img.getPixelRGBA(x, y);
                int a = abgr >>> 24;
                if (a < 32) {
                    continue;
                }
                r += abgr & 0xFF;
                g += (abgr >> 8) & 0xFF;
                b += (abgr >> 16) & 0xFF;
                n++;
            }
        }
        if (n == 0) {
            return 0;
        }
        return 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    static int multiply(int argb, int rgb) {
        int r = ((argb >> 16) & 0xFF) * ((rgb >> 16) & 0xFF) / 255;
        int g = ((argb >> 8) & 0xFF) * ((rgb >> 8) & 0xFF) / 255;
        int b = (argb & 0xFF) * (rgb & 0xFF) / 255;
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }
}
