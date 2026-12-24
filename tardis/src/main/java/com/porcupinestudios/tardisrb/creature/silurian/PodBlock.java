package com.porcupinestudios.tardisrb.creature.silurian;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A hibernation pod, two blocks tall. Someone asleep in it shows through the glass. Empty, it cleans whoever steps up
 * to it: venom, Silurian blood and every other harm, for a price in hunger.
 */
public final class PodBlock extends BaseEntityBlock {
    public static final MapCodec<PodBlock> CODEC = simpleCodec(PodBlock::new);
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OCCUPIED = BlockStateProperties.OCCUPIED;
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 16, 15);

    public PodBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HALF, DoubleBlockHalf.LOWER).setValue(FACING, Direction.NORTH)
                .setValue(OCCUPIED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HALF, FACING, OCCUPIED);
    }

    static void show(LevelAccessor level, BlockPos lower, boolean occupied) {
        for (BlockPos p : new BlockPos[] {lower, lower.above()}) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof PodBlock) {
                level.setBlock(p, s.setValue(OCCUPIED, occupied), 3);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos up = context.getClickedPos().above();
        return up.getY() < context.getLevel().getMaxBuildHeight() && context.getLevel().getBlockState(up).canBeReplaced(context)
                ? defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
            BlockPos pos, BlockPos neighbourPos) {
        Direction other = state.getValue(HALF) == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
        return direction == other && !neighbour.is(this) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        if (level instanceof ServerLevel server) {
            open(server, lower, player);
            if (!lower.equals(pos) && !player.isCreative()) {
                // the lower half holds the drop
                level.destroyBlock(lower, true, player);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        if (state.getValue(OCCUPIED)) {
            open(server, lower, player);
        } else {
            clean(server, lower, player);
        }
        return InteractionResult.CONSUME;
    }

    /** Somebody forces a pod open: whoever sleeps in it gets up, and the shelter doesn't like it. */
    private static void open(ServerLevel server, BlockPos lower, Player player) {
        if (server.getBlockEntity(lower) instanceof PodEntity pod && pod.occupant().isPresent()) {
            var core = Shelters.near(server, lower, 40);
            pod.wake(server, core.map(BlockEntity::getBlockPos).orElse(null));
            core.filter(c -> !player.isCreative()).ifPresent(c -> c.change(player, SilurianData.settings().trust().rude()));
        }
    }

    /** Decontamination. */
    private static void clean(ServerLevel server, BlockPos lower, Player player) {
        var harms = new ArrayList<MobEffectInstance>(player.getActiveEffects());
        harms.removeIf(e -> e.getEffect().value().getCategory() != MobEffectCategory.HARMFUL
                && !e.is(Silurians.BLOOD));
        if (harms.isEmpty()) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.pod_clean"), true);
            return;
        }
        if (!player.isCreative() && player.getFoodData().getFoodLevel() < 6) {
            player.displayClientMessage(Component.translatable("tardis_rb.silurian.pod_hungry"), true);
            return;
        }
        harms.forEach(e -> player.removeEffect(e.getEffect()));
        if (!player.isCreative()) {
            player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel() - 6);
        }
        server.playSound(null, lower, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1, 0.7F);
        server.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1, player.getZ(), 16, 0.4, 0.7, 0.4, 0);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new PodEntity(pos, state) : null;
    }
}
