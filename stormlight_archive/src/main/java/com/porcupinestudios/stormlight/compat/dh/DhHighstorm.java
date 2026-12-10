package com.porcupinestudios.stormlight.compat.dh;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Distant Horizons (optional): the highstorm's foot drawn among DH's far terrain, as a row of dark boxes standing where
 * the wall is, so far land behind the wall is hidden by it and far land in front of it stands before it (the wall's
 * sheets in the sky would otherwise be covered by every far hill behind it). Only while the wall is past the vanilla
 * view distance: nearer, {@code client/HighstormSky} draws the foot in the world. Classes that touch DH's API are
 * loaded only when DH is ({@link DhWall}).
 */
public final class DhHighstorm {
    private DhHighstorm() {}

    public static void init() {
        if (ModList.get().isLoaded("distanthorizons")) {
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> DhWall.tick());
        }
    }
}
