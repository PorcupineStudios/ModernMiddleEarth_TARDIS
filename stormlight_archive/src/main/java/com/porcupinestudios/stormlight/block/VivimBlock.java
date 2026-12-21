package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Vivim branches ({@code stormlight_archive:vivim}; docs/plans/roshar-regions/alethkar.md). Canon: vivim trees
 * wind their branches together into an almost impenetrable wall (OB 10), and a vivim forest fills a valley by
 * Hearthstone in Alethkar (Coppermind). Canon calls them trees; this mod keeps them low (no tall trees outside Shinovar). A thin branch that joins every vivim branch beside it and roots on solid ground below, like a chorus stem,
 * so a thicket is one tangled lattice that braces itself against the storms. It holds no matter what is cut round it
 * (a wall of it is still a wall once a few branches are gone).
 */
public class VivimBlock extends PipeBlock {
    public static final MapCodec<VivimBlock> CODEC = simpleCodec(VivimBlock::new);

    public VivimBlock(Properties properties) {
        super(0.1875f, properties);
        BlockState s = stateDefinition.any();
        for (Direction d : Direction.values()) {
            s = s.setValue(PROPERTY_BY_DIRECTION.get(d), false);
        }
        registerDefaultState(s);
    }

    @Override
    protected MapCodec<? extends PipeBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    /** Whether a branch at {@code pos} joins what lies toward {@code d}. */
    public static boolean joins(BlockGetter level, BlockPos pos, Direction d) {
        BlockPos n = pos.relative(d);
        BlockState s = level.getBlockState(n);
        return s.getBlock() instanceof VivimBlock
                || (d == Direction.DOWN && s.isFaceSturdy(level, n, Direction.UP))
                || s.is(net.minecraft.tags.BlockTags.LEAVES);
    }

    /** The state with every side joined to what is there. */
    public BlockState connected(BlockGetter level, BlockPos pos) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.values()) {
            s = s.setValue(PROPERTY_BY_DIRECTION.get(d), joins(level, pos, d));
        }
        return s;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return connected(ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction d, BlockState neighbour, LevelAccessor level,
            BlockPos pos, BlockPos neighbourPos) {
        return state.setValue(PROPERTY_BY_DIRECTION.get(d), joins(level, pos, d));
    }
}
