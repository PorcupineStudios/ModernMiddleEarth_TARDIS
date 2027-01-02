package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A pipe, and everything that sits in a pipe line. It joins only the block it was placed against, so a coil can lie right
 * beside itself; sneaking and clicking a side with an empty hand joins or parts it.
 */
public class EnginePipe extends Block {
    public enum Kind { PIPE, VALVE, PUMP, FILTER, RELEASE }

    /** Sits in a tank's wall: drawn as part of the wall. */
    public static final BooleanProperty COLLAR = BooleanProperty.create("collar");
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape CORE = box(4, 4, 4, 12, 12, 12);
    private static final VoxelShape[] ARMS = {box(4, 0, 4, 12, 4, 12), box(4, 12, 4, 12, 16, 12), box(4, 4, 0, 12, 12, 4),
            box(4, 4, 12, 12, 12, 16), box(0, 4, 4, 4, 12, 12), box(12, 4, 4, 16, 12, 12)};
    private static final VoxelShape[] SHAPES = new VoxelShape[64];
    private static Kind making;

    public final Kind kind;

    private EnginePipe(Properties p, Kind kind) {
        super(p);
        this.kind = kind;
        BlockState s = defaultBlockState().setValue(Parts.BROKEN, false).setValue(Parts.GLOW, 0).setValue(COLLAR, false);
        for (Direction d : Direction.values()) {
            s = s.setValue(Parts.side(d), false);
        }
        if (kind == Kind.VALVE) {
            s = s.setValue(OPEN, false).setValue(POWERED, false);
        } else if (kind == Kind.PUMP) {
            s = s.setValue(FACING, Direction.NORTH).setValue(POWERED, false);
        }
        registerDefaultState(s);
    }

