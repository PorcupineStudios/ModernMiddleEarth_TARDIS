package com.porcupinestudios.tardisrb.creature.vashta.gear;

import com.porcupinestudios.tardisrb.creature.vashta.HiveDirector;
import com.porcupinestudios.tardisrb.creature.vashta.HiveMemory;
import com.porcupinestudios.tardisrb.creature.vashta.Shadowed;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaContent;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaSwarm;
import com.porcupinestudios.tardisrb.creature.vashta.VashtaTuning;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Held, it counts your shadows, ticks faster the nearer a swarm is and says which way, and tells how strong the hive
 * under you is and whether it lets you pass.
 */
public class ShadowCounterItem extends Item {
    /** Seen from a player looking ahead, clockwise from in front. */
    private static final String[] ARROWS = {"\u2191", "\u2197", "\u2192", "\u2198", "\u2193", "\u2199", "\u2190", "\u2196"};

    public ShadowCounterItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(holder instanceof ServerPlayer p) || !(selected || p.getOffhandItem() == stack)) {
            return;
        }
        double range = VashtaTuning.get().gear().counterRange();
        long time = level.getGameTime();
        if (time % 3 != 0) {
            return;
        }
        VashtaSwarm near = level.getEntitiesOfClass(VashtaSwarm.class, p.getBoundingBox().inflate(range)).stream()
                .min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
        double d = near == null ? range : Math.min(range, near.distanceTo(p));
        int every = 3 * (1 + (int) (d / 4));
        if (near != null && time % every == 0) {
            level.playSound(null, p, VashtaContent.TICK.get(), SoundSource.PLAYERS, 0.4F,
                    1.4F - 0.6F * (float) (d / range));
        }
        if (time % 9 == 0) {
            p.displayClientMessage(read(p, near, d), true);
        }
    }

    private static Component read(ServerPlayer p, VashtaSwarm near, double d) {
        int shadows = Shadowed.get(p).none() ? 1 : 2;
        MutableComponent line = Component.translatable("tardis_rb.vashta.counter.shadows", shadows)
                .withStyle(shadows > 1 ? ChatFormatting.RED : ChatFormatting.GRAY);
        line.append(Component.literal("   "));
        if (near == null) {
            line.append(Component.translatable("tardis_rb.vashta.counter.clear").withStyle(ChatFormatting.DARK_GRAY));
        } else {
            double to = Math.toDegrees(Mth.atan2(near.getZ() - p.getZ(), near.getX() - p.getX())) - 90 - p.getYRot();
            String arrow = ARROWS[Math.floorMod((int) Math.round(to / 45), 8)];
            line.append(Component.translatable("tardis_rb.vashta.counter.swarm", arrow, Math.round(d))
                    .withStyle(d < 10 ? ChatFormatting.RED : ChatFormatting.GOLD));
        }
        HiveDirector.hive(p).ifPresent(h -> {
            boolean spared = HiveMemory.get(p.server).spares(h.id(), p);
            line.append(Component.literal("   ")).append(Component.translatable(spared
                    ? "tardis_rb.vashta.counter.spared" : "tardis_rb.vashta.counter.hive",
                    Math.round(h.strength() * 100)).withStyle(spared ? ChatFormatting.GREEN : ChatFormatting.DARK_PURPLE));
        });
        return line;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.shadow_counter.tip").withStyle(ChatFormatting.GRAY));
    }
}
