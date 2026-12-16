package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.weather.Highstorms;
import com.porcupinestudios.stormlight.world.HingeTreeShape;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * The hinge at a hinge tree's foot (docs/plans/roshar-regions/babatharnam.md; canon TWoK 46: the trees lie down flat,
 * trunk and all, as if hinged, when a highstorm comes). On random ticks it lays its tree down to the west, the lee (north or south where that ground is taken),
 * in the minutes before a highstorm (the same lead as folding leaves, {@code fold_lead_ticks}), and once the storm
 * has passed raises it again, slowly ({@code hinge_rise_chance} per tick, in highstorms.json). A tree only moves
 * when the ground it swings to is clear; a trunk cut down to under two logs stays as it is.
 */
public class HingeFootBlock extends Block {
    public static final MapCodec<HingeFootBlock> CODEC = simpleCodec(HingeFootBlock::new);
    public static final BooleanProperty LYING = BooleanProperty.create("lying");
    /** Which way the trunk lies, when lying. */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public HingeFootBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LYING, false).setValue(FACING, Direction.WEST));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LYING, FACING);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean storm = StormFoldingLeavesBlock.shouldFold(level, pos);
        if (storm && !state.getValue(LYING)) {
            // to the lee if the ground there is clear, else across the wind (a crowded grove lies down every way)
            for (Direction d : new Direction[] {Direction.WEST, random.nextBoolean() ? Direction.NORTH : Direction.SOUTH}) {
                if (swing(level, pos, Direction.UP, d, true)) {
                    level.setBlock(pos, state.setValue(LYING, true).setValue(FACING, d), Block.UPDATE_ALL);
                    break;
                }
            }
        } else if (!storm && state.getValue(LYING) && random.nextDouble() < Highstorms.settings().hingeRiseChance()) {
            if (swing(level, pos, state.getValue(FACING), Direction.UP, false)) {
                level.setBlock(pos, state.setValue(LYING, false), Block.UPDATE_ALL);
            }
        }
    }

    /**
     * Moves the tree on this foot from lying along {@code from} to lying along {@code to} (UP = standing); whether it
     * moved. {@code folded}: the crown's leaves after the move.
     */
    public static boolean swing(ServerLevel level, BlockPos foot, Direction from, Direction to, boolean folded) {
        BlockState log = SAContent.HINGETREE_LOG.get().defaultBlockState();
        int length = 0;
        while (length < 16 && level.getBlockState(foot.relative(from, length + 1)).is(SAContent.HINGETREE_LOG.get())) {
            length++;
        }
        if (length < 2) {
            return false;
        }
        BlockState leaf = SAContent.HINGETREE_FRONDS.get().defaultBlockState()
                .setValue(BlockStateProperties.PERSISTENT, true).setValue(StormFoldingLeavesBlock.FOLDED, folded);
        Map<BlockPos, BlockState> old = HingeTreeShape.of(foot, from, length, log, leaf);
        Map<BlockPos, BlockState> next = HingeTreeShape.of(foot, to, length, log, leaf);
        // the trunk needs clear ground to swing to (its own old blocks count as clear)
        for (Map.Entry<BlockPos, BlockState> e : next.entrySet()) {
            if (e.getValue().is(SAContent.HINGETREE_LOG.get()) && !clear(level, e.getKey()) && !old.containsKey(e.getKey())) {
                return false;
            }
        }
        for (BlockPos p : old.keySet()) {
            BlockState s = level.getBlockState(p);
            if (s.is(SAContent.HINGETREE_LOG.get()) || s.is(SAContent.HINGETREE_FRONDS.get())) {
                level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        for (Map.Entry<BlockPos, BlockState> e : next.entrySet()) {
            boolean trunk = e.getValue().is(SAContent.HINGETREE_LOG.get());
            if (trunk || clear(level, e.getKey())) {
                level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
            }
        }
        return true;
    }

    private static boolean clear(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.isAir() || (s.canBeReplaced() && s.getFluidState().isEmpty());
    }
}
