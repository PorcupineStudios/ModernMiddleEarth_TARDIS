package com.porcupinestudios.stormlight.client;

import com.porcupinestudios.stormlight.StormlightArchive;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;

/**
 * Roshar's sky effects ({@code stormlight_archive:roshar}, the dimension type's {@code effects}): the Overworld's, but
 * no vanilla clouds (Aaron, 2026-12-10: Roshar gets its own clouds later). A cloud height of NaN is how vanilla (and
 * Sodium's cloud renderer) skip them.
 */
public final class RosharSkyEffects extends DimensionSpecialEffects.OverworldEffects {
    public static final ResourceLocation ID = StormlightArchive.id("roshar");

    @Override
    public float getCloudHeight() {
        return Float.NaN;
    }

    static void register(RegisterDimensionSpecialEffectsEvent e) {
        e.register(ID, new RosharSkyEffects());
    }
}
