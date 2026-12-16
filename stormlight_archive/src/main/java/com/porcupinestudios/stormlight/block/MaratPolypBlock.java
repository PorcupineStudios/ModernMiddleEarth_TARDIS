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
 * A Marat polyp (canon, Coppermind: Marat): the disc creatures leave the grain's seeds in their droppings to the east, the
 * seeds grow into polyps, and the wind carries the polyps back west, where they turn into grain again. Ours: on a random
 * tick a polyp sometimes tumbles a block or two downwind (the API's wind at the place: on Roshar the trade winds and
 * the storms blow west), more often the stronger the wind, and sometimes takes root as Marat grain.
 * Chances in stormlight/plants.json ({@code marat_polyp_*}).
 */
public class MaratPolypBlock extends RockPlantBlock {
    public static final MapCodec<MaratPolypBlock> CODEC = simpleCodec(MaratPolypBlock::new);

    public MaratPolypBlock(Properties properties) {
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

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        PlantSettings s = PlantSettings.get();
        if (random.nextDouble() < s.maratPolypRootChance()) {
            level.setBlock(pos, SAContent.MARAT_GRAIN.get().defaultBlockState(), 3);
            return;
        }
        var wind = com.porcupinestudios.ringbearer.api.provider.Providers.wind(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        double strength = Math.min(1, wind.speed() / s.maratPolypFullWind());
        if (strength > 0 && random.nextDouble() < s.maratPolypCreepChance() * strength) {
            Direction downwind = Math.abs(wind.east()) >= Math.abs(wind.south())
                    ? (wind.east() > 0 ? Direction.EAST : Direction.WEST) : (wind.south() > 0 ? Direction.SOUTH : Direction.NORTH);
            creep(state, level, pos, random, downwind);
        }
    }

    /** Tumble one or two blocks along {@code dir}, now and then a step aside (up or down a block where the ground steps). True if it moved. */
    public static boolean creep(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, Direction dir) {
        BlockPos to = pos.relative(dir, 1 + random.nextInt(2)).relative(dir.getClockWise(), random.nextInt(3) - 1);
        for (int dy : new int[] {0, 1, -1}) {
            BlockPos p = to.above(dy);
            BlockState here = level.getBlockState(p);
            if ((here.isAir() || here.canBeReplaced() && !(here.getBlock() instanceof MaratPolypBlock))
                    && state.canSurvive(level, p)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(p, state, 3);
                return true;
            }
        }
        return false;
    }
}
