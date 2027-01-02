package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.EngineRegistry;
import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Carries energy. Too much through one line burns it out: give the tap more than one line. */
public final class ConduitBlock extends Block {
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    public ConduitBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(Parts.BROKEN, false).setValue(BlockStateProperties.LIT, false);
        for (Direction d : Direction.values()) {
            s = s.setValue(Parts.side(d), false);
        }
        registerDefaultState(s);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(Parts.BROKEN, BlockStateProperties.LIT);
        for (Direction d : Direction.values()) {
            b.add(Parts.side(d));
        }
    }

    private static boolean joins(LevelAccessor level, BlockState other, BlockPos pos, Direction sideOfOther) {
        if (other.getBlock() instanceof FaceBlock.Tap) {
            return other.getValue(FaceBlock.FACING).getOpposite() != sideOfOther;
        }
        return other.getBlock() instanceof ConduitBlock || other.is(EngineRegistry.LAMP.get())
                || level instanceof Level l && !(other.getBlock() instanceof EnginePipe) && !(other.getBlock() instanceof ShellBlock)
                        && other.hasBlockEntity() && l.getCapability(Capabilities.EnergyStorage.BLOCK, pos, sideOfOther) != null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState();
        for (Direction d : Direction.values()) {
            BlockPos o = c.getClickedPos().relative(d);
            s = s.setValue(Parts.side(d), joins(c.getLevel(), c.getLevel().getBlockState(o), o, d.getOpposite()));
        }
        return s;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos pos, BlockPos o) {
        Parts.changed(level);
        return s.setValue(Parts.side(d), joins(level, other, o, d.getOpposite()));
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext c) {
        int i = 0;
        for (Direction d : Direction.values()) {
            i |= s.getValue(Parts.side(d)) ? 1 << d.ordinal() : 0;
        }
        if (SHAPES[i] == null) {
            VoxelShape v = box(6, 6, 6, 10, 10, 10);
            VoxelShape[] arms = {box(6, 0, 6, 10, 6, 10), box(6, 10, 6, 10, 16, 10), box(6, 6, 0, 10, 10, 6), box(6, 6, 10, 10, 10, 16),
                    box(0, 6, 6, 6, 10, 10), box(10, 6, 6, 16, 10, 10)};
            for (int k = 0; k < 6; k++) {
                v = (i >> k & 1) == 0 ? v : Shapes.or(v, arms[k]);
            }
            SHAPES[i] = v;
        }
        return SHAPES[i];
    }

    @Override
    protected void onPlace(BlockState s, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this) && level instanceof ServerLevel sl) {
            EngineWorld.get(sl).changed();
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult mended = Parts.mend(stack, s, level, pos, player);
        return mended != null ? mended : super.useItemOn(stack, s, level, pos, player, hand, hit);
    }
}
