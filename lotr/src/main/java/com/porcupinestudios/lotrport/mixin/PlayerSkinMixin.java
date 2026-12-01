package com.porcupinestudios.lotrport.mixin;

import com.porcupinestudios.lotrport.LotrClientConfig;
import com.porcupinestudios.lotrport.client.ShieldDesigns;
import com.porcupinestudios.lotrport.player.Races;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Draws a player with their race's skin (player.Races) in place of their own; cape, elytra and arm width stay. A LOTR
 * cape the player wears (progress.Cosmetics) replaces their cape.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class PlayerSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void lotr_port$raceSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        AbstractClientPlayer self = (AbstractClientPlayer) (Object) this;
        ResourceLocation cape = ShieldDesigns.capeTexture(self.getId());
        if (cape != null) {
            PlayerSkin s = cir.getReturnValue();
            // LOTR's cape textures have no elytra part, so an elytra keeps vanilla's look
            ResourceLocation elytra = s.elytraTexture() != null ? s.elytraTexture()
                    : ResourceLocation.withDefaultNamespace("textures/entity/elytra.png");
            cir.setReturnValue(new PlayerSkin(s.texture(), s.textureUrl(), cape, elytra, s.model(), s.secure()));
        }
        java.util.UUID id = self.getUUID();
        ResourceLocation race = Races.CLIENT_SKINS.get(id);
        if (Races.CLIENT_OWN_SKIN.contains(id) && LotrClientConfig.RACE_OWN_SKINS.get()) {
            return; // their own skin, converted by client.RacePlayers; first person keeps it as is
        }
        if (race != null && LotrClientConfig.RACE_SKINS.get()) {
            PlayerSkin s = cir.getReturnValue();
            cir.setReturnValue(new PlayerSkin(race, null, s.capeTexture(), s.elytraTexture(), s.model(), s.secure()));
        }
    }
}
