package com.porcupinestudios.ringbearer.api.time;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * The sun's angle for a level, on either side: vanilla's, warped by the {@link DayModel} so days are long in summer
 * and short in winter ({@code mixin/LevelSunMixin} routes {@code Level.getTimeOfDay} here, so the sky, the light level,
 * undead burning, beds and every mod that asks the time of day agree).
 */
public final class SunMath {
    /** The model the client was sent by the server ({@link ClockNet}); vanilla until then. */
    private static volatile DayModel client = DayModel.VANILLA;

    private SunMath() {}

    /** Set by the payload handler when the server's model arrives. */
    public static void setClientModel(DayModel model) {
        client = model;
    }

    /** The model in force on this side of a level. */
    public static DayModel model(Level level) {
        return level.isClientSide() ? client : WorldClock.currentModel();
    }

    /** {@code getTimeOfDay}: 0 noon, 0.25 sunset, 0.5 midnight, 0.75 sunrise. */
    public static float timeOfDay(Level level) {
        DimensionType type = level.dimensionType();
        long dayTime = level.dayTime();
        if (type.hasFixedTime()) {
            return type.timeOfDay(dayTime);
        }
        DayModel m = model(level);
        return m.warped() ? DayModel.sunAngle(m.warp(dayTime)) : type.timeOfDay(dayTime);
    }
}
