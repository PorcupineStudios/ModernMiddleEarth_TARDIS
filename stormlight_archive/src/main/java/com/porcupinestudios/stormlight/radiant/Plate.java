package com.porcupinestudios.stormlight.radiant;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * Living Shardplate: called over whatever the player wears (no armour slot is touched), it takes most of every blow until
 * it cracks through, and regrows from held Stormlight, worn or not. Numbers: {@code radiant/settings.json},
 * {@code plate}. Drawn by {@code client/radiant/PlateLayer}.
 */
public final class Plate {
    private static final ResourceLocation ID = StormlightArchive.id("shardplate");

    private Plate() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(Plate::onHurt);
    }

    static void toggle(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        if (d.plate) {
            dismiss(player);
            return;
        }
        if (!Radiant.unlocked(player, "shardplate")) {
            return;
        }
        if (d.plateIntegrity < RadiantDefs.settings().plate().remake()) {
            player.displayClientMessage(Component.translatable("radiant.stormlight_archive.plate.broken",
                    Math.round(d.plateIntegrity * 100)), true);
            return;
        }
        d.plate = true;
        var s = RadiantDefs.settings().plate();
        modify(player, Attributes.ATTACK_DAMAGE, s.attack(), AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.MOVEMENT_SPEED, s.speed(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        modify(player, Attributes.JUMP_STRENGTH, s.jump(), AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.KNOCKBACK_RESISTANCE, 0.8, AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.STEP_HEIGHT, 0.5, AttributeModifier.Operation.ADD_VALUE);
        modify(player, Attributes.SAFE_FALL_DISTANCE, 6, AttributeModifier.Operation.ADD_VALUE);
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.PLAYERS, 1, 0.8f);
        Bond.refresh(player);
    }

    static void dismiss(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        if (!d.plate) {
            return;
        }
        d.plate = false;
        for (Holder<Attribute> a : java.util.List.of(Attributes.ATTACK_DAMAGE, Attributes.MOVEMENT_SPEED,
                Attributes.JUMP_STRENGTH, Attributes.KNOCKBACK_RESISTANCE, Attributes.STEP_HEIGHT, Attributes.SAFE_FALL_DISTANCE)) {
            var at = player.getAttribute(a);
            if (at != null) {
                at.removeModifier(ID);
            }
        }
        Bond.refresh(player);
    }

    private static void modify(ServerPlayer p, Holder<Attribute> a, double by, AttributeModifier.Operation op) {
        var at = p.getAttribute(a);
        if (at != null) {
            at.addOrUpdateTransientModifier(new AttributeModifier(ID, by, op));
        }
    }

    private static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setAmount(absorb(p, event.getAmount()));
        }
    }

    /** Takes a blow on worn Plate; what gets through. */
    static float absorb(ServerPlayer player, float amount) {
        RadiantData d = Radiant.data(player);
        if (!d.plate || amount <= 0) {
            return amount;
        }
        var s = RadiantDefs.settings().plate();
        float taken = Math.min(amount * s.absorb(), d.plateIntegrity * s.strength());
        d.plateIntegrity = Math.max(0, d.plateIntegrity - taken / s.strength());
        if (d.plateIntegrity <= 0.001f) {
            d.plateIntegrity = 0;
            player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.5f, 0.6f);
            dismiss(player);
        } else {
            Bond.refresh(player);
        }
        return amount - taken;
    }

    /** Cracked Plate regrows from held Stormlight. */
    static void second(ServerPlayer player) {
        RadiantData d = Radiant.data(player);
        var s = RadiantDefs.settings().plate();
        if (d.plateIntegrity < 1 && Radiant.unlocked(player, "shardplate") && d.stormlight >= s.regrowCost()
                && Radiant.spend(player, s.regrowCost())) {
            d.plateIntegrity = Math.min(1, d.plateIntegrity + s.regrow());
        }
    }
}
