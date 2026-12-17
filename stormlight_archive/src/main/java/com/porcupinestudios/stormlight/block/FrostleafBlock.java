package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Frostleaf (our name), a hardy Frostland shrub, and the leaves it sheds (docs/plans/roshar-regions/frostlands.md).
 * Inspired by canon (WoR 17, the rooting detail unverified): the Frostlands' plants are fewer than the west's but much hardier, and shed their leaves easily, and the
 * leaves take root as new shoots. Ours: on a random tick a bush sometimes drops a leaf two to six blocks downwind (the
 * API's wind; any way at all in still air), more often in a strong wind; a fallen leaf may tumble on downwind, wither,
 * or take root as a new bush, unless the bushes round it are already crowded. Chances in stormlight/plants.json
 * ({@code frostleaf_*}).
 */
public class FrostleafBlock extends RockPlantBlock {
    public static final MapCodec<FrostleafBlock> CODEC = simpleCodec(FrostleafBlock::new);

    public FrostleafBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    private boolean fallen() {
        return this == SAContent.FROSTLEAF_FALLEN.get();
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        PlantSettings s = PlantSettings.get();
        var wind = com.porcupinestudios.ringbearer.api.provider.Providers.wind(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        double strength = Math.min(1, wind.speed() / s.frostleafFullWind());
        Direction downwind = strength <= 0 ? Direction.Plane.HORIZONTAL.getRandomDirection(random)
                : Math.abs(wind.east()) >= Math.abs(wind.south())
                ? (wind.east() > 0 ? Direction.EAST : Direction.WEST) : (wind.south() > 0 ? Direction.SOUTH : Direction.NORTH);
        if (!fallen()) {
            if (random.nextDouble() < s.frostleafShedChance() * (0.3 + 0.7 * strength)) {
                shed(level, pos, random, downwind);
            }
            return;
        }
        double roll = random.nextDouble();
        if (roll < s.frostleafRootChance()) {
            if (crowd(level, pos) < s.frostleafCrowd()) {
                level.setBlock(pos, SAContent.FROSTLEAF.get().defaultBlockState(), 3);
            } else {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        } else if (roll < s.frostleafRootChance() + s.frostleafWitherChance()) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        } else if (strength > 0 && random.nextDouble() < strength * 0.5) {
            MaratPolypBlock.creep(state, level, pos, random, downwind);
        }
    }

    /** Drop a leaf two to six blocks along {@code dir} (a block aside now and then) where it can lie. True if it did. */
    public static boolean shed(ServerLevel level, BlockPos pos, RandomSource random, Direction dir) {
        BlockState leaf = SAContent.FROSTLEAF_FALLEN.get().defaultBlockState();
        BlockPos to = pos.relative(dir, 2 + random.nextInt(5)).relative(dir.getClockWise(), random.nextInt(3) - 1);
        for (int dy : new int[] {0, 1, -1, 2, -2}) {
            BlockPos p = to.above(dy);
            if (level.getBlockState(p).isAir() && leaf.canSurvive(level, p)) {
                level.setBlock(p, leaf, 3);
                return true;
            }
        }
        return false;
    }

    /** How many frostleaf bushes stand within three blocks. */
    public static int crowd(ServerLevel level, BlockPos pos) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, 1, 3))) {
            if (level.getBlockState(p).is(SAContent.FROSTLEAF.get())) {
                n++;
            }
        }
        return n;
    }
}
