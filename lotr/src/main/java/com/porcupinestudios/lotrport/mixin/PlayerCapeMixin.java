package com.porcupinestudios.lotrport.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.porcupinestudios.lotrport.client.ShieldDesigns;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A LOTR cape the player wears (progress.Cosmetics) replaces their cape. Changes the returned value instead of
 * cancelling, so the API's race skin (its {@code RaceSkinMixin}) still runs on the same skin.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class PlayerCapeMixin {
    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin lotr_port$cape(PlayerSkin s) {
        ResourceLocation cape = ShieldDesigns.capeTexture(((AbstractClientPlayer) (Object) this).getId());
        if (cape == null) {
            return s;
        }
        // LOTR's cape textures have no elytra part, so an elytra keeps vanilla's look
        ResourceLocation elytra = s.elytraTexture() != null ? s.elytraTexture()
                : ResourceLocation.withDefaultNamespace("textures/entity/elytra.png");
        return new PlayerSkin(s.texture(), s.textureUrl(), cape, elytra, s.model(), s.secure());
    }
}
