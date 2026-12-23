package com.porcupinestudios.tardisrb.creature.teselecta;

import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Teselecta's sounds, made by {@code tools/teselecta_sounds.py}. Their files and {@code sounds.json} are in their
 * own asset namespace, {@code tardis_rb_teselecta}, like its lang file.
 */
final class TeselectaSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, TardisRB.MOD_ID);

    static final DeferredHolder<SoundEvent, SoundEvent> TILES = sound("tiles");
    static final DeferredHolder<SoundEvent, SoundEvent> SCAN = sound("scan");
    static final DeferredHolder<SoundEvent, SoundEvent> BEAM_START = sound("beam_start");
    static final DeferredHolder<SoundEvent, SoundEvent> BEAM = sound("beam");
    static final DeferredHolder<SoundEvent, SoundEvent> SHRINK = sound("shrink");
    static final DeferredHolder<SoundEvent, SoundEvent> TRACTOR = sound("tractor");
    static final DeferredHolder<SoundEvent, SoundEvent> RECEIVE = sound("receive");
    static final DeferredHolder<SoundEvent, SoundEvent> START = sound("start");
    static final DeferredHolder<SoundEvent, SoundEvent> STOP = sound("stop");
    static final DeferredHolder<SoundEvent, SoundEvent> STATION = sound("station");
    static final DeferredHolder<SoundEvent, SoundEvent> ALARM = sound("alarm");
    static final DeferredHolder<SoundEvent, SoundEvent> SABOTAGE = sound("sabotage");
    static final DeferredHolder<SoundEvent, SoundEvent> ANTIBODY_HUM = sound("antibody_hum");
    static final DeferredHolder<SoundEvent, SoundEvent> ANTIBODY_WARN = sound("antibody_warn");
    static final DeferredHolder<SoundEvent, SoundEvent> ANTIBODY_BEAM = sound("antibody_beam");

    private TeselectaSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register("teselecta_" + name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("tardis_rb_teselecta", name)));
    }

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