    /** The block's properties depend on its kind, and Minecraft asks for them before the constructor can set it. */
    public static synchronized EnginePipe of(Properties p, Kind kind) {
        making = kind;
        return new EnginePipe(p, kind);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(Parts.BROKEN, Parts.GLOW, COLLAR);
        for (Direction d : Direction.values()) {
            b.add(Parts.side(d));
        }
        if (making == Kind.VALVE) {
            b.add(OPEN, POWERED);
        } else if (making == Kind.PUMP) {
            b.add(FACING, POWERED);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        if (s.getValue(COLLAR)) {
            return Shapes.block();
        }
        int i = 0;
        for (Direction d : Direction.values()) {
            i |= s.getValue(Parts.side(d)) ? 1 << d.ordinal() : 0;
        }
        if (SHAPES[i] == null) {
            VoxelShape v = CORE;
            for (int k = 0; k < 6; k++) {
                v = (i >> k & 1) == 0 ? v : Shapes.or(v, ARMS[k]);
            }
            SHAPES[i] = v;
        }
        return SHAPES[i];
    }

    /** Which sides can hold a joint at all: a pump only pumps straight through. */
    public static boolean canJoin(BlockState s, Direction side) {
        return !(s.getBlock() instanceof EnginePipe p) || p.kind != Kind.PUMP || s.getValue(FACING).getAxis() == side.getAxis();
    }

    private static boolean joinable(BlockState other, Direction sideOfOther) {
        return other.getBlock() instanceof EnginePipe && canJoin(other, sideOfOther)
                || other.getBlock() instanceof ShellBlock && !(other.getBlock() instanceof HatchBlock);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        Direction against = c.getClickedFace().getOpposite();
        BlockState s = defaultBlockState();
        if (kind == Kind.PUMP) {
            s = s.setValue(FACING, c.getClickedFace());
        }
        if (s.hasProperty(POWERED)) {
            s = s.setValue(POWERED, c.getLevel().hasNeighborSignal(c.getClickedPos()));
        }
        BlockState other = c.getLevel().getBlockState(c.getClickedPos().relative(against));
        // replacing a plant or water, the clicked block isn't a neighbour
        if (joinable(other, against.getOpposite()) && canJoin(s, against)) {
            s = s.setValue(Parts.side(against), true);
        }
        return s.setValue(COLLAR, collar(c.getLevel(), c.getClickedPos()));
    }

    /** Walls (or other pipes in the wall) on all four sides of a plane: it plugs a hole in a tank's wall. */
    private static boolean collar(BlockGetter level, BlockPos pos) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            boolean all = true;
            for (Direction d : Direction.values()) {
                if (d.getAxis() != axis) {
                    BlockState o = level.getBlockState(pos.relative(d));
                    all &= o.getBlock() instanceof ShellBlock || o.getBlock() instanceof EnginePipe && o.getValue(COLLAR);
                }
            }
            if (all) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos pos, BlockPos o) {
        Parts.changed(level);
        Direction back = d.getOpposite();
        boolean joined = s.getValue(Parts.side(d));
        if (other.getBlock() instanceof EnginePipe) {
            // the pipe placed or changed last decides
            joined = other.getValue(Parts.side(back)) && canJoin(s, d);
        } else if (!joinable(other, back)) {
            joined = false;
        }
        return s.setValue(Parts.side(d), joined).setValue(COLLAR, collar(level, pos));
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this) && level instanceof ServerLevel sl) {
            EngineWorld.get(sl).add(pos);
        }
    }

    @Override
    protected void onRemove(BlockState s, Level level, BlockPos pos, BlockState now, boolean moving) {
        super.onRemove(s, level, pos, now, moving);
        if (!now.is(this) && level instanceof ServerLevel sl) {
            EngineWorld.get(sl).remove(pos);
        }
    }

    @Override
    protected void neighborChanged(BlockState s, Level level, BlockPos pos, Block from, BlockPos fromPos, boolean moving) {
        if (!level.isClientSide && s.hasProperty(POWERED) && s.getValue(POWERED) != level.hasNeighborSignal(pos)) {
            level.setBlock(pos, s.cycle(POWERED), 2);
            Parts.changed(level);
        }
    }

    public static boolean isOpen(BlockState s) {
        return !s.hasProperty(OPEN) || s.getValue(OPEN) || s.getValue(POWERED);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSecondaryUseActive()) {
            return toggle(s, level, pos, hit.getDirection(), player);
        }
        if (kind != Kind.VALVE) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            BlockState n = s.cycle(OPEN);
            level.setBlockAndUpdate(pos, n);
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.8f, n.getValue(OPEN) ? 0.8f : 0.6f);
            player.displayClientMessage(Component.translatable("tardis_engine.valve." + (isOpen(n) ? "open" : "shut")), true);
            Parts.changed(level);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private InteractionResult toggle(BlockState s, Level level, BlockPos pos, Direction d, Player player) {
        BlockPos o = pos.relative(d);
        BlockState other = level.getBlockState(o);
        if (!joinable(other, d.getOpposite()) || !canJoin(s, d)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            boolean join = !s.getValue(Parts.side(d));
            // this pipe's own change tells the other one, which follows it (updateShape)
            level.setBlockAndUpdate(pos, s.setValue(Parts.side(d), join));
            level.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 1, join ? 1.2f : 0.8f);
            Parts.changed(level);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult mended = Parts.mend(stack, s, level, pos, player);
        if (mended != null) {
            return mended;
        }
        if (kind == Kind.FILTER && stack.is(EngineRegistry.FILTER_MEDIA)) {
            if (level instanceof ServerLevel sl && EngineWorld.get(sl).changeFilter(pos)) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 1, 1);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(net.minecraft.tags.ItemTags.SHOVELS) && !s.getValue(COLLAR)) {
            if (level instanceof ServerLevel sl && EngineWorld.get(sl).scrape(pos, hit.getDirection())) {
                level.playSound(null, pos, SoundEvents.SHOVEL_FLATTEN, SoundSource.BLOCKS, 0.7f, 0.9f);
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, s, level, pos, player, hand, hit);
    }
}
