package com.porcupinestudios.ringbearer.api.rig;

import javax.annotation.Nullable;
import net.minecraft.world.entity.Entity;

/**
 * An entity drawn on a procedural rig ({@link RigDriver}). Any mod's mob can be one: LOTR's rigged NPCs (spiders,
 * the mûmak, stone giants, the Great Goblin), the Stormlight Archive's large chulls. The mob owns a {@link RigDriver}
 * and forwards a few of its own methods to it (see the driver).
 */
public interface RigHost {
    /** The mob's driver. */
    RigDriver rig();

    /**
     * The rig this creature uses on this side ({@link Rigs#byId} or {@link Rigs#forType}), or null to draw it some other
     * way (a small chull keeps its plain model).
     */
    @Nullable
    RigSkeleton findRig();

    /** A synced number by name (actions, hiding, sitting, flinches), the same on both sides. */
    float rigState(String key);

    /** Sets a synced number (server). */
    void setRigState(String key, float value);

    /**
     * Extra body pitch and roll, degrees, on top of what the feet give (a flier nosing into a dive and banking into a
     * turn, a climber rearing up a wall), or null for none. Positive pitch lifts the nose; positive roll lifts the
     * model's +x side (rig +x). Asked on both
     * sides each tick and each frame; {@code partial} is how far into the tick.
     */
    @Nullable
    default float[] rigTilt(float partial) {
        return null;
    }

    /**
     * Whether the driver hides it by itself when there is nothing to fight (a stone giant). False when the mob's own
     * behaviour sets {@link RigDriver#HIDDEN} (a chasmfiend pupating on cue); the driver still eases it in and out.
     */
    default boolean rigAutoHide() {
        return true;
    }

    /**
     * Whether it is in the air by its own doing (a leap): its feet let go at once and reach for where it will land,
     * rising or falling, rather than only once a fall has dropped past their reach. Asked on both sides each tick, so
     * keep it in synced data.
     */
    default boolean rigLeaping() {
        return false;
    }

    /** Whether a creature is on its side (a landing foot doesn't stomp it). */
    default boolean rigAlly(Entity other) {
        return false;
    }
}
