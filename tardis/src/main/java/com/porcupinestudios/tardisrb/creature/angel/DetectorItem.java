package com.porcupinestudios.tardisrb.creature.angel;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * The Timey-Wimey Detector: goes ding when there's stuff. Held, it dings faster the closer the nearest creature that
 * meddles with time is ({@code #tardis_rb:timey_wimey}); a statue is not stuff. It says how near, never where.
 */
public class DetectorItem extends Item {
    public DetectorItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(level instanceof ServerLevel l) || !(entity instanceof ServerPlayer p)
                || !selected && p.getOffhandItem() != stack || p.tickCount % 4 != 0) {
            return;
        }
        double range = AngelTuning.get().gear().detector();
        double near = nearest(l, p, range);
        if (near > range) {
            return;
        }
        // from a ding every four seconds at the edge to five a second beside it
        int every = 4 * Math.max(1, (int) Math.round(near / range * 20));
        if (p.tickCount % every == 0) {
            l.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.6F,
                    (float) (1.8 - near / range));
        }
    }

    /** Blocks to the nearest stuff, or far more than its range. */
    static double nearest(ServerLevel level, ServerPlayer p, double range) {
        return level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(range), e -> e.getType()
                        .is(AngelContent.TIMEY_WIMEY) && !(e instanceof WeepingAngel a && a.isStatue()))
                .stream().mapToDouble(p::distanceTo).min().orElse(Double.MAX_VALUE);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.tardis_rb.timey_wimey_detector.tip").withStyle(ChatFormatting.GRAY));
    }
}
