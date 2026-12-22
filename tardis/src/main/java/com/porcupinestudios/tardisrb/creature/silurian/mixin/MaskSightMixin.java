package com.porcupinestudios.tardisrb.creature.silurian.mixin;

import com.porcupinestudios.tardisrb.creature.silurian.BodyHeat;
import com.porcupinestudios.tardisrb.creature.silurian.Silurians;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A warrior's mask sees warmth through walls: living things near by are outlined, the dead and the torpid are not. */
@Mixin(Minecraft.class)
public abstract class MaskSightMixin {
    private static final double TARDISRB_SIGHT = 20;

    @Shadow
    public LocalPlayer player;

    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void tardisrb$warmth(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (player != null && entity != player && entity instanceof LivingEntity && !(entity instanceof ArmorStand)
                && player.getItemBySlot(EquipmentSlot.HEAD).is(Silurians.MASK.get())
                && entity.distanceToSqr(player) < TARDISRB_SIGHT * TARDISRB_SIGHT
                && !entity.getType().is(EntityTypeTags.UNDEAD)
                && !(entity instanceof BodyHeat.ColdBlooded cold && cold.torpid())) {
            result.setReturnValue(true);
        }
    }
}
