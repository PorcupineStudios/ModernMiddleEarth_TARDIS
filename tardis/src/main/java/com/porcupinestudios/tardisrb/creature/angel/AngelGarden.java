package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/**
 * A ruined garden of angels: a broken paved ring and wall stumps with statues standing about, some of which are not
 * statues. A layout from a few numbers, so no two are alike.
 */
public class AngelGarden extends Feature<AngelGarden.Config> {
    /**
     * @param radius blocks from the middle to the wall
     * @param statues how many stand there, angels included
     * @param angels how many of them are angels
     * @param paving the ground
     * @param wall the stumps of the wall
     * @param fed the most the angels here may have eaten (0-1)
     */
    public record Config(IntProvider radius, IntProvider statues, IntProvider angels, BlockStateProvider paving,
            BlockStateProvider wall, float fed) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                IntProvider.codec(3, 7).fieldOf("radius").forGetter(Config::radius),
                IntProvider.codec(0, 16).fieldOf("statues").forGetter(Config::statues),
                IntProvider.codec(0, 16).fieldOf("angels").forGetter(Config::angels),
                BlockStateProvider.CODEC.fieldOf("paving").forGetter(Config::paving),
                BlockStateProvider.CODEC.fieldOf("wall").forGetter(Config::wall),
                Codec.floatRange(0, 1).optionalFieldOf("fed", 0.3F).forGetter(Config::fed)).apply(i, Config::new));
    }

    public AngelGarden(Codec<Config> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        Config c = context.config();
        BlockPos middle = top(level, context.origin().getX(), context.origin().getZ());
        int r = c.radius().sample(random);
        // somewhere level and dry
        for (int[] d : new int[][] {{r, 0}, {-r, 0}, {0, r}, {0, -r}}) {
            BlockPos at = top(level, middle.getX() + d[0], middle.getZ() + d[1]);
            if (Math.abs(at.getY() - middle.getY()) > 2 || !level.getFluidState(at.below()).isEmpty()) {
                return false;
            }
        }
        if (!level.getFluidState(middle.below()).isEmpty()) {
            return false;
        }
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > r + 0.4) {
                    continue;
                }
                BlockPos at = top(level, middle.getX() + dx, middle.getZ() + dz);
                BlockState ground = level.getBlockState(at.below());
                if (!ground.isSolidRender(level, at.below())) {
                    continue;
                }
                boolean rim = d > r - 0.7;
                // paving worn away towards the outside, whole round the middle
                if (rim || random.nextDouble() > d / r * 0.75) {
                    level.setBlock(at.below(), c.paving().getState(random, at), Block.UPDATE_CLIENTS);
                }
                boolean gate = Math.abs(dx) <= 1 && dz > 0;
                if (rim && !gate) {
                    // the wall stands in stretches, highest where it was never touched
                    double stretch = Math.sin(Math.atan2(dz, dx) * 2.5 + middle.getX() * 0.37) + random.nextDouble();
                    int high = stretch > 1.1 ? 3 : stretch > 0.5 ? 2 : stretch > -0.2 ? 1 : 0;
                    for (int y = 0; y < high; y++) {
                        level.setBlock(at.above(y), c.wall().getState(random, at.above(y)), Block.UPDATE_ALL);
                    }
                }
            }
        }
        int statues = c.statues().sample(random);
        int angels = Math.min(statues, c.angels().sample(random));
        double turn = random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < statues; i++) {
            double angle = turn + Math.PI * 2 * i / statues + (random.nextDouble() - 0.5) * 0.5;
            double d = Math.max(1.5, (r - 1.6) * (0.65 + random.nextDouble() * 0.35));
            BlockPos at = top(level, middle.getX() + (int) Math.round(Math.cos(angle) * d),
                    middle.getZ() + (int) Math.round(Math.sin(angle) * d));
            if (!level.getBlockState(at).canBeReplaced() || !level.getBlockState(at.above()).canBeReplaced()) {
                continue;
            }
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(at.below(), c.paving().getState(random, at), Block.UPDATE_CLIENTS);
            // looking in at the middle
            float yaw = (float) (Mth.atan2(middle.getZ() - at.getZ(), middle.getX() - at.getX()) * Mth.RAD_TO_DEG)
                    - 90;
            float fed = random.nextFloat() * c.fed();
            if (i >= angels) {
                AngelStatueBlock.raise(level, at, yaw, AngelPose.WEEPING, AngelStatueBlockEntity.Wear.at(fed));
                continue;
            }
            WeepingAngel a = AngelContent.ANGEL.get().create(level.getLevel());
            if (a != null) {
                // squared up as the statues are
                a.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Math.round(yaw / 22.5F) * 22.5F, 0);
                a.setFed(fed);
                level.addFreshEntity(a);
            }
        }
        return true;
    }

    private static BlockPos top(WorldGenLevel level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), z);
    }
}
