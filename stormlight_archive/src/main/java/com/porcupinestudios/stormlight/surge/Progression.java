package com.porcupinestudios.stormlight.surge;

import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * Progression, growth and healing. Held, it mends whoever the player looks at, else themselves; a tier with
 * {@code deep} also cures what ails them and lifts curses. Its second mode grows the plants round a place.
 */
public final class Progression {
    /** What deep healing cures. */
    static final TagKey<MobEffect> CURES = TagKey.create(Registries.MOB_EFFECT, StormlightArchive.id("progression_cures"));
    /** Plants-in-name that growing would only litter (grass blocks, moss). */
    static final TagKey<Block> SKIPPED = TagKey.create(Registries.BLOCK, StormlightArchive.id("growth_skipped"));

    private Progression() {}

    static void heal(ServerPlayer player, SurgeState s, SurgeTier t) {
        int pulse = Math.max(1, t.count("pulse_ticks", 10));
        if (t.num("still", 0) > 0 && player.getKnownMovement().horizontalDistanceSqr() > 1e-3) {
            s.heldTicks = 0; // the deep kind wants stillness
            s.cureTicks = 0;
            return;
        }
        if (s.heldTicks % pulse != pulse - 1) {
            return;
        }
        LivingEntity who = player;
        if (Surges.aim(player, t.num("range", 5), Surges.CREATURES) instanceof EntityHitResult eh) {
            Entity e = eh.getEntity() instanceof PartEntity<?> p ? p.getParent() : eh.getEntity();
            if (e instanceof LivingEntity l) {
                who = l;
            }
        }
        mend(player, who, s, t, pulse);
    }

    /** One pulse of healing; whether it did anything. */
    static boolean mend(ServerPlayer player, LivingEntity who, SurgeState s, SurgeTier t, int pulse) {
        ServerLevel level = player.serverLevel();
        int deep = t.count("deep", 0);
        boolean did = false;
        float give = (float) Math.min(t.num("heal", 1), who.getMaxHealth() - who.getHealth());
        if (give > 0.01f && Surges.pay(player, give * t.num("cost_per_health", 1))) {
            who.heal(give);
            did = true;
        }
        if (deep > 0) {
            List<Holder<MobEffect>> ills = who.getActiveEffects().stream().map(MobEffectInstance::getEffect)
                    .filter(h -> h.is(CURES)).toList();
            if (!ills.isEmpty() && Surges.pay(player, t.num("cure_cost", 6))) {
                ills.forEach(who::removeEffect);
                did = true;
            }
            s.cureTicks += pulse;
            if (deep > 1 && s.cureTicks >= t.count("cure_ticks", 60)) {
                s.cureTicks = 0;
                did |= liftCurse(player, who, t);
            }
        }
        if (did) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, who.getX(), who.getY(0.5), who.getZ(), 6, who.getBbWidth() / 2,
                    who.getBbHeight() / 3, who.getBbWidth() / 2, 0);
            level.playSound(null, who.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7f, 1.2f);
        }
        return did;
    }

    /** Takes one curse from what they wear or hold. */
    private static boolean liftCurse(ServerPlayer player, LivingEntity who, SurgeTier t) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = who.getItemBySlot(slot);
            for (var ench : stack.getEnchantments().keySet()) {
                if (ench.is(EnchantmentTags.CURSE)) {
                    if (!Surges.pay(player, t.num("cure_cost", 6))) {
                        return false;
                    }
                    EnchantmentHelper.updateEnchantments(stack, m -> m.set(ench, 0));
                    return true;
                }
            }
        }
        return false;
    }

    static boolean grow(ServerPlayer player, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        HitResult hit = Surges.aim(player, t.num("grow_range", 6), e -> false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        int r = t.count("grow_radius", 2);
        BlockPos at = BlockPos.containing(hit.getLocation());
        boolean grew = false;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -1, -r), at.offset(r, 1, r))) {
            for (int i = 0; i < t.count("grow_steps", 1); i++) {
                BlockState state = level.getBlockState(p);
                if (state.is(SKIPPED) || !(state.getBlock() instanceof BonemealableBlock plant)
                        || !plant.isValidBonemealTarget(level, p, state) || !level.mayInteract(player, p)) {
                    break;
                }
                if (!Surges.pay(player, t.num("grow_cost", 1))) {
                    return grew;
                }
                plant.performBonemeal(level, level.random, p.immutable(), state);
                level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_AND_SOUND_PLANT_GROWTH, p, 8);
                grew = true;
            }
        }
        return grew;
    }
}
