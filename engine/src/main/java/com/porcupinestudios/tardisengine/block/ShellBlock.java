package com.porcupinestudios.tardisengine.block;

import com.porcupinestudios.tardisengine.world.EngineWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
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
import net.minecraft.world.phys.BlockHitResult;

/** A piece of a tank's outside. Pieces that touch mesh into one machine: the trim only runs along the outer edges. */
public class ShellBlock extends Block {
    public ShellBlock(Properties p) {
        super(p);
        BlockState s = defaultBlockState().setValue(Parts.BROKEN, false).setValue(Parts.GLOW, 0);
        for (Direction d : Direction.values()) {
            s = s.setValue(Parts.side(d), false);
        }
        registerDefaultState(s);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(Parts.BROKEN, Parts.GLOW);
        for (Direction d : Direction.values()) {
            b.add(Parts.side(d));
        }
    }

    /** Walls, hatches and pipes sitting in a wall all carry the surface on. */
    private static boolean meshes(BlockState s) {
        return s.getBlock() instanceof ShellBlock;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return mesh(defaultBlockState(), c.getLevel(), c.getClickedPos());
    }

    private static BlockState mesh(BlockState s, BlockGetter level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            s = s.setValue(Parts.side(d), meshes(level.getBlockState(pos.relative(d))));
        }
        return s;
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction d, BlockState other, LevelAccessor level, BlockPos pos, BlockPos o) {
        Parts.changed(level);
        return s.setValue(Parts.side(d), meshes(other));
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult mended = Parts.mend(stack, s, level, pos, player);
        if (mended != null) {
            return mended;
        }
        if (stack.is(ItemTags.SHOVELS)) {
            if (level instanceof ServerLevel sl && EngineWorld.get(sl).scrape(pos, hit.getDirection())) {
                level.playSound(null, pos, SoundEvents.SHOVEL_FLATTEN, SoundSource.BLOCKS, 0.7f, 0.7f);
                stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, s, level, pos, player, hand, hit);
    }
}
