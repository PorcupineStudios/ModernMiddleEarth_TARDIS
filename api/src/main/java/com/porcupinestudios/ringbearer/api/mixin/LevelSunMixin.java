package com.porcupinestudios.ringbearer.api.mixin;

import com.porcupinestudios.ringbearer.api.time.SunMath;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelTimeAccess;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Gives every level the seasonal sun ({@link SunMath}): overrides {@code LevelTimeAccess.getTimeOfDay}, the one place
 * vanilla and mods read the sun's angle from (sky, light level, beds, undead burning).
 */
@Mixin(Level.class)
public abstract class LevelSunMixin implements LevelTimeAccess {
    @Override
    public float getTimeOfDay(float partialTick) {
        return SunMath.timeOfDay((Level) (Object) this);
    }
}
