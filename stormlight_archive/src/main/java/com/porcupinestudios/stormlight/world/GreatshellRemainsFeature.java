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
 * The bleached remains of a dead greatshell ({@code stormlight_archive:greatshell_remains}; docs/plans/roshar-regions/
 * aimia.md): a spine lying half sunk in the ground and arched ribs of carapace rising on both sides of it, some broken
 * off short. Block, length range and the chance a rib is broken come from the feature's JSON.
 */
public class GreatshellRemainsFeature extends Feature<GreatshellRemainsFeature.Config> {
    public record Config(BlockState block, int minLength, int maxLength, float brokenChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("block").forGetter(Config::block),
                Codec.intRange(3, 32).fieldOf("min_length").forGetter(Config::minLength),
                Codec.intRange(3, 32).fieldOf("max_length").forGetter(Config::maxLength),
                Codec.floatRange(0, 1).fieldOf("broken_chance").forGetter(Config::brokenChance)).apply(i, Config::new));
    }

    /** One side of a rib, out from the spine: (sideways, up). */
    private static final int[][] RIB = {{1, 0}, {2, 1}, {3, 2}, {3, 3}, {3, 4}, {2, 5}};

    public GreatshellRemainsFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        BlockPos base = ctx.origin().below();     // the spine lies half sunk: in the top layer of the ground
        if (!level.getBlockState(base).isSolid() || !level.isEmptyBlock(ctx.origin())) {
            return false;
        }
        int length = c.minLength() + r.nextInt(Math.max(1, c.maxLength() - c.minLength() + 1));
        Direction along = Direction.Plane.HORIZONTAL.getRandomDirection(r);
        Direction side = along.getClockWise();
        int placed = 0;
        for (int i = 0; i < length; i++) {
            BlockPos spine = base.relative(along, i);
            if (!level.getBlockState(spine.below()).isSolid()) {
                break;                              // stop at an edge rather than hang the spine in the air
            }
            if (inReach(ctx, spine)) {
                level.setBlock(spine, c.block(), 2);
            }
            placed++;
            if (i % 2 != 1 || i == length - 1) {
                continue;
            }
            // ribs taller in the middle of the body, shorter at its ends
            float mid = 1f - Math.abs(i - (length - 1) / 2f) / Math.max(1f, length / 2f);
            int reach = Math.max(2, Math.round(RIB.length * (0.5f + 0.5f * mid)));
            for (int s : new int[] {-1, 1}) {
                int n = r.nextFloat() < c.brokenChance() ? 1 + r.nextInt(Math.max(1, reach - 1)) : reach;
                for (int k = 0; k < n; k++) {
                    BlockPos p = spine.relative(side, s * RIB[k][0]).above(RIB[k][1]);
                    if (level.isEmptyBlock(p) || level.getBlockState(p).canBeReplaced()) {
                        if (inReach(ctx, p)) {
                            level.setBlock(p, c.block(), 2);
                        }
                    }
                }
            }
        }
        return placed >= 3;
    }

    /** Worldgen may only write within a chunk's neighbours: keep every block within 22 of the chunk's middle. */
    private static boolean inReach(FeaturePlaceContext<Config> ctx, BlockPos p) {
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        return Math.abs(p.getX() - cx) <= 22 && Math.abs(p.getZ() - cz) <= 22;
    }
}
