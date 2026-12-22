package com.porcupinestudios.ringbearer.api.disguise;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** Posted on the server after a living thing puts a disguise on, changes it or drops it ({@link Disguise#NONE}). */
public class DisguiseChangedEvent extends LivingEvent {
    private final Disguise before;
    private final Disguise after;

    public DisguiseChangedEvent(LivingEntity entity, Disguise before, Disguise after) {
        super(entity);
        this.before = before;
        this.after = after;
    }

    public Disguise before() {
        return before;
    }

    public Disguise after() {
        return after;
    }
}
