package com.porcupinestudios.tardisrb.gametest;

import com.porcupinestudios.tardisrb.progression.Cost;
import com.porcupinestudios.tardisrb.progression.Energy;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Unlocks;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.repair.Repairs;
import java.util.Optional;
import net.minecraft.server.MinecraftServer;

/** For tests: navigation repaired to 1 and both flight upgrades bought, so flying and its controls are unlocked. */
public final class FlightReady {
    private FlightReady() {}

    public static boolean navigation(MinecraftServer server, TardisRecord t) {
        afford(t, TardisContent.get().cost(TardisContent.repair(TardisRB.id("navigation_1")).orElseThrow().cost()));
        boolean fixed = Repairs.attempt(server, t, TardisRB.id("navigation_1"), Optional.empty()).done();
        t.completeResearch(TardisRB.id("materialised_flight"));
        t.completeResearch(TardisRB.id("dematerialised_flight"));
        return fixed;
    }

    /** Gives the TARDIS the energy a cost takes (on top of what it has, up to its caps). */
    public static void afford(TardisRecord t, Cost cost) {
        cost.needs().forEach(t::addEnergy);
    }

    /** Fills every energy but kinetic to its cap, so room and repair costs in artron and rift don't stop a test. */
    public static void energy(TardisRecord t) {
        for (var e : TardisContent.get().energies().keySet()) {
            if (!e.equals(Energy.KINETIC)) {
                t.setEnergy(e, Unlocks.energyCap(t, e));
            }
        }
    }
}
