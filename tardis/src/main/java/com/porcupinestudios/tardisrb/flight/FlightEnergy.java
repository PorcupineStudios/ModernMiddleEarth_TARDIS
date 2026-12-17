package com.porcupinestudios.tardisrb.flight;

import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Energy;
import com.porcupinestudios.tardisrb.progression.EnergyTuning;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.progression.Unlocks;

/**
 * Flight burns kinetic energy and makes artron (Kayla 2026-12-09: SU energy "that the Tardis drains while flying",
 * and "Artron that the Tardis actually generates during flight"). Every flight cost goes through {@link #burn}; every
 * second in flight through {@link #second}. Numbers: tuning {@code energy.artron}.
 */
public final class FlightEnergy {
    private FlightEnergy() {}

    /** Burns up to {@code amount} kinetic energy (as much as there is when {@code partial}); makes artron for it. */
    public static boolean burn(TardisRecord tardis, long amount, boolean partial) {
        long spent = partial ? Math.min(tardis.charge(), amount) : amount;
        if (spent <= 0) {
            return amount <= 0;
        }
        if (!tardis.useCharge(spent)) {
            return false;
        }
        EnergyTuning.Artron a = TardisContent.tuning().energy().artron();
        make(tardis, spent * a.perKinetic());
        return spent >= amount;
    }

    /** A second in flight: the artron that time makes. */
    public static void second(TardisRecord tardis) {
        make(tardis, TardisContent.tuning().energy().artron().perSecond());
    }

    private static void make(TardisRecord tardis, double base) {
        if (base <= 0) {
            return;
        }
        double gain = base * (1 + Unlocks.stat(tardis, "artron_gain"));
        // fractions carried on the record's module data, so small trickles add up
        var tag = tardis.moduleData(MODULE);
        double total = tag.getDouble("carry") + gain;
        long whole = (long) Math.floor(total);
        tag.putDouble("carry", total - whole);
        tardis.setModuleData(MODULE, tag);
        if (whole > 0) {
            tardis.addEnergy(Energy.ARTRON, whole);
        }
    }

    private static final String MODULE = "tardis_rb:artron";
}
