package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A storm-drain crack in bare rock ({@code stormlight_archive:drain_crack}; docs/plans/roshar-regions/makabak.md): a
 * narrow groove a block or two deep that wanders across the plain, the kind of crack stormwater runs off by. Length and
 * depth come from the feature's JSON. Stays within eight blocks of its start so it never reaches past the chunks being
 * built.
 */
public class DrainCrackFeature extends Feature<DrainCrackFeature.Config> {
    public record Config(int minLength, int maxLength, int maxDepth) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(2, 32).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(2, 32).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.intRange(1, 4).fieldOf("max_depth").forGetter(Config::maxDepth)).apply(i, Config::new));
    }

    public DrainCrackFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos o = ctx.origin();
        int length = c.minLength() + r.nextInt(Math.max(1, c.maxLength() - c.minLength() + 1));
        double angle = r.nextDouble() * Math.PI * 2, x = o.getX() + 0.5, z = o.getZ() + 0.5;
        int cut = 0;
        for (int i = 0; i < length; i++) {
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            if (Math.abs(bx - o.getX()) > 8 || Math.abs(bz - o.getZ()) > 8) {
                break;
            }
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, bx, bz) - 1;
            int depth = 1 + (i > 1 && i < length - 2 ? r.nextInt(c.maxDepth()) : 0);
            for (int d = 0; d < depth; d++) {
                BlockPos p = new BlockPos(bx, top - d, bz);
                if (!level.getBlockState(p).isSolid() || !level.getFluidState(p.above()).isEmpty()
                        || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
                    break;
                }
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 2);    // plants on the rim go with it
                cut++;
            }
            angle += (r.nextDouble() - 0.5) * 0.9;
            x += Math.cos(angle);
            z += Math.sin(angle);
        }
        return cut > 0;
    }
}
