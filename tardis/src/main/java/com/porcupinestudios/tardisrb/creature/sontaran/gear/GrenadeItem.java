package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A Sontaran grenade in a player's hand. */
public final class GrenadeItem extends Item {
    public GrenadeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            Grenade g = new Grenade(player);
            g.setItem(stack);
            g.shootFromRotation(player, player.getXRot(), player.getYRot(), -10, 0.9f, 0.5f);
            level.addFreshEntity(g);
            player.getCooldowns().addCooldown(this, SontaranData.settings().grenade().cooldown() / 4);
            stack.consume(1, player);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
