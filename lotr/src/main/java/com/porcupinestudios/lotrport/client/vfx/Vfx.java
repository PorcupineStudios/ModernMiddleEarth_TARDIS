package com.porcupinestudios.lotrport.client.vfx;

import com.porcupinestudios.lotrport.vfx.VfxParticles;
import java.io.IOException;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The atmosphere's visual effects (docs/plans/atmosphere-and-terrain.md), built for both the vanilla pipeline and Iris
 * shader packs: particles ({@link VfxParticle}, {@link Emitters}), storms and mist in the fog ({@link Storms}), the
 * aurora ({@link Aurora}, drawn by the sky), and the depth effects ({@link VfxPost}: valley mist, sun shafts; vanilla
 * pipeline only). Everything is data in the region looks' {@code vfx} blocks ({@link VfxSpec}).
 */
public final class Vfx {
    private Vfx() {}

    /** Mod bus: one provider per particle type, sprites from {@code particles/<type>.json}. */
    public static void particles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(VfxParticles.MIST.get(), s -> new VfxParticle.Provider(VfxParticle.Kind.MIST, s));
        event.registerSpriteSet(VfxParticles.SPRAY.get(), s -> new VfxParticle.Provider(VfxParticle.Kind.SPRAY, s));
        event.registerSpriteSet(VfxParticles.FIREFLY.get(),
                s -> new VfxParticle.Provider(VfxParticle.Kind.FIREFLY, s));
        event.registerSpriteSet(VfxParticles.LEAF.get(), s -> new VfxParticle.Provider(VfxParticle.Kind.LEAF, s));
        event.registerSpriteSet(VfxParticles.SAND.get(), s -> new VfxParticle.Provider(VfxParticle.Kind.SAND, s));
        event.registerSpriteSet(VfxParticles.EMBER.get(), s -> new VfxParticle.Provider(VfxParticle.Kind.EMBER, s));
        event.registerSpriteSet(VfxParticles.STEAM.get(), s -> new VfxParticle.Provider(VfxParticle.Kind.STEAM, s));
        event.registerSpriteSet(VfxParticles.POLLEN.get(), s -> new VfxParticle.Provider(VfxParticle.Kind.POLLEN, s));
    }

    public static void shaders(RegisterShadersEvent event) throws IOException {
        VfxPost.register(event);
    }

    /** Game bus: after the region look each tick; the depth effects before the colour grade; fog after the look's. */
    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ClientTickEvent.Post.class, Emitters::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, RenderLevelStageEvent.class, VfxPost::afterLevel);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RenderLevelStageEvent.class, SkyMask::afterLevel);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, ViewportEvent.RenderFog.class, Storms::fog);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ViewportEvent.ComputeFogColor.class, Storms::fogColor);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ViewportEvent.ComputeFogColor.class, StormSky::fogColor);
    }
}
