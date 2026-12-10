package com.porcupinestudios.stormlight.entity;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Sound events (the files and subtitles: {@code sounds.json}, written by {@code tools/chull.py}). */
public final class SASounds {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, StormlightArchive.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> CHULL_AMBIENT = sound("entity.chull.ambient");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHULL_CLACK = sound("entity.chull.clack");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHULL_HURT = sound("entity.chull.hurt");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHULL_DEATH = sound("entity.chull.death");
    public static final DeferredHolder<SoundEvent, SoundEvent> CHULL_STEP = sound("entity.chull.step");

    private SASounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(StormlightArchive.id(name)));
    }

    public static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
