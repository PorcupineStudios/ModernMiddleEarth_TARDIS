package com.porcupinestudios.stormlight.surge;

import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Division, unmaking. Held on a block it melts it apart and nothing drops; on a creature it burns through the very part
 * touched (the damage type {@code stormlight_archive:division}, in the tag {@code divides_carapace} that a greatshell's
 * plates give way to) and through worn armour. Its second mode is a furnace in the hand. Orders whose tier has heat
 * lose control if they hold it too long.
 */
public final class Division {
    private Division() {}

    /** One tick of unmaking what the player looks at. */
    static void unmake(ServerPlayer player, SurgeState s, SurgeTier t) {
        ServerLevel level = player.serverLevel();
        HitResult hit = Surges.aim(player, t.num("range", 5), Surges.CREATURES);
        if (hit instanceof EntityHitResult eh) {
            s.unmaking = null;
            if (s.heldTicks % t.count("hit_ticks", 10) == 0 && Surges.pay(player, t.num("hit_cost", 2))) {
                burn(level, player, eh.getEntity(), eh.getLocation(), t);
                strain(player, s, t, t.count("hit_ticks", 10));
            }
            return;
        }
        if (hit.getType() != HitResult.Type.BLOCK) {
            s.unmaking = null;
            return;
        }
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!pos.equals(s.unmaking)) {
            s.unmaking = pos;
            s.unmakeTicks = 0;
        }
        s.unmakeTicks++;
        level.sendParticles(ParticleTypes.SMOKE, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, 2, 0.1, 0.1,
                0.1, 0.01);
        float hardness = state.getDestroySpeed(level, pos);
        double need = Math.clamp(hardness * t.num("ticks_per_hardness", 2.5), t.num("min_ticks", 2), t.num("max_ticks", 60));
        if (hardness < 0 || state.is(Surges.IMMUNE) || s.unmakeTicks < need) {
            return;
        }
        s.unmaking = null;
        if (!Surges.pay(player, t.num("cost", 0.4) + hardness * t.num("cost_per_hardness", 0.3))
                || !unmake(player, pos)) {
            return;
        }
        strain(player, s, t, (int) need);
        if (level.random.nextDouble() < t.num("spill", 0)) {
            BlockPos beside = pos.relative(Direction.getRandom(level.random));
            if (level.getBlockState(beside).getDestroySpeed(level, beside) <= hardness) {
                unmake(player, beside);
            }
        }
    }

    /** Takes one block apart: gone, and nothing dropped (what a container held still falls out). */
    static boolean unmake(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        if (!Surges.mayChange(player, pos, state)) {
            return false;
        }
        level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.25, 0.25,
                0.25, 0.01);
        return level.removeBlock(pos, false);
    }

    private static void burn(ServerLevel level, ServerPlayer player, Entity target, Vec3 at, SurgeTier t) {
        target.hurt(Surges.damage(level, "division", player), (float) t.num("damage", 5));
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 10, 0.2, 0.2, 0.2, 0.03);
        level.playSound(null, target.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.6f, 1.5f);
        if (target instanceof LivingEntity l) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack worn = l.getItemBySlot(slot);
                if (slot.isArmor() && !worn.isEmpty()) {
                    worn.hurtAndBreak(t.count("armor_wear", 12), l, slot);
                }
            }
        }
    }

    /** One tick of the furnace in the hand: the block looked at, else what the main hand holds. */
    static void smelt(ServerPlayer player, SurgeState s, SurgeTier t) {
        int every = Math.max(1, t.count("smelt_ticks", 8));
        if (s.heldTicks % every != every - 1) {
            return;
        }
        ServerLevel level = player.serverLevel();
        HitResult hit = Surges.aim(player, t.num("range", 5), e -> false);
        if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = ((BlockHitResult) hit).getBlockPos();
            BlockState state = level.getBlockState(pos);
            ItemStack made = smelted(level, new ItemStack(state.getBlock()));
            if (made == null || !Surges.pay(player, t.num("smelt_cost", 1)) || !Surges.mayChange(player, pos, state)) {
                return;
            }
            if (made.getItem() instanceof BlockItem b) {
                level.setBlockAndUpdate(pos, b.getBlock().defaultBlockState());
            } else {
                level.removeBlock(pos, false);
                Block.popResource(level, pos, made);
            }
            level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.4, 0.4, 0.4,
                    0.01);
        } else {
            ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
            ItemStack made = smelted(level, held);
            if (made == null || !Surges.pay(player, t.num("smelt_cost", 1))) {
                return;
            }
            held.shrink(1);
            if (!player.getInventory().add(made)) {
                player.drop(made, false);
            }
        }
        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4f, 1.6f);
        strain(player, s, t, every);
    }

    @Nullable
    static ItemStack smelted(ServerLevel level, ItemStack from) {
        if (from.isEmpty()) {
            return null;
        }
        SingleRecipeInput in = new SingleRecipeInput(from.copyWithCount(1));
        Optional<ItemStack> made = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, in, level)
                .map(r -> r.value().assemble(in, level.registryAccess()));
        return made.filter(m -> !m.isEmpty()).orElse(null);
    }

    /** Using it heats it; past 1, each use may scorch the Radiant and set fire to what is near. */
    static void strain(ServerPlayer player, SurgeState s, SurgeTier t, int ticks) {
        double per = t.num("heat_per_second", 0);
        if (per <= 0) {
            return;
        }
        boolean was = s.heat > 1;
        s.heat = Math.min(2, s.heat + (per + t.num("cool_per_second", 0.35)) * ticks / 20.0);
        if (s.heat <= 1) {
            return;
        }
        if (!was) {
            Surges.say(player, "division_slipping");
        }
        ServerLevel level = player.serverLevel();
        if (level.random.nextDouble() < t.num("scorch_chance", 0)) {
            scorch(level, player, t);
        }
    }

    static void scorch(ServerLevel level, ServerPlayer player, SurgeTier t) {
        player.hurt(Surges.damage(level, "scorched", null), (float) t.num("scorch_damage", 2));
        player.igniteForSeconds(2);
        int r = t.count("scorch_fire_radius", 2);
        for (int i = 0; i < 3; i++) {
            BlockPos p = player.blockPosition().offset(level.random.nextInt(2 * r + 1) - r, level.random.nextInt(3) - 1,
                    level.random.nextInt(2 * r + 1) - r);
            if (level.isEmptyBlock(p) && player.mayBuild() && level.mayInteract(player, p)
                    && BaseFireBlock.canBePlacedAt(level, p, Direction.UP)) {
                level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p));
            }
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8f, 0.8f);
    }

    static void cool(ServerPlayer player, SurgeState s) {
        SurgeTier t = s.tier(Surge.DIVISION);
        s.heat = Math.max(0, s.heat - (t == null ? 0.35 : t.num("cool_per_second", 0.35)) / 20);
    }
}
