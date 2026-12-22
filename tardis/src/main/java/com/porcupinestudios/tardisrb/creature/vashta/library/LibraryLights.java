package com.porcupinestudios.tardisrb.creature.vashta.library;

import com.porcupinestudios.tardisrb.creature.vashta.library.LibraryPlan.Cell;

/**
 * Whether a room's lamps are on, as a function of what was done and the time: no lamp is kept track of. Switched on,
 * light walks out from the floor's lighting desk room by room; it goes again first where the nest is.
 */
final class LibraryLights {
    private LibraryLights() {}

    static boolean lit(Library lib, LibraryMemory.Entry e, Cell c, long now) {
        LibraryPlan plan = lib.plan();
        return switch (e.phase) {
            case LIT -> true;
            case THEIRS -> false;
            // from the core up and outwards; the last room lights as the purge ends
            case PURGING -> now - e.since >= purgeOrder(plan, c) * LibraryTuning.get().purge().ticks() || switched(plan, e, c, now);
            case SEALED, AWAKE -> c.equals(plan.vault()) ? e.phase == LibraryMemory.Phase.AWAKE : switched(plan, e, c, now);
        };
    }

    /** 0 for the vault, up to 1 for the room that lights last. */
    static double purgeOrder(LibraryPlan plan, Cell c) {
        Cell v = plan.vault();
        double out = Math.max(Math.abs(c.x() - v.x()), Math.abs(c.z() - v.z()));
        double steps = (v.floor() - c.floor()) * (plan.size() / 2 + 1) + out;
        return steps / (plan.floors() * (plan.size() / 2 + 1));
    }

    private static boolean switched(LibraryPlan plan, LibraryMemory.Entry e, Cell c, long now) {
        Long on = e.lights.get(c.floor());
        if (on == null) {
            return false;
        }
        LibraryTuning.Lights t = LibraryTuning.get().lights();
        long age = now - on;
        long until = until(plan, c);
        if (age < (long) Math.max(0, plan.fromLights(c)) * t.spread() || age >= until) {
            return false;
        }
        // the last of it flickers
        return until - age > t.flicker() || (age / 10 * 0x9E3779B9L + plan.seed(c) >>> 3 & 3) != 0;
    }

    private static long until(LibraryPlan plan, Cell c) {
        return (long) (LibraryTuning.get().lights().hold() * (0.5 + 0.5 * plan.farFromNest(c)));
    }

    /** Ticks until the last room of a floor goes dark; 0 when it is dark. */
    static long left(LibraryMemory.Entry e, int floor, long now) {
        Long on = e.lights.get(floor);
        return on == null ? 0 : Math.max(0, on + LibraryTuning.get().lights().hold() - now);
    }
}
