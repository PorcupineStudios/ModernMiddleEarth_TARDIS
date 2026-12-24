package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.shadesmar.BeadSea;
import com.porcupinestudios.stormlight.shadesmar.BeadSettings;
import com.porcupinestudios.stormlight.shadesmar.BeadSouls;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shadesmar's sea of glass beads. Nothing stands on it: bodies sink and are smothered ({@link BeadSea}, which also moves
 * players in it); other creatures and things wade, slowed. An empty hand feels in it for a bead ({@link BeadSouls}).
 * Below Shadesmar's bead line it runs into empty blocks beside and under it, like water from an endless spring. Faces
 * between beads are not drawn. The ships and the plan: docs/plans/bead-ocean.md.
 */
public class BeadsBlock extends HalfTransparentBlock {
    public static final MapCodec<BeadsBlock> CODEC = simpleCodec(BeadsBlock::new);

    public BeadsBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends HalfTransparentBlock> codec() {
        return CODEC;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        entity.resetFallDistance();
        if (!(entity instanceof Player) && !entity.getType().is(BeadSea.DWELLERS)) {
            entity.makeStuckInBlock(state, new Vec3(0.7, 1.0, 0.7));
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.isEmpty() || hand != InteractionHand.MAIN_HAND) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel server) {
            BeadSouls.grab(server, player, pos);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!level.isClientSide && BeadSea.flows(level, pos, BeadSea.line(level))) {
            level.scheduleTick(pos, this, BeadSettings.get().flowTicks());
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level,
            BlockPos pos, BlockPos neighbourPos) {
        if (neighbour.isAir() && side != Direction.UP && level instanceof ServerLevel server
                && neighbourPos.getY() < BeadSea.line(server)) {
            level.scheduleTick(pos, this, BeadSettings.get().flowTicks());
        }
        return super.updateShape(state, side, neighbour, level, pos, neighbourPos);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BeadSea.flow(level, pos, BeadSea.line(level));
    }
}
