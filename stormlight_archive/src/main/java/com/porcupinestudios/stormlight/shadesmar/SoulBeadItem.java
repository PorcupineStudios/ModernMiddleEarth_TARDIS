package com.porcupinestudios.stormlight.shadesmar;

import com.porcupinestudios.stormlight.SAContent;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

/** One bead, the soul of an object ({@link BeadSouls}). Used on the beads, it shapes them ({@link BeadShaping}). */
public class SoulBeadItem extends Item {
    public SoulBeadItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(Block object) {
        ItemStack stack = new ItemStack(ShadesmarBeads.SOUL_BEAD.get());
        stack.set(ShadesmarBeads.SOUL.get(), BuiltInRegistries.BLOCK.getKey(object));
        return stack;
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation object = stack.get(ShadesmarBeads.SOUL.get());
        return object == null ? super.getName(stack)
                : Component.translatable("item.stormlight_archive.soul_bead.of", BuiltInRegistries.BLOCK.get(object).getName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.stormlight_archive.soul_bead.tip").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        ResourceLocation object = context.getItemInHand().get(ShadesmarBeads.SOUL.get());
        if (player == null || object == null || !context.getLevel().getBlockState(pos).is(SAContent.BEADS.get())) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            BeadSouls.Soul soul = BeadSouls.of(BuiltInRegistries.BLOCK.get(object));
            BeadShaping.Result result = soul == null ? null
                    : BeadShaping.shape(level, player, soul, object, pos, player.getDirection());
            if (result == BeadShaping.Result.SHAPED) {
                player.getCooldowns().addCooldown(this, BeadSettings.get().shapeCooldown());
            } else {
                String why = result == null ? "no_shape" : result.name().toLowerCase(java.util.Locale.ROOT);
                player.displayClientMessage(Component.translatable("message.stormlight_archive.shape." + why), true);
            }
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }
}
