package com.porcupinestudios.tardisrb.creature.sontaran.gear;

import com.porcupinestudios.tardisrb.creature.sontaran.ProbicVent;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontaran;
import com.porcupinestudios.tardisrb.creature.sontaran.SontaranData;
import com.porcupinestudios.tardisrb.creature.sontaran.Sontarans;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * What wearing Sontaran armour does. It brings the good and the bad of being one: the whole suit shrugs off blows from
 * the front and passes for a Sontaran at a distance, and the cuirass has the vent at the back of the neck.
 */
public final class Suit {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET};

    private Suit() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            LivingEntity wearer = e.getEntity();
            if (wearer.level().isClientSide || wearer instanceof Sontaran || !vented(wearer)
                    || e.getSource().getDirectEntity() == null) {
                return;
            }
            var rules = SontaranData.settings();
            if (ProbicVent.struck(wearer, e.getSource(), rules.vent())) {
                e.setAmount(e.getAmount() * rules.suit().vent());
                wearer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, rules.suit().slowTicks(), 2));
                wearer.playSound(Sontarans.VENT.get(), 1f, 1f);
            } else if (whole(wearer)) {
                e.setAmount(e.getAmount() * rules.suit().front());
            }
        });
    }

    private static boolean vented(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof SuitItem;
    }

    /** Whether all four pieces are on. */
    public static boolean whole(LivingEntity e) {
        for (EquipmentSlot slot : SLOTS) {
            if (!(e.getItemBySlot(slot).getItem() instanceof SuitItem)) {
                return false;
            }
        }
        return true;
    }

    /** Whether this Sontaran takes the wearer for one of its own: the whole suit, and not too near. */
    public static boolean passes(LivingEntity wearer, Sontaran watcher) {
        double notice = SontaranData.settings().suit().notice();
        return watcher.distanceToSqr(wearer) > notice * notice && whole(wearer);
    }
}
