package com.porcupinestudios.tardisrb.creature.angel;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.ringbearer.api.ApiComponents;
import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A stone angel, two blocks high: only blocks, until enough time energy is in it ({@link AngelStatueBlockEntity}). It
 * is raised like a golem ({@link AngelFaceBlock}). Time energy goes in by hand, from cells or quantum dust; an empty
 * hand changes how it stands.
 */
public class AngelStatueBlock extends BaseEntityBlock {
    public static final MapCodec<AngelStatueBlock> CODEC = simpleCodec(AngelStatueBlock::new);
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;
    private static final VoxelShape SHAPE = box(3, 0, 3, 13, 16, 13);

    public AngelStatueBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HALF, DoubleBlockHalf.LOWER).setValue(ROTATION, 0));
    }

    @Override
    protected MapCodec<AngelStatueBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HALF, ROTATION);
    }

    /** Stands a statue up with its feet at {@code at}, turned to {@code yaw}. */
    static void raise(LevelAccessor level, BlockPos at, float yaw, AngelPose pose, AngelStatueBlockEntity.Wear wear) {
        BlockState foot = AngelContent.STATUE_BLOCK.get().defaultBlockState().setValue(ROTATION,
                RotationSegment.convertToSegment(yaw));
        level.setBlock(at, foot, Block.UPDATE_ALL);
        level.setBlock(at.above(), foot.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        if (level.getBlockEntity(at) instanceof AngelStatueBlockEntity s) {
            s.carve(pose, wear);
        }
    }

    // ---------------------------------------------------------------- two halves

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos up = context.getClickedPos().above();
        Level level = context.getLevel();
        if (level.isOutsideBuildHeight(up) || !level.getBlockState(up).canBeReplaced(context)) {
            return null;
        }
        // looking at whoever sets it down
        return defaultBlockState().setValue(ROTATION, RotationSegment.convertToSegment(context.getRotation() + 180));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level,
            BlockPos pos, BlockPos otherPos) {
        Direction rest = state.getValue(HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
        return side == rest && !(other.is(this) && other.getValue(HALF) != state.getValue(HALF))
                ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    /** In creative the foot goes without dropping anything. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(HALF) == DoubleBlockHalf.UPPER
                && level.getBlockState(pos.below()).is(this)) {
            level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL
                    | Block.UPDATE_SUPPRESS_DROPS);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(ROTATION, rotation.rotate(state.getValue(ROTATION), 16));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(ROTATION, mirror.mirror(state.getValue(ROTATION), 16));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** No sight line ends on it: whether it is seen itself is asked of its middle. */
    @Override
    protected VoxelShape getVisualShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new AngelStatueBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        return level.isClientSide || state.getValue(HALF) != DoubleBlockHalf.LOWER ? null
                : createTickerHelper(type, AngelContent.STATUE_ENTITY.get(), AngelStatueBlockEntity::tick);
    }

    @Nullable
    private static AngelStatueBlockEntity statue(BlockGetter level, BlockPos pos, BlockState state) {
        BlockPos foot = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        return level.getBlockEntity(foot) instanceof AngelStatueBlockEntity s ? s : null;
    }

    // ---------------------------------------------------------------- feeding it

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        TimeCharge charge = TimeCharge.of(stack);
        boolean dust = stack.is(AngelContent.DUST.get());
        if (!dust && charge.energy() <= 0) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        AngelStatueBlockEntity s = statue(level, pos, state);
        if (s == null) {
            return ItemInteractionResult.FAIL;
        }
        if (level instanceof ServerLevel l) {
            AngelTuning.Statue t = AngelTuning.get().statue();
            if (dust) {
                s.feed(t.dust());
                stack.consume(1, player);
            } else {
                double worth = AngelTricks.worth(charge.tier());
                long take = Math.min(charge.energy(), Math.min(t.pour(), (long) Math.ceil(s.wants() / worth)));
                if (take <= 0) {
                    return ItemInteractionResult.CONSUME;
                }
                s.feed(take * worth);
                if (!player.getAbilities().instabuild) {
                    // one of a stack of cells
                    ItemStack cell = stack.getCount() == 1 ? stack : stack.split(1);
                    cell.set(ApiComponents.TIME_CHARGE.get(), charge.withEnergy(charge.energy() - take));
                    if (cell != stack) {
                        player.getInventory().placeItemBackInInventory(cell);
                    }
                }
            }
            s.shiver(l);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        AngelStatueBlockEntity s = statue(level, pos, state);
        if (s == null || !player.getMainHandItem().isEmpty() || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            s.carve(AngelPose.of(s.angelPose().ordinal() + 1), s.wear());
            level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.4F, 0.7F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    /** How near it is to waking. */
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        AngelStatueBlockEntity s = statue(level, pos, state);
        return s == null || s.energy() <= 0 ? 0 : 1 + (int) (14 * Math.min(1, s.energy()
                / AngelTuning.get().statue().energy()));
    }
}
