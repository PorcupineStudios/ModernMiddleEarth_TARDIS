package com.porcupinestudios.ringbearer.api.mixin;

import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** How far a mob's targeting goal looks (disguise/DisguisePerception). */
@Mixin(TargetGoal.class)
public interface TargetGoalInvoker {
    @Invoker("getFollowDistance")
    double ringbearer$followDistance();
}
