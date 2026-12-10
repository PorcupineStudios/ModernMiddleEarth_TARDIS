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

    /** Whether a creature is on its side (a landing foot doesn't stomp it). */
    default boolean rigAlly(Entity other) {
        return false;
    }
}
