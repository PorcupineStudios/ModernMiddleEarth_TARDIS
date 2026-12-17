package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A spirebud colony ({@code stormlight_archive:spire_colony}; docs/plans/roshar-regions/isles.md): a cluster of shell
 * columns grown like coral (like prickletac, each generation on the dead shells of the last), thick at the foot against
 * the storms, each with a branch or two that juts out and turns upward, and living tips on every top.
 * Body block, tip block, column count and heights come from the feature's JSON.
 */
public class SpireColonyFeature extends Feature<SpireColonyFeature.Config> {
    public record Config(BlockState body, BlockState tip, int maxColumns, int minHeight, int maxHeight)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("body").forGetter(Config::body),
                BlockState.CODEC.fieldOf("tip").forGetter(Config::tip),
                Codec.intRange(1, 8).fieldOf("max_columns").forGetter(Config::maxColumns),
                Codec.intRange(1, 24).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(1, 24).fieldOf("max_height").forGetter(Config::maxHeight)).apply(i, Config::new));
    }

    public SpireColonyFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos origin = ctx.origin();
        if (!level.getBlockState(origin.below()).isFaceSturdy(level, origin.below(), Direction.UP)) {
            return false;
        }
        int columns = 1 + r.nextInt(c.maxColumns());
        int placed = 0;
        for (int k = 0; k < columns; k++) {
            BlockPos base = k == 0 ? origin : origin.offset(r.nextInt(5) - 2, 0, r.nextInt(5) - 2);
            while (level.isEmptyBlock(base.below()) && base.getY() > origin.getY() - 3) {
                base = base.below();
            }
            if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
                continue;
            }
            int height = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1));
            if (k > 0) {
                height = Math.max(1, height * 2 / 3);
            }
            BlockPos.MutableBlockPos p = base.mutable();
            for (int y = 0; y < height && set(level, p, c.body()); y++) {
                placed++;
                if (y < 2) {                                                  // a thick, storm-braced foot
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        if (r.nextFloat() < (y == 0 ? 0.7f : 0.3f) && level.getBlockState(p.relative(d).below()).isSolid()
                                || y == 1 && r.nextFloat() < 0.3f && level.getBlockState(p.relative(d).below()).is(c.body().getBlock())) {
                            set(level, p.relative(d), c.body());
                        }
                    }
                }
                if (y >= 2 && y < height - 1 && r.nextInt(4) == 0) {         // a branch out and up
                    Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(r);
                    BlockPos.MutableBlockPos b = p.mutable().move(d);
                    int out = 1 + r.nextInt(2), up = 1 + r.nextInt(3);
                    for (int i = 1; i < out && set(level, b, c.body()); i++) {
                        b.move(d);
                    }
                    if (set(level, b, c.body())) {
                        for (int i = 0; i < up && set(level, b.move(Direction.UP), c.body()); i++) {
                            placed++;
                        }
                        set(level, b.move(Direction.UP), c.tip());
                    }
                }
                p.move(Direction.UP);
            }
            set(level, p, c.tip());
        }
        return placed > 0;
    }

    private static boolean set(WorldGenLevel level, BlockPos p, BlockState s) {
        if (level.isEmptyBlock(p) || level.getBlockState(p).canBeReplaced()) {
            level.setBlock(p, s, 2);
            return true;
        }
        return false;
    }
}
