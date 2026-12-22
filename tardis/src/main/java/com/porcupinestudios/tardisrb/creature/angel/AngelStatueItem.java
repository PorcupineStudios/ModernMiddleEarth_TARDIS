package com.porcupinestudios.tardisrb.creature.angel;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** A carved angel, facing whoever sets it down. Only a statue. For now. */
public class AngelStatueItem extends Item {
    public AngelStatueItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockPlaceContext place = new BlockPlaceContext(context);
        BlockPos at = place.getClickedPos();
        if (!place.canPlace()) {
            return InteractionResult.FAIL;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.sidedSuccess(true);
        }
        WeepingAngel a = AngelContent.ANGEL.get().create(level);
        if (a == null) {
            return InteractionResult.FAIL;
        }
        a.setStatue(true);
        // turned in eighths, as a player lines a garden of them up
        a.moveTo(Vec3.atBottomCenterOf(at), Mth.floor((context.getRotation() + 180 + 22.5F) / 45) * 45F, 0);
        if (!level.noCollision(a)) {
            return InteractionResult.FAIL;
        }
        level.addFreshEntityWithPassengers(a);
        level.playSound(null, at, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1, 0.7F);
        context.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
