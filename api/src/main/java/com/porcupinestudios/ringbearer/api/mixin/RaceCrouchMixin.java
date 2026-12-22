package com.porcupinestudios.ringbearer.api.mixin;

import com.porcupinestudios.ringbearer.api.race.Races;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A race's crouch_height on the crouching hitbox, and its max_height on the standing one (elves fit where Men do, under
 * a two-block ceiling; the eyes stay where the race's size puts them). Here, not in NeoForge's size event: vanilla
 * picks stand, crouch or crawl from getDimensions(pose), which the event never sees (a hobbit crawled in 1-block gaps).
 */
@Mixin(Player.class)
public abstract class RaceCrouchMixin {
    @Inject(method = "getDefaultDimensions", at = @At("RETURN"), cancellable = true)
    private void ringbearer_api$raceCrouch(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        Player self = (Player) (Object) this;
        if (pose == Pose.CROUCHING) {
            float f = Races.crouchFactor(self);
            if (f != 1f) {
                cir.setReturnValue(cir.getReturnValue().scale(1f, f));
            }
        } else if (pose == Pose.STANDING) {
            float max = Races.maxHeight(self);
            if (max > 0) {
                EntityDimensions d = cir.getReturnValue();
                float scaled = d.height() * self.getScale(); // getDimensions scales by the size attribute after us
                if (scaled > max) {
                    cir.setReturnValue(d.scale(1f, max / scaled).withEyeHeight(d.eyeHeight()));
                }
            }
        }
    }
}
