package com.porcupinestudios.tardisrb.creature.silurian;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A warrior's heat ray in a player's hand. It has no ammunition: it soaks up warmth, and stays empty in the cold. */
public final class HeatRayItem extends Item {
    public HeatRayItem(Properties properties) {
        super(properties);
    }

    /** Shots left; a ray nobody has fired is full. */
    static int shots(ItemStack stack) {
        int full = SilurianData.settings().ray().shots();
        return Math.min(full, stack.getOrDefault(Silurians.SHOTS.get(), full));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (shots(stack) <= 0 && !player.isCreative()) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("tardis_rb.silurian.ray_cold"), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        player.getCooldowns().addCooldown(this, 12);
        if (level instanceof ServerLevel server) {
            Vec3 way = player.getViewVector(1);
            HeatRay.fire(server, player, player.getEyePosition().add(way.scale(0.6)).subtract(0, 0.15, 0), way,
                    SilurianData.settings().ray().damage());
            if (!player.isCreative()) {
                stack.set(Silurians.SHOTS.get(), shots(stack) - 1);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        SilurianSettings.Ray ray = SilurianData.settings().ray();
        if (level.isClientSide || shots(stack) >= ray.shots() || level.getGameTime() % 20 != 0) {
            return;
        }
        float over = BodyHeat.ambient(level, holder.blockPosition()) + (holder.isOnFire() ? 40 : 0) - ray.warm();
        // a shot every {@code refill} ticks when just warm enough, twice as fast 15 degrees over that
        if (over > 0 && level.random.nextFloat() < 20F / ray.refill() * (1 + over / 15)) {
            stack.set(Silurians.SHOTS.get(), shots(stack) + 1);
        }
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || !before.is(after.getItem());
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return stack.has(Silurians.SHOTS.get());
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13F * shots(stack) / SilurianData.settings().ray().shots());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFF7A2A;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.heat_ray.tip").withStyle(ChatFormatting.GRAY));
    }
}
