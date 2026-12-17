package com.porcupinestudios.stormlight.block;

import com.mojang.serialization.MapCodec;
import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Crustspine (canon, Words of Radiance ch. 13: seen from a wagon in the southern Frostlands; docs/plans/roshar-regions/frostlands.md):
 * a shrub of brittle, twisted branches that look like sandstone, tall enough to reach from a wagon seat, each branch
 * tipped with tiny green leaves that pull back into the stalk (what makes them pull in is our guess: something coming near). Ours: a stalk two to four
 * blocks high, one block per segment stacked on the one below; its leaves draw in like the other plants that pull in
 * ({@link RetractingPlantBlock#DRAWN}, set only on the client by {@code client/StonegrassMotion}). It is brittle: something
 * running or riding through it (faster than {@code crustspine_snap_speed} blocks a tick, in
 * {@code stormlight/plants.json}) snaps the segment, and everything above it crumbles. The snapping is our guess.
 */
public class CrustspineBlock extends RetractingPlantBlock {
    public static final MapCodec<CrustspineBlock> CODEC = simpleCodec(CrustspineBlock::new);

    public CrustspineBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(this) || super.canSurvive(state, level, pos);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (level.isClientSide || !(entity instanceof LivingEntity)) {
            return;
        }
        Entity mover = entity.getVehicle() != null ? entity.getRootVehicle() : entity;
        var v = mover.getDeltaMovement();
        double speed = PlantSettings.get().crustspineSnapSpeed();
        if (v.x * v.x + v.z * v.z > speed * speed) {
            snap(level, pos);
        }
    }

    /** Snaps the stalk at this segment: it breaks with no drop, and the segments above lose their footing and crumble. */
    public static void snap(Level level, BlockPos pos) {
        level.destroyBlock(pos, false);
    }
}
