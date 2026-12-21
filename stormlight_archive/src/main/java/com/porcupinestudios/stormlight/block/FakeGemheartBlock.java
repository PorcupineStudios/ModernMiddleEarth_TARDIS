package com.porcupinestudios.stormlight.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A fake gemheart (canon, Dawnshard: Akinah's rocky beach is strewn with dead greatshells and fake gemhearts, left to
 * fool treasure hunters). A lump of coloured glass the size of a greatshell's gemheart, lying on the rock. It shatters
 * when broken and gives nothing back, as glass does (loot: itself only with silk touch).
 */
public class FakeGemheartBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 7, 12);

    public FakeGemheartBlock(Properties props) {
        super(props);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
