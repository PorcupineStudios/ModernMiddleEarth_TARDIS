package com.porcupinestudios.tardisrb.creature.silence.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.tardisrb.creature.silence.Silence;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

/**
 * Tally marks on a wall. Unlike those on an arm they don't wash off, and whoever carries a marker adds one to the
 * nearest when they meet a Silent. A comparator reads the count and an observer sees each new mark, so a wall can
 * raise the alarm nobody remembers to raise.
 */
public class TallyWallBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<TallyWallBlock> CODEC = simpleCodec(TallyWallBlock::new);
    public static final int MOST = 20;
    public static final IntegerProperty MARKS = IntegerProperty.create("marks", 1, MOST);
    /** Blocks away a marker finds a wall to count on. */
    private static final int REACH = 5;

    public TallyWallBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(MARKS, 1));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MARKS);
    }

    // ------------------------------------------------------------------ drawing

    public static boolean canDraw(LevelReader level, BlockPos clicked, Direction face) {
        BlockState s = level.getBlockState(clicked);
        if (s.is(Silence.TALLY_WALL.get())) {
            return s.getValue(MARKS) < MOST;
        }
        return face.getAxis().isHorizontal() && level.getBlockState(clicked.relative(face)).isAir()
                && s.isFaceSturdy(level, clicked, face);
    }

    /** Draws a mark on the wall a player clicked. */
    public static boolean draw(ServerLevel level, BlockPos clicked, Direction face, Player by) {
        if (!canDraw(level, clicked, face)) {
            return false;
        }
        if (level.getBlockState(clicked).is(Silence.TALLY_WALL.get())) {
            return add(level, clicked);
        }
        BlockPos at = clicked.relative(face);
        BlockSnapshot before = BlockSnapshot.create(level.dimension(), level, at);
        level.setBlockAndUpdate(at, Silence.TALLY_WALL.get().defaultBlockState().setValue(FACING, face));
        if (EventHooks.onBlockPlace(by, before, face)) {
            level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
            return false;
        }
        scratch(level, at);
        return true;
    }

    private static boolean add(ServerLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        if (!s.is(Silence.TALLY_WALL.get()) || s.getValue(MARKS) >= MOST) {
            return false;
        }
        level.setBlockAndUpdate(at, s.setValue(MARKS, s.getValue(MARKS) + 1));
        scratch(level, at);
        return true;
    }

    private static void scratch(ServerLevel level, BlockPos at) {
        level.playSound(null, at, SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.BLOCKS, 0.4F, 1.6F);
    }

    /** Adds one to the nearest tally wall with room, if one is near. */
    public static boolean count(ServerLevel level, BlockPos near) {
        for (BlockPos p : BlockPos.withinManhattan(near, REACH, 3, REACH)) {
            if (level.isLoaded(p) && add(level, p)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ on its wall

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction out = state.getValue(FACING);
        BlockPos wall = pos.relative(out.getOpposite());
        return level.getBlockState(wall).isFaceSturdy(level, wall, out);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction from, BlockState neighbour, LevelAccessor level,
            BlockPos pos, BlockPos neighbourPos) {
        return from == state.getValue(FACING).getOpposite() && !canSurvive(state, level, pos)
                ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> box(1, 1, 0, 15, 15, 0.5);
            case EAST -> box(0, 1, 1, 0.5, 15, 15);
            case WEST -> box(15.5, 1, 1, 16, 15, 15);
            default -> box(1, 1, 15.5, 15, 15, 16);
        };
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return Math.min(15, state.getValue(MARKS));
    }
}
