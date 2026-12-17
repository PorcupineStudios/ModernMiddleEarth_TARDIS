package com.porcupinestudios.ringrealms.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringrealms.RRContent;
import com.porcupinestudios.ringrealms.net.RRNet;
import com.porcupinestudios.ringrealms.sim.ColonyAccess;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * The Building Plaque as an item. Plan first (plan {@code ring-realms-ux.md}, slice 3): right-click the air to choose
 * what the building will be; the plaque then remembers it ("Building Plaque: House"), shows the type's requirements
 * ticked live where you stand while you hold it, and registers the building as soon as it is hung where they are met
 * (or later by itself, the moment they are). Still the player choosing, only earlier (Aaron, 2026-12-03: types are
 * chosen, never detected). Shift-right-click the air forgets the plan. An unplanned plaque works as before.
 */
public class PlaqueItem extends BlockItem {
    /** The type a plaque was planned as: its key ({@code room:<id>} / {@code site:<id>}) and name, for the tooltip. */
    public record Planned(String key, String name) {
        public static final Codec<Planned> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("key").forGetter(Planned::key),
                Codec.STRING.fieldOf("name").forGetter(Planned::name))
                .apply(i, Planned::new));
        public static final StreamCodec<ByteBuf, Planned> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Planned::key,
                ByteBufCodecs.STRING_UTF8, Planned::name,
                Planned::new);
    }

    public PlaqueItem(Block block, Properties properties) {
        super(block, properties);
    }

    public static Planned planned(ItemStack stack) {
        return stack.get(RRContent.PLANNED.get());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            if (player.isShiftKeyDown()) {
                if (planned(stack) != null) {
                    stack.remove(RRContent.PLANNED.get());
                    sp.displayClientMessage(Component.translatable("ringrealms.plan.forgot"), true);
                }
            } else {
                ColonyAccess.which(sp.getServer(), sp.level().dimension(), sp.blockPosition(), sp.getUUID())
                        .filter(c -> RRNet.mayManage(sp, c))
                        .ifPresentOrElse(c -> RRNet.openPlan(sp, c),
                                () -> sp.displayClientMessage(Component.translatable("ringrealms.marker.no_colony"),
                                        true));
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public Component getName(ItemStack stack) {
        Planned p = planned(stack);
        return p == null ? super.getName(stack)
                : Component.translatable("item.ringrealms.building_plaque.planned", p.name());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(planned(stack) == null ? "item.ringrealms.building_plaque.tip"
                : "item.ringrealms.building_plaque.planned_tip").withStyle(ChatFormatting.GRAY));
    }
}
