package com.porcupinestudios.tardisrb.time.mixin;

import com.mojang.brigadier.ParseResults;
import com.porcupinestudios.tardisrb.progression.Overrides;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the time a command runs, so everything it does skips requirements and costs ({@link Overrides}). */
@Mixin(Commands.class)
public class CommandsMixin {
    @Inject(method = "performCommand", at = @At("HEAD"))
    private void tardisRb$enter(ParseResults<CommandSourceStack> parse, String command, CallbackInfo ci) {
        Overrides.enter();
    }

    @Inject(method = "performCommand", at = @At("RETURN"))
    private void tardisRb$leave(ParseResults<CommandSourceStack> parse, String command, CallbackInfo ci) {
        Overrides.leave();
    }
}
