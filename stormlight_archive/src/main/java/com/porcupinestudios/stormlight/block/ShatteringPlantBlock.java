package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A brittle Shadesmar plant (docs/plans/roshar-regions/shadesmar.md; canon: many of its glass and crystal plants
 * shatter when walked through). A creature moving through it breaks it with a crash of glass, leaving a stub of
 * shards ({@link #SHATTERED}) that slowly grows back ({@code shatter_regrow_chance} per random tick in
 * {@code data/stormlight_archive/stormlight/plants.json}); one creeping through, sneaking, can spare it
 * ({@code shatter_spare_sneaking}). The regrowth and the sneaking are our guesses.
 */
public class ShatteringPlantBlock extends RockPlantBlock {
    public static final MapCodec<ShatteringPlantBlock> CODEC = simpleCodec(ShatteringPlantBlock::new);
    public static final BooleanProperty SHATTERED = BooleanProperty.create("shattered");
    private static final VoxelShape STUB = Block.box(3, 0, 3, 13, 3, 13);

    public ShatteringPlantBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SHATTERED, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SHATTERED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(SHATTERED) ? STUB : super.getShape(state, level, pos, context);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || state.getValue(SHATTERED) || !(entity instanceof LivingEntity living)) {
            return;
        }
        if (living.isShiftKeyDown() && PlantSettings.get().shatterSpareSneaking()) {
            return;
        }
        var v = entity.getDeltaMovement();
        if (v.x * v.x + v.z * v.z < 1.0e-4 && v.y > -0.1) {
            return; // standing still in it
        }
        shatter(level, pos, state);
    }

    /** Breaks the plant into its stub, with the glass-breaking sound and shards. */
    public static void shatter(Level level, BlockPos pos, BlockState state) {
        level.levelEvent(2001, pos, Block.getId(state));
        level.setBlock(pos, state.setValue(SHATTERED, true), Block.UPDATE_ALL);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(SHATTERED);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextDouble() < PlantSettings.get().shatterRegrowChance()) {
            level.setBlock(pos, state.setValue(SHATTERED, false), Block.UPDATE_ALL);
        }
    }
}
