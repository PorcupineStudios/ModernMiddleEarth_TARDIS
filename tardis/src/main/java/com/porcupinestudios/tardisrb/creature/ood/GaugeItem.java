package com.porcupinestudios.tardisrb.creature.ood;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Reads the telepathic field while held: "Basic 5", its colour by what the Ood will do at that level. */
final class GaugeItem extends TipItem {
    GaugeItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level.getGameTime() % 20 == 0 && holder instanceof ServerPlayer p
                && (selected || p.getOffhandItem() == stack)) {
            p.displayClientMessage(read((ServerLevel) level, p), true);
        }
    }

    static Component read(ServerLevel level, ServerPlayer p) {
        double felt = OodSong.felt(level, p.blockPosition());
        OodTuning.Field f = OodData.tuning().field();
        if (felt <= 0) {
            return Component.translatable("ood.tardis_rb.gauge.damped").withStyle(ChatFormatting.DARK_GRAY);
        }
        String state = felt >= f.psychic() ? "psychic" : felt >= f.redEye() ? "red_eye" : felt >= f.uneasy() ? "uneasy"
                : "calm";
        ChatFormatting colour = switch (state) {
            case "psychic" -> ChatFormatting.DARK_RED;
            case "red_eye" -> ChatFormatting.RED;
            case "uneasy" -> ChatFormatting.GOLD;
            default -> ChatFormatting.AQUA;
        };
        return Component.translatable("ood.tardis_rb.gauge", Math.round(felt),
                Component.translatable("ood.tardis_rb.gauge." + state)).withStyle(colour);
    }
}
