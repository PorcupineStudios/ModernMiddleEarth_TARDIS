package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.core.Crew;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisCompanionPermissions;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Their companions are our crew (Kayla 2026-12-11: "continue meshing the mods together"). The Cyberman Mod keeps a
 * companion list per TARDIS with a permission each (their monitor's companion screen); for a linked TARDIS that list is
 * the truth:
 * <ul>
 * <li>our rights ({@link Crew}) ask their permissions: the console is their "Operate TARDIS controls"; repairing and
 * the rooms are two permissions of ours added to their screen ({@value #REPAIR_LABEL}, {@value #ROOMS_LABEL});
 * <li>our record's owner and crew list follow their owner and companions each second, so everything of ours that asks
 * "who is aboard as crew" (time travel, the Architect's and Regenerator's screens, finding a player's TARDIS) agrees.
 * </ul>
 */
final class CybermanCrew {
    static final String REPAIR_LABEL = "Repair and research (TARDIS: Ring Bearer)";
    static final String ROOMS_LABEL = "Rebuild and rearrange rooms (TARDIS: Ring Bearer)";
    /** Our rights as their permission ids. */
    private static final Map<ResourceLocation, ResourceLocation> RIGHTS = Map.of(
            Crew.CONTROLS, TardisCompanionPermissions.CONTROLS,
            Crew.REPAIR, Crew.REPAIR,
            Crew.ROOMS, Crew.ROOMS);

    private CybermanCrew() {}

    static void register() {
        if (!TardisCompanionPermissions.exists(Crew.REPAIR)) {
            TardisCompanionPermissions.register(Crew.REPAIR, REPAIR_LABEL, false);
        }
        if (!TardisCompanionPermissions.exists(Crew.ROOMS)) {
            TardisCompanionPermissions.register(Crew.ROOMS, ROOMS_LABEL, false);
        }
        Crew.addJudge(CybermanCrew::allowed);
    }

    static Optional<Boolean> allowed(MinecraftServer server, TardisRecord tardis, ServerPlayer player,
            ResourceLocation right) {
        Optional<TardisSavedData.Machine> m = CybermanLink.machine(server, tardis);
        ResourceLocation theirs = RIGHTS.get(right);
        if (m.isEmpty() || theirs == null) {
            return Optional.empty();
        }
        return Optional.of(TardisCompanionPermissions.allowedForPlayer(m.get(), player, theirs));
    }

    /** Our owner and crew list made theirs. */
    static void sync(TardisRecord r, TardisSavedData.Machine m) {
        if (m.owner != null && !m.owner.equals(CybermanCrashSite.NOBODY)
                && !r.owner().map(m.owner::equals).orElse(false)) {
            r.claim(m.owner);
        }
        Set<UUID> companions = m.companions.keySet();
        for (UUID c : companions) {
            r.addCrew(c);
        }
        for (UUID c : java.util.List.copyOf(r.crew())) {
            if (!companions.contains(c) && !c.equals(m.owner)) {
                r.removeCrew(c);
            }
        }
    }
}
