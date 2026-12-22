package com.porcupinestudios.tardisrb.creature.vashta;

import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/** What they eat, and what they leave. */
public final class Prey {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            TardisRB.id("vashta_nerada"));
    /** Things with no flesh on them: skeletons, golems, machines. */
    public static final TagKey<EntityType<?>> INEDIBLE = TagKey.create(Registries.ENTITY_TYPE,
            TardisRB.id("vashta_inedible"));
    public static final TagKey<Item> MEAT = TagKey.create(Registries.ITEM, TardisRB.id("vashta_meat"));

    private Prey() {}

    public static boolean edible(LivingEntity e) {
        return e.isAlive() && !e.getType().is(INEDIBLE) && !e.isSpectator()
                && !(e instanceof Player p && p.getAbilities().invulnerable);
    }

    public static DamageSource damage(Entity by) {
        return new DamageSource(type(by.level()), by);
    }

    /** Eaten by one's own shadow. */
    static DamageSource damage(Level level) {
        return new DamageSource(type(level));
    }

    private static Holder<DamageType> type(Level level) {
        return level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE);
    }

    /** Strips one item of a stack of meat on the ground to a bone. */
    static void strip(ItemEntity item) {
        ServerLevel level = (ServerLevel) item.level();
        ItemStack stack = item.getItem();
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, stack.copyWithCount(1)), item.getX(),
                item.getY() + 0.2, item.getZ(), 12, 0.15, 0.1, 0.15, 0.05);
        level.playSound(null, item.blockPosition(), VashtaContent.STRIP.get(), SoundSource.HOSTILE, 0.7F,
                1.1F + level.random.nextFloat() * 0.3F);
        ItemStack rest = stack.copyWithCount(stack.getCount() - 1);
        if (rest.isEmpty()) {
            item.setItem(new ItemStack(Items.BONE));
        } else {
            item.setItem(rest);
            level.addFreshEntity(new ItemEntity(level, item.getX(), item.getY(), item.getZ(),
                    new ItemStack(Items.BONE)));
        }
    }

    /** A body they fed on leaves bones, never meat or hide. */
    static void drops(LivingDropsEvent event) {
        if (!event.getSource().is(DAMAGE) || event.getEntity() instanceof Player) {
            return;
        }
        LivingEntity dead = event.getEntity();
        event.getDrops().removeIf(d -> d.getItem().is(MEAT) || d.getItem().is(Items.LEATHER)
                || d.getItem().is(Items.ROTTEN_FLESH));
        int bones = 1 + (int) Math.min(3, dead.getMaxHealth() / 10);
        event.getDrops().add(new ItemEntity(dead.level(), dead.getX(), dead.getY(), dead.getZ(),
                new ItemStack(Items.BONE, bones)));
    }
}
