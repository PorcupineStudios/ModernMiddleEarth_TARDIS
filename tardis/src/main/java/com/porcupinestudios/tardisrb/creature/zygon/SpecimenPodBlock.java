package com.porcupinestudios.tardisrb.creature.zygon;

import com.mojang.serialization.MapCodec;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A body-print pod, two blocks tall: somebody asleep in amber behind a membrane. The lower half keeps them
 * ({@link SpecimenPodBlockEntity}); breaking either half, or opening it by hand, lets them out.
 */
public class SpecimenPodBlock extends BaseEntityBlock {
    public static final MapCodec<SpecimenPodBlock> CODEC = simpleCodec(SpecimenPodBlock::new);
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape LOWER = Block.box(1, 0, 1, 15, 16, 15);
    private static final VoxelShape UPPER = Block.box(1, 0, 1, 15, 15, 15);
    /** How near a stunned victim must lie for a player to put it in. */
    private static final double PUT_IN = 3;

    public SpecimenPodBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HALF, DoubleBlockHalf.LOWER)
                .setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HALF, FACING);
    }

    // ---- finding and growing pods

    /** The nearest empty pod within {@code radius}. */
    static Optional<SpecimenPodBlockEntity> emptyPodNear(ServerLevel level, BlockPos pos, int radius) {
        return BlockPos.betweenClosedStream(pos.offset(-radius, -4, -radius), pos.offset(radius, 4, radius))
                .filter(level::isLoaded)
                .map(p -> level.getBlockEntity(p) instanceof SpecimenPodBlockEntity pod && pod.isEmpty() ? pod : null)
                .filter(java.util.Objects::nonNull)
                .min(Comparator.comparingDouble(p -> p.getBlockPos().distSqr(pos)));
    }

    /** Grows a pod on open ground beside {@code pos}, not on it. */
    static Optional<SpecimenPodBlockEntity> grow(ServerLevel level, BlockPos pos) {
        for (int r = 1; r <= 4; r++) {
            for (BlockPos p : BlockPos.betweenClosed(pos.offset(-r, -1, -r), pos.offset(r, 1, r))) {
                if (p.closerThan(pos, 1) || p.equals(pos.above()) || !level.getBlockState(p).canBeReplaced()
                        || !level.getFluidState(p).isEmpty() || !level.getBlockState(p.above()).canBeReplaced()
                        || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) {
                    continue;
                }
                BlockPos at = p.immutable();
                Direction facing = Direction.getNearest(pos.getX() - at.getX(), 0, pos.getZ() - at.getZ());
                place(level, at, facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
                return level.getBlockEntity(at) instanceof SpecimenPodBlockEntity pod ? Optional.of(pod)
                        : Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** Sets both halves (world generation too). */
    static void place(LevelAccessor level, BlockPos pos, Direction facing) {
        BlockState lower = Zygons.POD.get().defaultBlockState().setValue(FACING, facing);
        level.setBlock(pos, lower, Block.UPDATE_ALL);
        level.setBlock(pos.above(), lower.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    /** The pod a block of either half belongs to. */
    @Nullable
    static SpecimenPodBlockEntity at(BlockGetter level, BlockPos pos, BlockState state) {
        BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        return level.getBlockEntity(lower) instanceof SpecimenPodBlockEntity pod ? pod : null;
    }

    // ---- using one

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        SpecimenPodBlockEntity pod = at(level, pos, state);
        if (pod == null) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        if (!pod.isEmpty()) {
            if (player.isSecondaryUseActive()) {
                pod.release(server, player);
            } else {
                player.displayClientMessage(Component.translatable("zygon.pod.holds", pod.occupantName()), true);
            }
            return InteractionResult.CONSUME;
        }
        List<LivingEntity> near = server.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(pod.getBlockPos()).inflate(PUT_IN), SpecimenPodBlock::canPutIn);
        if (near.isEmpty()) {
            player.displayClientMessage(Component.translatable("zygon.pod.empty"), true);
        } else {
            pod.seal(near.getFirst());
        }
        return InteractionResult.CONSUME;
    }

    private static boolean canPutIn(LivingEntity e) {
        return e.getType().is(Zygons.SPECIMENS) && e.hasEffect(Zygons.VENOM) && e.isAlive();
    }

    // ---- two halves

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos above = context.getClickedPos().above();
        Level level = context.getLevel();
        return above.getY() < level.getMaxBuildHeight() && level.getBlockState(above).canBeReplaced(context)
                ? defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
            BlockPos pos, BlockPos neighbourPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (direction == (half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN)
                && !(neighbour.is(this) && neighbour.getValue(HALF) != half)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER || level.getBlockState(pos.below()).is(this);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this) && level instanceof ServerLevel server
                && level.getBlockEntity(pos) instanceof SpecimenPodBlockEntity pod) {
            pod.release(server, server.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), 8, false));
        }
        super.onRemove(state, level, pos, now, moved);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new SpecimenPodBlockEntity(pos, state) : null;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? LOWER : UPPER;
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
}
