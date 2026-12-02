package com.porcupinestudios.tardisrb.compat.immportals.mixin;

import com.porcupinestudios.tardisrb.compat.immportals.PastDimensions;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import qouteall.imm_ptl.core.IPGlobal;
import qouteall.imm_ptl.core.portal.custom_portal_gen.CustomPortalGeneration;
import qouteall.imm_ptl.peripheral.portal_generation.IntrinsicPortalGeneration;

/**
 * Lighting a nether portal in a past: IP only makes its see-through portals in the Overworld and the Nether
 * themselves (it compares keys). In a past of either, the same generation runs from the past to the past of the other
 * side, so the portal, its frame on the far side, and the way back are all in the past.
 */
@Mixin(value = IntrinsicPortalGeneration.class, remap = false)
public abstract class IntrinsicPortalGenerationMixin {
    @Inject(method = "onFireLitOnObsidian", at = @At("HEAD"), cancellable = true)
    private static void tardis_rb$inThePast(ServerLevel level, BlockPos pos, Entity entity,
            CallbackInfoReturnable<Boolean> cir) {
        if (!PastWorlds.isPast(level.dimension())) {
            return;
        }
        boolean normal = IPGlobal.netherPortalMode == IPGlobal.NetherPortalMode.normal;
        boolean adaptive = IPGlobal.netherPortalMode == IPGlobal.NetherPortalMode.adaptive;
        if (!normal && !adaptive) {
            return; // vanilla portals: the transition mixins take them to the past
        }
        boolean fromNether = PastWorlds.present(level.getServer(), level.dimension()) == Level.NETHER;
        CustomPortalGeneration gen = fromNether
                ? (normal ? IntrinsicPortalGeneration.intrinsicFromNether : IntrinsicPortalGeneration.diligentFromNether)
                : (normal ? IntrinsicPortalGeneration.intrinsicToNether : IntrinsicPortalGeneration.diligentToNether);
        CustomPortalGeneration past = PastDimensions.inPast(level, gen);
        if (past != null) {
            cir.setReturnValue(past.perform(level, pos, entity));
        }
    }
}
