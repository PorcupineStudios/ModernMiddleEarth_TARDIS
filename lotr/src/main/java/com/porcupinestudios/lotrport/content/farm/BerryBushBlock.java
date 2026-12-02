package com.porcupinestudios.lotrport.content.farm;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A berry bush (LOTRBlockBerryBush). LOTR kept "has berries" in the metadata; here the ripe and the bare bush are two
 * blocks. A bare bush grows berries on random ticks (chance growth / {@code berry_divisor}, in light); right-clicking a
 * ripe one picks {@code berry_min}-{@code berry_max} berries and leaves it bare. Bone meal ripens it.
 */
public class BerryBushBlock extends Block implements BonemealableBlock {
    private final String ripe;
    private final String bare;
    private final String berries;
    private final boolean hasBerries;

    public BerryBushBlock(Properties properties, String ripe, String bare, String berries, boolean hasBerries) {
        super(properties);
        this.ripe = ripe;
        this.bare = bare;
        this.berries = berries;
        this.hasBerries = hasBerries;
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(p -> new BerryBushBlock(p, ripe, bare, berries, hasBerries));
    }

    /** Needs soil below, so worldgen's would_survive filter rejects mid-air spots and the bush drops when its ground goes. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return below.is(BlockTags.DIRT) || below.is(Blocks.FARMLAND) || below.getBlock() instanceof BerryBushBlock;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level,
            BlockPos pos, BlockPos otherPos) {
        return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, other, level, pos, otherPos);
    }

    public boolean hasBerries() {
        return hasBerries;
    }

    /** Eaten by an animal: bare, no berries dropped. */
    public void strip(Level level, BlockPos pos) {
        level.setBlock(pos, Farming.block("lotr_port:" + bare).defaultBlockState(), 3);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !hasBerries;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (Farming.lit(level, pos)
                && com.porcupinestudios.lotrport.season.Crops.grows(level, pos, state.getBlock(), random)
                && random.nextFloat() < Farming.growth(level, pos) / Farming.settings().berryDivisor()) {
            ripen(level, pos);
        }
    }

    private void ripen(Level level, BlockPos pos) {
        level.setBlock(pos, Farming.block("lotr_port:" + ripe).defaultBlockState(), 3);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!hasBerries) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            Farming.Settings s = Farming.settings();
            Farming.drop(level, pos, Farming.item(berries), s.berryMin() + level.random.nextInt(
                    Math.max(1, s.berryMax() - s.berryMin() + 1)));
            level.setBlock(pos, Farming.block("lotr_port:" + bare).defaultBlockState(), 3);
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1f,
                    0.8f + level.random.nextFloat() * 0.4f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return !hasBerries;
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return true;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        ripen(level, pos);
    }
}
