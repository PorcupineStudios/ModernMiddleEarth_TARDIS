package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * A carved face. Set on a cross of stone as an iron golem is built (a block, one on it with one either side, the face
 * on top), it makes a statue of an angel of them. Stone is {@code #tardis_rb:angel_stone}.
 */
public class AngelFaceBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<AngelFaceBlock> CODEC = simpleCodec(AngelFaceBlock::new);

    public AngelFaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<AngelFaceBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** However it got there: a hand, a dispenser, a piston. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!level.isClientSide && !old.is(this)) {
            form(level, pos, state.getValue(FACING));
        }
    }

    private static boolean form(Level level, BlockPos head, Direction facing) {
        BlockPos chest = head.below();
        BlockPos foot = chest.below();
        if (!stone(level, chest) || !stone(level, foot)) {
            return false;
        }
        // wings to its sides if they are there, else front and back: it is turned to suit them
        Direction side = facing.getClockWise();
        Direction looks = facing;
        if (!wings(level, chest, side)) {
            side = facing;
            looks = facing.getClockWise();
            if (!wings(level, chest, side)) {
                return false;
            }
        }
        for (BlockPos at : List.of(head, chest.relative(side), chest.relative(side.getOpposite()), chest, foot)) {
            level.levelEvent(2001, at, Block.getId(level.getBlockState(at)));
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        AngelStatueBlock.raise(level, foot, looks.toYRot(), AngelPose.WEEPING, AngelStatueBlockEntity.Wear.WHOLE);
        for (BlockPos at : List.of(head, chest.relative(side), chest.relative(side.getOpposite()))) {
            level.blockUpdated(at, Blocks.AIR);
        }
        level.playSound(null, foot, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.7F, 0.6F);
        return true;
    }

    private static boolean wings(Level level, BlockPos chest, Direction side) {
        return stone(level, chest.relative(side)) && stone(level, chest.relative(side.getOpposite()));
    }

    private static boolean stone(Level level, BlockPos at) {
        return level.getBlockState(at).is(AngelContent.STONE);
    }
}
