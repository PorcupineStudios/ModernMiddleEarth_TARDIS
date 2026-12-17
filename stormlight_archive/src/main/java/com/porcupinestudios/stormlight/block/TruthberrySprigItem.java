package com.porcupinestudios.stormlight.block;

import com.porcupinestudios.stormlight.weather.PlantSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Truthberry stalks and leaves (docs/plans/roshar-regions/makabak.md; canon: the berries are harmless, but smoke from
 * the burnt stalks and leaves intoxicates). Used on a lit campfire, the sprig burns and leaves a cloud of smoke that
 * makes whoever breathes it reel (nausea; how long and how wide: plants.json).
 */
public class TruthberrySprigItem extends Item {
    public TruthberrySprigItem() {
        super(new Item.Properties());
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (!CampfireBlock.isLitCampfire(state)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            PlantSettings s = PlantSettings.get();
            AreaEffectCloud cloud = new AreaEffectCloud(level, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            cloud.setRadius(s.truthSmokeRadius());
            cloud.setDuration(s.truthSmokeTicks());
            cloud.setRadiusPerTick(0);
            cloud.setParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE);
            cloud.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0));
            level.addFreshEntity(cloud);
            ctx.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
