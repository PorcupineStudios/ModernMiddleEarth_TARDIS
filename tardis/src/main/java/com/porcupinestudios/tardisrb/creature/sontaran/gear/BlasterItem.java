package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranSettings;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The Sontaran blaster. Soldiers' never run dry; a player's holds a cell's worth of shots and reloads from the bag. */
public final class BlasterItem extends Item {
    public BlasterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.consume(stack);
        }
        var rules = SontaranData.settings().blaster();
        Charge charge = stack.getOrDefault(Sontarans.CHARGE.get(), Charge.EMPTY);
        if (charge.left() <= 0 && !player.hasInfiniteMaterials()) {
            ItemStack cell = findCell(player);
            if (cell.isEmpty()) {
                player.displayClientMessage(Component.translatable("tardis_rb.sontaran.blaster.empty"), true);
                level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.DISPENSER_FAIL,
                        player.getSoundSource(), 0.6f, 1.6f);
                player.getCooldowns().addCooldown(this, 10);
                return InteractionResultHolder.fail(stack);
            }
            cell.shrink(1);
            stack.set(Sontarans.CHARGE.get(), new Charge(rules.charge(), rules.charge()));
            level.playSound(null, player.blockPosition(), Sontarans.RELOAD.get(), player.getSoundSource(), 0.8f, 1f);
            player.getCooldowns().addCooldown(this, 20);
            return InteractionResultHolder.consume(stack);
        }
        if (!player.hasInfiniteMaterials()) {
            stack.set(Sontarans.CHARGE.get(), new Charge(charge.left() - 1, charge.full()));
        }
        shoot(player, player.getLookAngle(), rules, 0);
        player.getCooldowns().addCooldown(this, rules.cooldown());
        return InteractionResultHolder.consume(stack);
    }

    private static ItemStack findCell(Player player) {
        for (ItemStack s : player.getInventory().items) {
            if (s.is(Sontarans.CELL.get())) {
                return s;
            }
        }
        return player.getOffhandItem().is(Sontarans.CELL.get()) ? player.getOffhandItem() : ItemStack.EMPTY;
    }

    /** A soldier's shot at a target's middle. */
    public static void shootAt(LivingEntity shooter, LivingEntity target, SontaranSettings.Blaster rules) {
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.6, 0).subtract(shooter.getEyePosition());
        shoot(shooter, to, rules, rules.spread());
    }

    private static void shoot(LivingEntity shooter, Vec3 direction, SontaranSettings.Blaster rules, float spread) {
        BlasterBolt bolt = new BlasterBolt(shooter, rules);
        bolt.shoot(direction.x, direction.y, direction.z, rules.speed(), spread);
        shooter.level().addFreshEntity(bolt);
        shooter.level().playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), Sontarans.BLAST.get(),
                shooter.getSoundSource(), 1f, 0.95f + shooter.getRandom().nextFloat() * 0.1f);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        Charge c = stack.get(Sontarans.CHARGE.get());
        return c != null && c.full() > 0 && c.left() < c.full();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        Charge c = stack.getOrDefault(Sontarans.CHARGE.get(), Charge.EMPTY);
        return c.full() == 0 ? 0 : Mth.ceil(13f * c.left() / c.full());
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFF5A28;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack old, ItemStack now, boolean slotChanged) {
        return slotChanged || !old.is(now.getItem());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Charge c = stack.getOrDefault(Sontarans.CHARGE.get(), Charge.EMPTY);
        lines.add(Component.translatable("tardis_rb.sontaran.blaster.charge", c.left()).withStyle(
                net.minecraft.ChatFormatting.GRAY));
    }
}
