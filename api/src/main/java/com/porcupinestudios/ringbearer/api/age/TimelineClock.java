package com.porcupinestudios.ringbearer.api.age;

import net.minecraft.server.MinecraftServer;

/**
 * How a timeline's own time runs against the game's ticks (the overworld's game time, which history is kept in). Data
 * gives a straight line ({@link Linear}); a mod whose world keeps time its own way (Narnia's time runs on unevenly
 * while nobody is there) registers one in code with {@code RegisterProvidersEvent.timelineClock}. The two methods must
 * be inverses of each other, and both must keep order (a later tick is never an earlier timeline time).
 */
public interface TimelineClock {
    /** The timeline's time at a game tick (may be before 0: deep time). */
    long timelineTime(MinecraftServer server, long gameTick);

    /** The game tick at which the timeline reaches a time of its own. */
    long gameTick(MinecraftServer server, long timelineTime);

    /** Timeline time = {@code offset + rate * gameTick}. */
    record Linear(double rate, long offset) implements TimelineClock {
        public static final Linear SAME = new Linear(1.0, 0);

        public Linear {
            if (!(rate > 0)) {
                throw new IllegalArgumentException("rate must be above 0: " + rate);
            }
        }

        @Override
        public long timelineTime(MinecraftServer server, long gameTick) {
            return offset + Math.round(rate * gameTick);
        }

        @Override
        public long gameTick(MinecraftServer server, long timelineTime) {
            return (long) Math.ceil((timelineTime - offset) / rate);
        }
    }
}
