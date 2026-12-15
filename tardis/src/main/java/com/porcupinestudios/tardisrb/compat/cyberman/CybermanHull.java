package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.progression.Health;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

/**
 * One hull for both mods (Kayla 2026-12-11: "continue meshing the mods together"). Their flight keeps a hull from 0 to
 * 100 (missed checklist steps knock it down, iron on their stabiliser mends it, manual flight needs 20); ours keeps
 * health (vortex arcs and crash landings, mended by the hull repair). For a linked TARDIS they are one number, as a
 * share of the whole: whichever side changed since the last look (each second) sets the other. The first look takes
 * the worse of the two.
 */
final class CybermanHull {
    private static final String HULL = "hull_seen";
    private static final String HEALTH = "health_seen";

    private CybermanHull() {}

    static void sync(MinecraftServer server, TardisRecord r, TardisSavedData.Machine m) {
        double max = Health.max(r);
        if (!(max > 0) || !Double.isFinite(max)) {
            return; // no health to share yet: dividing by it would wipe their hull
        }
        double health = Health.get(r);
        int hull = m.procedure.hull;
        CompoundTag tag = r.moduleData(CybermanLink.MODULE);
        if (!tag.contains(HULL)) {
            double share = Math.min(health / max, hull / 100.0);
            health = Health.set(r, share * max);
            hull = setHull(server, m, share);
        } else if (hull != tag.getInt(HULL)) {
            health = Health.set(r, hull / 100.0 * max);
        } else if (Math.abs(health - tag.getDouble(HEALTH)) > 1e-6) {
            hull = setHull(server, m, health / max);
        } else {
            return;
        }
        tag = r.moduleData(CybermanLink.MODULE);
        tag.putInt(HULL, hull);
        tag.putDouble(HEALTH, health);
        r.setModuleData(CybermanLink.MODULE, tag);
    }

    private static int setHull(MinecraftServer server, TardisSavedData.Machine m, double share) {
        int hull = (int) Math.round(Math.max(0, Math.min(1, share)) * 100);
        if (m.procedure.hull != hull) {
            m.procedure.hull = hull;
            TardisSavedData.get(server).setDirty();
        }
        return hull;
    }
}
