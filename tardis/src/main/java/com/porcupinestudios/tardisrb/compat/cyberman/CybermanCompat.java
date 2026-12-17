package com.porcupinestudios.tardisrb.compat.cyberman;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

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
    public static void register(IEventBus modBus) {
        if (loaded()) {
            CybermanFactions.register();
            CybermanInteriors.register();
            CybermanShell.register();
            CybermanSpace.register();
            CybermanLink.register();
            CybermanCrew.register();
            CybermanConsole.register();
            CybermanCourse.register();
            com.porcupinestudios.tardisrb.console.Chameleon.addCircuit(new CybermanChameleon());
            CybermanCrashSite.register();
            // registered here, not by @GameTestHolder, so the test class is never loaded without The Cyberman Mod
            modBus.addListener((RegisterGameTestsEvent e) -> e.register(CybermanTests.class));
        }
    }
}
