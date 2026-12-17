package com.porcupinestudios.tardisrb.engine;

import com.porcupinestudios.tardisrb.TardisRB;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Steam, the engine's output (docs/plans/engine-room-and-rooms.md): a gas with no block and no bucket, only in tanks
 * and pipes. Tagged {@code c:steam} (data), so other mods' steam machines take it and give it.
 */
public final class EngineFluids {
    public static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES,
            TardisRB.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, TardisRB.MOD_ID);

    public static final DeferredHolder<FluidType, FluidType> STEAM_TYPE = TYPES.register("steam",
            () -> new FluidType(FluidType.Properties.create().descriptionId("fluid_type.tardis_rb.steam")
                    .density(-1000).viscosity(200).temperature(373).canSwim(false).canDrown(false)
                    .canPushEntity(false).supportsBoating(false).canConvertToSource(false)));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> STEAM = FLUIDS.register("steam",
            () -> new BaseFlowingFluid.Source(properties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_STEAM = FLUIDS.register(
            "flowing_steam", () -> new BaseFlowingFluid.Flowing(properties()));

    private EngineFluids() {}

    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(STEAM_TYPE, STEAM, FLOWING_STEAM);
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        FLUIDS.register(modBus);
    }
}
