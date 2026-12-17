package com.porcupinestudios.ringbearer.api.variant;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;

/**
 * Posted on the game bus (server) after an entity's variant changes: marked, converted, or cleared ({@link #now()} is
 * {@link VariantMark#NONE}). Listen to give a variant extra effects (sounds, gear, quests) without touching the API.
 */
public final class MobVariantChangedEvent extends Event {
    private final LivingEntity entity;
    private final VariantMark before;
    private final VariantMark now;

    public MobVariantChangedEvent(LivingEntity entity, VariantMark before, VariantMark now) {
        this.entity = entity;
        this.before = before;
        this.now = now;
    }

    public LivingEntity entity() {
        return entity;
    }

    public VariantMark before() {
        return before;
    }

    public VariantMark now() {
        return now;
    }
}
