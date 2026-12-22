package com.porcupinestudios.ringbearer.api.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.porcupinestudios.ringbearer.api.client.race.RaceClientConfig;
import com.porcupinestudios.ringbearer.api.race.RaceLook;
import com.porcupinestudios.ringbearer.api.race.Races;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Draws a player with their race's skin (race/Races) in place of their own; cape, elytra and arm width stay. Changes
 * the returned value instead of cancelling, so other mods' changes to the same skin (LOTR's capes) still run.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class RaceSkinMixin {
    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin ringbearer_api$raceSkin(PlayerSkin s) {
        RaceLook look = Races.CLIENT_LOOKS.get(((AbstractClientPlayer) (Object) this).getUUID());
        if (look == null || look.skin().isEmpty() || !RaceClientConfig.RACE_SKINS.get()
                || look.ownSkin() && RaceClientConfig.OWN_SKINS.get()) {
            return s; // own skins are converted by client/race/RaceRenderer; first person keeps them as they are
        }
        return new PlayerSkin(look.skin().get(), null, s.capeTexture(), s.elytraTexture(), s.model(), s.secure());
    }
}
