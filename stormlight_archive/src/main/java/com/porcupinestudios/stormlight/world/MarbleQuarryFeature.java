package com.porcupinestudios.stormlight.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * An open marble quarry ({@code stormlight_archive:marble_quarry}; docs/plans/roshar-regions/jahkeved.md). Canon: House
 * Davar's wealth came from marble quarries on its land; each time one was worked out the lord "found" another, which he
 * had in fact Soulcast (TWoK 7). Ours: a stepped pit cut into the stone, centred on its chunk, every face it shows of
 * the quarry stone. Cut blocks stand stacked on the rim and a ladder runs down one side. A worked-out pit is left with
 * rubble on its floor and moss creeping over its steps.
 */
public class MarbleQuarryFeature extends Feature<MarbleQuarryFeature.Config> {
    public record Config(BlockState stone, BlockState cut, BlockState rubble, BlockState moss, int minRadius, int maxRadius,
                         int steps, int stepDepth, float workedOutChance) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("stone").forGetter(Config::stone),
                BlockState.CODEC.fieldOf("cut").forGetter(Config::cut),
                BlockState.CODEC.fieldOf("rubble").forGetter(Config::rubble),
                BlockState.CODEC.fieldOf("moss").forGetter(Config::moss),
                Codec.intRange(3, 12).fieldOf("min_radius").forGetter(Config::minRadius),
                Codec.intRange(3, 12).fieldOf("max_radius").forGetter(Config::maxRadius),
                Codec.intRange(1, 6).fieldOf("steps").forGetter(Config::steps),
                Codec.intRange(1, 4).fieldOf("step_depth").forGetter(Config::stepDepth),
                Codec.floatRange(0, 1).fieldOf("worked_out_chance").forGetter(Config::workedOutChance)).apply(i, Config::new));
    }

    public MarbleQuarryFeature() {
        super(Config.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        Config c = ctx.config();
        int cx = (ctx.origin().getX() >> 4) * 16 + 8, cz = (ctx.origin().getZ() >> 4) * 16 + 8;
        int y = FeatureSurface.height(level, cx, cz);
        if (level.getBlockState(new BlockPos(cx, y - 1, cz)).is(Blocks.WATER)) {
            return false;
        }
        int rx = c.minRadius() + r.nextInt(Math.max(1, c.maxRadius() - c.minRadius() + 1));
        int rz = c.minRadius() + r.nextInt(Math.max(1, c.maxRadius() - c.minRadius() + 1));
        boolean workedOut = r.nextFloat() < c.workedOutChance();
        int depth = c.steps() * c.stepDepth();
        // each step down is one block narrower on every side; everything round the hole is quarry stone
        for (int dx = -rx - 1; dx <= rx + 1; dx++) {
            for (int dz = -rz - 1; dz <= rz + 1; dz++) {
                for (int k = 0; k < c.steps(); k++) {
                    boolean inside = Math.abs(dx) <= rx - k && Math.abs(dz) <= rz - k;
                    for (int d = 0; d < c.stepDepth(); d++) {
                        BlockPos p = new BlockPos(cx + dx, y - 1 - k * c.stepDepth() - d, cz + dz);
                        level.setBlock(p, inside ? Blocks.AIR.defaultBlockState() : c.stone(), 2);
                    }
                }
                BlockPos floor = new BlockPos(cx + dx, y - 1 - depth, cz + dz);
                level.setBlock(floor, c.stone(), 2);
                if (Math.abs(dx) <= rx && Math.abs(dz) <= rz) {
                    for (int yy = y; yy < y + 6; yy++) {
                        level.setBlock(new BlockPos(cx + dx, yy, cz + dz), Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        // the ladder down the north face, at the middle
        for (int k = 0; k < c.steps(); k++) {
            for (int d = 0; d < c.stepDepth(); d++) {
                BlockPos p = new BlockPos(cx, y - 1 - k * c.stepDepth() - d, cz - rz + k);
                level.setBlock(p, Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, net.minecraft.core.Direction.SOUTH), 2);
            }
        }
        if (workedOut) {
            for (int i = 0; i < 6 + r.nextInt(6); i++) {          // rubble on the floor, moss on the steps
                int dx = r.nextInt(2 * (rx - c.steps()) + 1) - (rx - c.steps()), dz = r.nextInt(2 * (rz - c.steps()) + 1) - (rz - c.steps());
                level.setBlock(new BlockPos(cx + dx, y - depth, cz + dz), c.rubble(), 2);
            }
            for (int dx = -rx; dx <= rx; dx++) {
                for (int dz = -rz; dz <= rz; dz++) {
                    BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(cx + dx, y, cz + dz);
                    while (m.getY() > y - depth && level.getBlockState(m.below()).isAir()) {
                        m.move(0, -1, 0);
                    }
                    if (r.nextInt(3) == 0 && level.getBlockState(m).isAir() && level.getBlockState(m.below()).isSolid()) {
                        level.setBlock(m, c.moss(), 2);
                    }
                }
            }
        } else {
            for (int i = 0; i < 3 + r.nextInt(3); i++) {         // cut blocks waiting on the rim, stacked one to three high
                int side = r.nextInt(4);
                int along = r.nextInt(2 * Math.min(rx, rz) + 1) - Math.min(rx, rz);
                int bx = cx + (side == 0 ? rx + 2 : side == 1 ? -rx - 2 : along);
                int bz = cz + (side == 2 ? rz + 2 : side == 3 ? -rz - 2 : along);
                int by = FeatureSurface.height(level, bx, bz);
                for (int h = 0; h < 1 + r.nextInt(3); h++) {
                    level.setBlock(new BlockPos(bx, by + h, bz), c.cut(), 2);
                }
            }
        }
        return true;
    }
}
