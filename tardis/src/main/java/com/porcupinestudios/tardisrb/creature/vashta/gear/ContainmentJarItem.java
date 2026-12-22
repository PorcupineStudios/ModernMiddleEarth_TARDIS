package com.porcupinestudios.tardisrb.creature.vashta.gear;

import com.porcupinestudios.tardisrb.creature.vashta.Shadowed;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaContent;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaSwarm;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaTuning;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Shuts a small swarm in glass, or, used in bright light, the shadow on yourself. Opened on the ground it lets the
 * swarm out again, on whoever is near.
 */
public class ContainmentJarItem extends Item {
    public ContainmentJarItem(Properties properties) {
        super(properties);
    }

    public static float mass(ItemStack stack) {
        return stack.getOrDefault(VashtaContent.JARRED, 0F);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        if (!(target instanceof VashtaSwarm swarm) || mass(stack) > 0) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer p) {
            if (swarm.mass() > VashtaTuning.get().gear().jarMass()) {
                p.displayClientMessage(Component.translatable("tardis_rb.vashta.jar.big"), true);
                return InteractionResult.CONSUME;
            }
            fill(p, stack, swarm.mass());
            swarm.discard();
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (mass(stack) > 0 || !(player instanceof ServerPlayer p)) {
            return InteractionResultHolder.pass(stack);
        }
        if (Shadowed.get(p).none()) {
            return InteractionResultHolder.pass(stack);
        }
        if (com.porcupinestudios.tardisrb.creature.vashta.Shade.light(level, p.blockPosition())
                < VashtaTuning.get().latch().starveLight()) {
            p.displayClientMessage(Component.translatable("tardis_rb.vashta.jar.dark"), true);
            return InteractionResultHolder.fail(stack);
        }
        fill(p, stack, Shadowed.remove(p));
        return InteractionResultHolder.success(p.getItemInHand(hand));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        float mass = mass(stack);
        if (mass <= 0) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            VashtaSwarm.release(level, Vec3.atBottomCenterOf(context.getClickedPos().relative(context.getClickedFace())),
                    mass, 0);
            level.playSound(null, context.getClickedPos(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8F, 1.2F);
            stack.shrink(1);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    private static void fill(ServerPlayer p, ItemStack empty, float mass) {
        ItemStack full = empty.copyWithCount(1);
        full.set(VashtaContent.JARRED, mass);
        empty.consume(1, p);
        if (!p.getInventory().add(full)) {
            p.drop(full, false);
        }
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1, 0.6F);
        VashtaContent.award(p, "bottled_dark");
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return mass(stack) > 0 ? 1 : super.getMaxStackSize(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(mass(stack) > 0 ? "item.tardis_rb.containment_jar.full" : getDescriptionId(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(mass(stack) > 0 ? "item.tardis_rb.containment_jar.full.tip"
                : "item.tardis_rb.containment_jar.tip").withStyle(ChatFormatting.GRAY));
    }
}
