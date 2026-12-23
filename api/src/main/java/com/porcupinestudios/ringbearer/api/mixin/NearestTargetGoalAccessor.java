package com.porcupinestudios.ringbearer.api.mixin;

import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What kind of creature a mob's targeting goal hunts (disguise/DisguisePerception). */
@Mixin(NearestAttackableTargetGoal.class)
public interface NearestTargetGoalAccessor {
    @Accessor("targetType")
    Class<?> ringbearer$targetType();

    @Accessor("targetConditions")
    TargetingConditions ringbearer$conditions();
}
