package com.porcupinestudios.lotrport.npc;

import com.porcupinestudios.lotrport.content.LotrWeaponItem;
import com.porcupinestudios.lotrport.content.thrown.Thrown;
import com.porcupinestudios.lotrport.content.thrown.Throws;
import com.porcupinestudios.lotrport.content.thrown.ThrownWeapon;
import java.util.EnumSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;

/**
 * NPCs with a spear in hand throw it at a target that is still out of melee reach, and mounted NPCs with a lance
 * charge their target on their mount (the rider's navigation steers a saddled mount). Tuning is in {@code thrown/settings.json}: {@code npc_spear_min},
 * {@code npc_spear_max} (range in blocks), {@code npc_spear_cooldown} (ticks), {@code npc_lance_range},
 * {@code npc_lance_speed} (mount speed multiplier on the charge).
 */
public final class SpearGoals {
    private SpearGoals() {}

    /** A lance is any LOTR weapon whose item id ends in {@code _lance}. */
    public static boolean isLance(ItemStack stack) {
        return stack.getItem() instanceof LotrWeaponItem
                && BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_lance");
    }

    /** Throws the held spear (a copy: the NPC keeps its own and the thrown one can't be picked up). */
    public static final class Throw extends Goal {
        private final LotrNpc npc;
        private int cooldown;

        public Throw(LotrNpc npc) {
            this.npc = npc;
            setFlags(EnumSet.of(Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = npc.getTarget();
            if (t == null || !t.isAlive() || !(npc.getMainHandItem().getItem() instanceof LotrWeaponItem w)
                    || !w.thrown()) {
                return false;
            }
            if (cooldown > 0) {
                cooldown--;
                return false;
            }
            double d = npc.distanceTo(t);
            return d >= Thrown.num("npc_spear_min", 5f) && d <= Thrown.num("npc_spear_max", 16f)
                    && npc.getSensing().hasLineOfSight(t);
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        @Override
        public void start() {
            LivingEntity t = npc.getTarget();
            ItemStack held = npc.getMainHandItem();
            ThrownWeapon s = new ThrownWeapon(npc.level(), npc, held.copyWithCount(1), ThrownWeapon.Kind.SPEAR,
                    ((LotrWeaponItem) held.getItem()).throwMultiplier());
            s.pickup = AbstractArrow.Pickup.DISALLOWED;
            double dx = t.getX() - npc.getX();
            double dy = t.getY(0.3333) - s.getY();
            double dz = t.getZ() - npc.getZ();
            double flat = Math.sqrt(dx * dx + dz * dz);
            s.shoot(dx, dy + flat * 0.2, dz, Thrown.num("spear_speed", 2f) * 1.5f, 3f);
            npc.level().addFreshEntity(s);
            Throws.sound(npc.level(), npc, 1f);
            npc.swing(InteractionHand.MAIN_HAND);
            cooldown = Math.round(Thrown.num("npc_spear_cooldown", 60f));
        }
    }

    /** A lancer on a mount rides its target down: the mount runs at the target at a charging pace. */
    public static final class Charge extends Goal {
        private final LotrNpc npc;

        public Charge(LotrNpc npc) {
            this.npc = npc;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        private Mob mount() {
            return npc.getVehicle() instanceof Mob m ? m : null;
        }

        @Override
        public boolean canUse() {
            LivingEntity t = npc.getTarget();
            return t != null && t.isAlive() && mount() != null && isLance(npc.getMainHandItem())
                    && npc.distanceTo(t) <= Thrown.num("npc_lance_range", 24f);
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void tick() {
            LivingEntity t = npc.getTarget();
            npc.getLookControl().setLookAt(t, 30f, 30f);
            // a saddled mount follows its rider's own move control, so the rider's path steers it
            npc.getNavigation().moveTo(t, Thrown.num("npc_lance_speed", 1.5f));
        }
    }
}
