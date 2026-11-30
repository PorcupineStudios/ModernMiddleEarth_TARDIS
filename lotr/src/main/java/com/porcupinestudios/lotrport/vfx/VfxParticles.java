package com.porcupinestudios.lotrport.vfx;

import com.porcupinestudios.lotrport.LotrPort;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The atmosphere's particles (docs/plans/atmosphere-and-terrain.md): registered on both sides, drawn by
 * {@code client/vfx/VfxParticle} with the mod's own generated sprites. Emitted from the client only
 * ({@code client/vfx/Emitters}): mist wisps, waterfall spray, fireflies, falling leaves, blown sand, embers, steam and
 * pollen.
 */
public final class VfxParticles {
    private static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, LotrPort.MOD_ID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MIST = simple("mist", true);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SPRAY = simple("spray", false);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> FIREFLY = simple("firefly", false);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> LEAF = simple("leaf", false);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SAND = simple("sand", false);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> EMBER = simple("ember", false);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> STEAM = simple("steam", true);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> POLLEN = simple("pollen", false);

    private VfxParticles() {}

    private static DeferredHolder<ParticleType<?>, SimpleParticleType> simple(String name, boolean always) {
        return TYPES.register(name, () -> new SimpleParticleType(always));
    }

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
