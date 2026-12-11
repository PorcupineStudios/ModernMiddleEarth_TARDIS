package com.porcupinestudios.tardisrb.compat.cyberman;

import net.neoforged.fml.ModList;

/**
 * Entry point for The Cyberman Mod (mod id {@code cybermanmod}), which tardis_rb is becoming an addon of
 * (docs/plans/cyberman-addon.md). That mod is alpha and All Rights Reserved, so its classes are touched only inside this
 * package, and only after {@link #loaded()} said yes; everything else in tardis_rb talks to our own interfaces.
 */
public final class CybermanCompat {

    public static final String MOD_ID = "cybermanmod";

    private CybermanCompat() {}

    public static boolean loaded() {
        return ModList.get().isLoaded(MOD_ID);
    }

    /** Called from the mod constructor; does nothing when The Cyberman Mod is absent. */
    public static void register() {
        if (loaded()) {
            CybermanFactions.register();
        }
    }
}
