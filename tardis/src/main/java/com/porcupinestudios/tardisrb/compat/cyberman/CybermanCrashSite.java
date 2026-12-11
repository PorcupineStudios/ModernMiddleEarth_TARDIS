package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.flight.CrashSite;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisExteriorContent;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The starting TARDIS as theirs (Kayla 2026-12-11: "their flight and exterior and door", our interior). With The
 * Cyberman Mod installed, the crash site places their police box and door, with our wrecked console room inside, linked
 * to our wreck record so repairs, energy, research and our console work as before. Without it, the crash site is ours.
 * Their machine needs an owner; it is the nobody-id until the first player steps inside, who claims both.
 */
final class CybermanCrashSite {

    /** Our wrecked console room in their interior registry (data cybermanmod/tardis_interior). */
    static final ResourceLocation WRECK_ROOM = TardisRB.id("wreck_console_room");
    static final UUID NOBODY = new UUID(0L, 0L);

    private CybermanCrashSite() {}

    static void register() {
        CrashSite.addPlacer(CybermanCrashSite::place);
    }

    static boolean place(ServerLevel level, BlockPos spot, Direction facing, TardisRecord wreck) {
        level.setBlock(spot, TardisExteriorContent.EXTERIOR_BLOCK.get().defaultBlockState(), 3);
        try {
            TardisSavedData.Machine m = TardisService.create(level, spot, NOBODY, facing.toYRot(), WRECK_ROOM);
            CybermanLink.link(wreck, m);
            TardisRB.LOG.info("[crash site] the wreck is a Cyberman Mod TARDIS ({}) with our wrecked room", m.id);
            return true;
        } catch (Exception e) {
            TardisRB.LOG.error("[crash site] couldn't make the wreck a Cyberman Mod TARDIS; ours lands instead", e);
            if (level.getBlockState(spot).is(TardisExteriorContent.EXTERIOR_BLOCK.get())) {
                level.removeBlock(spot, false);
            }
            return false;
        }
    }

    /** The first player inside an unclaimed linked TARDIS claims it, ours and theirs. Run each second. */
    static void claim(MinecraftServer server) {
        for (TardisRecord r : List.copyOf(TardisManager.get(server).all())) {
            if (r.claimed()) {
                continue;
            }
            Optional<TardisSavedData.Machine> m = CybermanLink.machine(server, r);
            ServerLevel inside = m.map(x -> server.getLevel(x.interiorDimension)).orElse(null);
            if (inside == null || inside.players().isEmpty()) {
                continue;
            }
            ServerPlayer first = inside.players().getFirst();
            r.claim(first.getUUID());
            r.addCrew(first.getUUID());
            m.get().owner = first.getUUID();
            TardisSavedData.get(server).setDirty();
        }
    }
}
