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
 * A tree-high mushroom of rock ({@code stormlight_archive:stone_mushroom}; docs/plans/roshar-regions/shadesmar.md): canon,
 * Shadesmar's slow-living obsidian growths shaped like mushrooms. A stem, a flat cap with a drooping rim and an underside
 * of a second block. Unlike vanilla's huge mushrooms it needs no soil. Blocks and sizes come from the feature's JSON.
 */
public class StoneMushroomFeature extends Feature<StoneMushroomFeature.Config> {
    public record Config(BlockState stem, BlockState cap, BlockState underside, int minHeight, int maxHeight, int maxRadius)
            implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("stem").forGetter(Config::stem),
                BlockState.CODEC.fieldOf("cap").forGetter(Config::cap),
                BlockState.CODEC.fieldOf("underside").forGetter(Config::underside),
                Codec.intRange(2, 24).fieldOf("min_height").forGetter(Config::minHeight),
                Codec.intRange(2, 24).fieldOf("max_height").forGetter(Config::maxHeight),
                Codec.intRange(1, 6).fieldOf("max_radius").forGetter(Config::maxRadius)).apply(i, Config::new));
    }

    public StoneMushroomFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos base = ctx.origin();
        if (!level.isEmptyBlock(base) || !level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) {
            return false;
        }
        int height = c.minHeight() + r.nextInt(Math.max(1, c.maxHeight() - c.minHeight() + 1));
        int radius = 1 + r.nextInt(c.maxRadius());
        for (int y = 0; y < height; y++) {
            set(level, base.above(y), c.stem());
        }
        BlockPos top = base.above(height);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius + 0.4) {
                    continue;
                }
                set(level, top.offset(dx, 0, dz), c.cap());
                if (d > radius - 0.6 && radius > 1) {                       // the rim droops one block
                    set(level, top.offset(dx, -1, dz), c.cap());
                } else if (dx != 0 || dz != 0) {
                    set(level, top.offset(dx, -1, dz), c.underside());
                }
            }
        }
        return true;
    }

    private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
        if (level.isEmptyBlock(p) || level.getBlockState(p).canBeReplaced()) {
            level.setBlock(p, s, 2);
        }
    }
}
