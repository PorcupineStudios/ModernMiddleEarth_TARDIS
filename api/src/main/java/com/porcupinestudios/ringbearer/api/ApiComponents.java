package com.porcupinestudios.ringbearer.api;

import com.porcupinestudios.ringbearer.api.time.TimeCharge;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Data components any mod's items may carry, so mods can read each other's items without naming them. */
public final class ApiComponents {
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RingBearerApi.MOD_ID);

    /** Time energy an item holds ({@link TimeCharge}). */
    public static final Supplier<DataComponentType<TimeCharge>> TIME_CHARGE = COMPONENTS.registerComponentType(
            "time_charge", b -> b.persistent(TimeCharge.CODEC).networkSynchronized(TimeCharge.STREAM_CODEC));

    /** An echo: a duplicate made in a past, which fades once carried out ({@code paradox/Echoes}). */
    public static final Supplier<DataComponentType<com.porcupinestudios.ringbearer.api.paradox.Echo>> ECHO =
            COMPONENTS.registerComponentType("echo", b -> b.persistent(com.porcupinestudios.ringbearer.api.paradox.Echo.CODEC)
                    .networkSynchronized(com.porcupinestudios.ringbearer.api.paradox.Echo.STREAM_CODEC));

    private ApiComponents() {}

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }
}
