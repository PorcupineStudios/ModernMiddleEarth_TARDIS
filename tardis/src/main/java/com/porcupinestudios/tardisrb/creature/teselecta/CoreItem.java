package com.porcupinestudios.tardisrb.creature.teselecta;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

/** A commission: put down, it unfolds into a Teselecta of the player's own. */
public class CoreItem extends Item {
    public CoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide || context.getPlayer() == null) {
            return InteractionResult.SUCCESS;
        }
        BlockPos p = context.getClickedPos().relative(context.getClickedFace());
        Vec3 at = Vec3.atBottomCenterOf(p);
        Teselecta m = TeselectaContent.TESELECTA.get().create(context.getLevel());
        if (m == null || context.getLevel().dimension().equals(Fleet.DIMENSION)
                || !context.getLevel().noCollision(m.getType().getDimensions().makeBoundingBox(at))) {
            return InteractionResult.FAIL;
        }
        m.moveTo(at.x, at.y, at.z, context.getRotation() + 180, 0);
        m.tune();
        m.setHealth(m.getMaxHealth());
        m.setPower(TeselectaTuning.get().power().max() / 2);
        context.getLevel().addFreshEntity(m);
        m.claim(context.getPlayer());
        context.getLevel().playSound(null, p, SoundEvents.BEACON_POWER_SELECT, SoundSource.NEUTRAL, 1, 1.2F);
        context.getItemInHand().consume(1, context.getPlayer());
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
