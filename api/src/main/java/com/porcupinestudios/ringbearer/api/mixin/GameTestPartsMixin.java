package com.porcupinestudios.ringbearer.api.mixin;

import com.porcupinestudios.ringbearer.api.gametest.TestParts;
import java.util.Collection;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** CI only: whoever asks the registry for every test gets this part's ({@link TestParts}); a no-op in a real game. */
@Mixin(GameTestRegistry.class)
public abstract class GameTestPartsMixin {
    @Inject(method = "getAllTestFunctions", at = @At("RETURN"), cancellable = true, require = 0)
    private static void ringbearer$onlyThisPart(CallbackInfoReturnable<Collection<TestFunction>> cir) {
        if (TestParts.active()) {
            cir.setReturnValue(TestParts.filter(cir.getReturnValue()));
        }
    }
}
