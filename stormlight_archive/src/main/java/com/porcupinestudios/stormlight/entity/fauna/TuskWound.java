package com.porcupinestudios.stormlight.entity.fauna;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;

/**
 * A whitespine's tusk broken off in the wound (canon: they snap off in what they gore, and are prized). It bleeds,
 * harder for each tusk in it (the amplifier), and slows; when it ends the tusks work loose and fall at the wearer's
 * feet. Milk pulls them out early, and they drop then too. Numbers: {@code fauna/whitespine.json} (wound_).
 */
public final class TuskWound extends MobEffect {
    private static final FaunaTuning T = FaunaTuning.of("whitespine");

    TuskWound() {
        super(MobEffectCategory.HARMFUL, 0xD8D0BC);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        int every = Math.max(5, T.ticks("wound_bleed_ticks", 50) >> Math.min(amplifier, 3));
        return duration % every == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity e, int amplifier) {
        if (e.level() instanceof ServerLevel sl) {
            e.hurt(e.damageSources().generic(), (float) T.num("wound_bleed_damage", 1.0));
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                    e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), 4, 0.2, 0.2, 0.2, 0.05);
        }
        return true;
    }

    /** Wounds end: the tusks in them come out where the wounded stands. */
    static void register() {
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Expired e) -> {
            if (e.getEffectInstance() != null && e.getEffectInstance().is(Fauna.TUSK_WOUND)) {
                drop(e.getEntity(), e.getEffectInstance().getAmplifier() + 1);
            }
        });
        NeoForge.EVENT_BUS.addListener((MobEffectEvent.Remove e) -> {
            if (e.getEffectInstance() != null && e.getEffectInstance().is(Fauna.TUSK_WOUND)) {
                drop(e.getEntity(), e.getEffectInstance().getAmplifier() + 1);
            }
        });
    }

    private static void drop(LivingEntity e, int tusks) {
        if (e.level().isClientSide || tusks <= 0) {
            return;
        }
        ItemEntity item = new ItemEntity(e.level(), e.getX(), e.getY() + 0.3, e.getZ(),
                new ItemStack(Fauna.WHITESPINE_TUSK.get(), tusks));
        item.setDefaultPickUpDelay();
        e.level().addFreshEntity(item);
    }
}
