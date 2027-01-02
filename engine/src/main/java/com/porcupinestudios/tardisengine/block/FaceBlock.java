package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.SensorHeadItem;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Parts that hold on to one face of a tank or a pipe: the sensor and the tap. */
public abstract class FaceBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    protected FaceBlock(Properties p) {
        super(p);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    public static boolean holds(BlockState s) {
        return s.getBlock() instanceof ShellBlock && !(s.getBlock() instanceof HatchBlock) || s.getBlock() instanceof EnginePipe;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getClickedFace());
        return s.canSurvive(c.getLevel(), c.getClickedPos()) ? s : null;
    }

    @Override
    protected boolean canSurvive(BlockState s, LevelReader level, BlockPos pos) {
        return holds(level.getBlockState(pos.relative(s.getValue(FACING).getOpposite())));
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos pos, BlockPos o) {
        Parts.changed(level);
        return d == s.getValue(FACING).getOpposite() && !holds(other) ? Blocks.AIR.defaultBlockState() : s;
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this) && level instanceof ServerLevel sl) {
            EngineWorld.get(sl).add(pos);
        }
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this) && level instanceof ServerLevel sl) {
            EngineWorld.get(sl).remove(pos);
            if (level.getBlockEntity(pos) instanceof SensorBlockEntity b) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), b.head);
            }
        }
        super.onRemove(s, level, pos, now, moving);
    }

    private static VoxelShape[] shapes(double side, double deep) {
        double a = 8 - side / 2;
        double b = 8 + side / 2;
        return new VoxelShape[] {box(a, 16 - deep, a, b, 16, b), box(a, 0, a, b, deep, b), box(a, a, 16 - deep, b, b, 16),
                box(a, a, 0, b, b, deep), box(16 - deep, a, a, 16, b, b), box(0, a, a, deep, b, b)};
    }

    /** One body, and the head you fit decides what it reads. It gives the plain number, and a signal of 0 to 15. */
    public static final class Sensor extends FaceBlock implements EntityBlock {
        private static final VoxelShape[] SHAPES = shapes(12, 6);

        public Sensor(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
            return SHAPES[s.getValue(FACING).ordinal()];
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState s) {
            return new SensorBlockEntity(pos, s);
        }

        @Override
        protected boolean isSignalSource(BlockState s) {
            return true;
        }

        @Override
        protected int getSignal(BlockState s, BlockGetter level, BlockPos pos, Direction d) {
            return level.getBlockEntity(pos) instanceof SensorBlockEntity b ? b.signal : 0;
        }

        @Override
        protected boolean hasAnalogOutputSignal(BlockState s) {
            return true;
        }

        @Override
        protected int getAnalogOutputSignal(BlockState s, Level level, BlockPos pos) {
            return getSignal(s, level, pos, Direction.UP);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
                                                  InteractionHand hand, BlockHitResult hit) {
            if (!(stack.getItem() instanceof SensorHeadItem) || !(level.getBlockEntity(pos) instanceof SensorBlockEntity b)) {
                return super.useItemOn(stack, s, level, pos, player, hand, hit);
            }
            if (!level.isClientSide) {
                ItemStack old = b.head;
                b.fit(stack.copyWithCount(1));
                stack.consume(1, player);
                if (!old.isEmpty()) {
                    player.getInventory().placeItemBackInInventory(old);
                }
                level.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 1, 1.5f);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.getBlockEntity(pos) instanceof SensorBlockEntity b && !b.head.isEmpty()) {
                if (!level.isClientSide) {
                    double[] r = b.nextRange();
                    player.displayClientMessage(Component.translatable("tardis_engine.sensor.range", show(r[0]), show(r[1])), true);
                    level.playSound(null, pos, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.5f, 1);
                }
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            return InteractionResult.PASS;
        }

        private static String show(double v) {
            return v == Math.rint(v) ? Long.toString(Math.round(v)) : Double.toString(v);
        }
    }

    /** Draws the energy out of cold Artron and hands it to the conduits on its other sides. */
    public static final class Tap extends FaceBlock {
        private static final VoxelShape[] SHAPES = shapes(12, 16);

        public Tap(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.OPEN, false)
                    .setValue(BlockStateProperties.POWERED, false).setValue(BlockStateProperties.LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(BlockStateProperties.OPEN, BlockStateProperties.POWERED, BlockStateProperties.LIT);
        }

        @Override
        protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
            return SHAPES[s.getValue(FACING).ordinal()];
        }

        public static boolean isOn(BlockState s) {
            return s.getValue(BlockStateProperties.OPEN) || s.getValue(BlockStateProperties.POWERED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext c) {
            BlockState s = super.getStateForPlacement(c);
            return s == null ? null : s.setValue(BlockStateProperties.POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos()));
        }

        @Override
        protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block from, BlockPos fromPos, boolean moving) {
            if (!level.isClientSide && s.getValue(BlockStateProperties.POWERED) != level.hasNeighborSignal(pos)) {
                level.setBlock(pos, s.cycle(BlockStateProperties.POWERED), 2);
            }
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                BlockState n = s.cycle(BlockStateProperties.OPEN);
                level.setBlockAndUpdate(pos, n);
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.8f, isOn(n) ? 0.9f : 0.6f);
                player.displayClientMessage(Component.translatable("tardis_engine.tap." + (isOn(n) ? "on" : "off")), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
