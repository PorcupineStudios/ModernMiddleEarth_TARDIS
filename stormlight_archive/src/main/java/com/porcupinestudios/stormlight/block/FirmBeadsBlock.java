package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.SAContent;
import com.porcupinestudios.stormlight.shadesmar.BeadSettings;
import com.porcupinestudios.stormlight.shadesmar.BeadShaping;
import com.porcupinestudios.stormlight.weather.Highstorms;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Beads locked into a shape by Stormlight ({@link BeadShaping}). Its firmness runs down a step every
 * {@code firm_step_ticks}; on the last step it looks cracked, and then it is loose beads again (or nothing, above the
 * sea). An infused sphere touched to it, or a sneaking empty hand with Stormlight to spend, makes the whole shape firm.
 */
public class FirmBeadsBlock extends Block implements EntityBlock {
    public static final MapCodec<FirmBeadsBlock> CODEC = simpleCodec(FirmBeadsBlock::new);
    public static final int MOST = 7;
    public static final IntegerProperty FIRMNESS = IntegerProperty.create("firmness", 0, MOST);
    /** Whether it was part of the sea, and goes back to beads; what stands above the sea goes back to nothing. */
    public static final BooleanProperty SEA = BooleanProperty.create("sea");

    public FirmBeadsBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FIRMNESS, 3).setValue(SEA, true));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FIRMNESS, SEA);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FirmBeadsBlockEntity(pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!old.is(this)) {
            level.scheduleTick(pos, this, step(level.random));
        }
    }

    /** A little apart, so a shape comes to pieces rather than vanishing at once. */
    private static int step(RandomSource random) {
        int ticks = BeadSettings.get().firmStepTicks();
        return ticks + random.nextInt(Math.max(1, ticks / 10));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int firmness = state.getValue(FIRMNESS);
        if (firmness > 0) {
            level.setBlock(pos, state.setValue(FIRMNESS, firmness - 1), Block.UPDATE_CLIENTS);
            level.scheduleTick(pos, this, step(random));
            return;
        }
        level.setBlockAndUpdate(pos, (state.getValue(SEA) ? SAContent.BEADS.get() : Blocks.AIR).defaultBlockState());
        if (random.nextInt(4) == 0) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 0.8f, 0.7f);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean sphere = stack.is(Highstorms.SPHERE.get()) && Highstorms.infused(stack, level.getGameTime());
        boolean touch = hand == InteractionHand.MAIN_HAND && stack.isEmpty() && player.isShiftKeyDown();
        if (!sphere && !touch) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel server) {
            BeadShaping.renew(server, player, pos);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
