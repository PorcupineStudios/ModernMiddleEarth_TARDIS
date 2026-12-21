package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A border watch post ({@code stormlight_archive:watch_post}; docs/plans/roshar-regions/misted.md). Canon (Wind and
 * Truth 19-20, via Coppermind): Shinovar's northern border is guarded, with Shin archers shooting at anyone who comes
 * near; the Shin hold stone sacred and won't walk on it. Ours: a wooden tower on four posts, all timber so no one
 * treads stone up there, a platform with a rail round it, a roof on its corner posts, a ladder up the north side and a
 * signal fire in a corner. Blocks and height from the feature's JSON.
 */
public class WatchPostFeature extends Feature<WatchPostFeature.Config> {
    public record Config(BlockState post, BlockState floor, BlockState rail, BlockState roof, BlockState ladder,
            BlockState fire, int minHeight, int maxHeight) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("post").forGetter(Config::post),
                BlockState.CODEC.fieldOf("floor").forGetter(Config::floor),
                BlockState.CODEC.fieldOf("rail").forGetter(Config::rail),
                BlockState.CODEC.fieldOf("roof").forGetter(Config::roof),
                BlockState.CODEC.fieldOf("ladder").forGetter(Config::ladder),
                BlockState.CODEC.fieldOf("fire").forGetter(Config::fire),
                Codec.intRange(3, 16).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(3, 16).fieldOf("max_height").forGetter(Config::maxHeight)).apply(i, Config::new));
    }

    public WatchPostFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        int y = FeatureSurface.height(level, o.getX(), o.getZ());
        BlockPos base = new BlockPos(o.getX(), y, o.getZ());
        for (int dx = 0; dx <= 3; dx += 3) {
            for (int dz = 0; dz <= 3; dz += 3) {
                if (!level.getBlockState(base.offset(dx, -1, dz)).isFaceSturdy(level, base.offset(dx, -1, dz), Direction.UP)) {
                    return false;
                }
            }
        }
        int h = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1));
        // four posts up to the roof
        for (int dx = 0; dx <= 3; dx += 3) {
            for (int dz = 0; dz <= 3; dz += 3) {
                for (int k = 0; k < h + 3; k++) {
                    level.setBlock(base.offset(dx, k, dz), c.post(), 2);
                }
            }
        }
        // the platform with its rail, the ladder up the north face, the roof and the signal fire
        for (int dx = -1; dx <= 4; dx++) {
            for (int dz = -1; dz <= 4; dz++) {
                BlockPos f = base.offset(dx, h, dz);
                boolean corner = (dx == 0 || dx == 3) && (dz == 0 || dz == 3);
                if (!corner) {
                    level.setBlock(f, c.floor(), 2);
                }
                boolean edge = dx == -1 || dx == 4 || dz == -1 || dz == 4;
                if (edge && !(dx == 1 && dz == -1)) {
                    level.setBlock(f.above(), c.rail(), 2);
                } else if (!corner) {
                    level.setBlock(f.above(), Blocks.AIR.defaultBlockState(), 2);
                }
                level.setBlock(base.offset(dx, h + 3, dz), c.roof(), 2);
            }
        }
        for (int k = 0; k <= h; k++) {          // the ladder up through a gap in the platform's north edge, on a backing post
            if (k < h) {
                level.setBlock(base.offset(1, k, 0), c.post(), 2);
            }
            level.setBlock(base.offset(1, k, -1), c.ladder().setValue(LadderBlock.FACING, Direction.NORTH), 2);
        }
        level.setBlock(base.offset(1, h + 1, -1), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(base.offset(3, h + 1, 2), c.fire(), 2);
        return true;
    }
}
