package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A Marat polyp (canon, Coppermind: Marat): the disc creatures leave the grain's seeds in their droppings to the east, the
 * seeds grow into polyps, and the polyps carry the grain back west, where they turn into grain again. Ours: on a random
 * tick a polyp sometimes creeps a block or two west (a step aside now and then), and sometimes takes root as Marat grain.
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
        if (random.nextDouble() < s.maratPolypCreepChance()) {
            creep(state, level, pos, random);
        }
    }

    /** Move one or two blocks west (up or down a block where the ground steps). True if it moved. */
    public static boolean creep(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockPos to = pos.west(1 + random.nextInt(2)).south(random.nextInt(3) - 1);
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
