package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.TardisRB;
import com.porcupinestudios.tardisrb.console.ConsoleControls;
import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.flight.Destinations;
import com.porcupinestudios.tardisrb.flight.Flight;
import com.porcupinestudios.tardisrb.flight.blind.BlindFlight;
import com.porcupinestudios.tardisrb.progression.TardisContent;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.vortex.Vortex;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisMaterialisation;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Their flight through our time vortex (Kayla 2026-12-11: "Use their flight, but allow their flight to be compatible
 * in our vortex"). Our console starts their take-off ({@link CybermanConsole}); once their box has dematerialised and is
 * in flight, a crew member at the lever flies it down our vortex tunnel ({@link Vortex#depart}: arcs, wormholes,
 * crash landings) the way our own flights went. While it is in the vortex their machine is held in flight with no
 * landing checklist; the vortex lands it through the exterior shell, which ends their flight with their
 * rematerialisation where it comes out. With no crew member at the lever, or the vortex off, their flight runs as
 * theirs (their landing checklist sets it down at our course).
 */
final class CybermanVortex {
    private static final String COURSE = "course";

    private CybermanVortex() {}

    /** Remembers our course at take-off, for the vortex once their box is in flight. */
    static void plan(MinecraftServer server, TardisRecord tardis, ConsoleControls.Aim aim,
            Optional<ServerPlayer> pilot) {
        CompoundTag tag = tardis.moduleData(CybermanLink.MODULE);
        if (pilot.isEmpty() || !TardisContent.tuning().vortex().enabled() || server.getLevel(Vortex.DIMENSION) == null
                || tardis.location().isEmpty()) {
            tag.remove(COURSE);
            tardis.setModuleData(CybermanLink.MODULE, tag);
            return;
        }
        CompoundTag course = new CompoundTag();
        course.putLong("pos", aim.pos().asLong());
        aim.facing().ifPresent(f -> course.putInt("facing", f.get2DDataValue()));
        course.putUUID("pilot", pilot.get().getUUID());
        destination(server, tardis, aim, pilot).ifPresent(d -> course.putString("destination", d.toString()));
        tag.put(COURSE, course);
        tardis.setModuleData(CybermanLink.MODULE, tag);
    }

    /** The open destination for the dimension the course is in; empty for a hop within the box's own world. */
    private static Optional<ResourceLocation> destination(MinecraftServer server, TardisRecord tardis,
            ConsoleControls.Aim aim, Optional<ServerPlayer> pilot) {
        var here = PastWorlds.present(server, tardis.location().get().dimension());
        var there = PastWorlds.present(server, aim.dimension());
        if (here.equals(there)) {
            return Optional.empty();
        }
        return Destinations.open(server, tardis, pilot).stream().filter(id -> TardisContent.destination(id)
                .map(d -> d.dimension().equals(there)).orElse(false)).findFirst();
    }

    static void tick(MinecraftServer server) {
        for (TardisRecord t : List.copyOf(TardisManager.get(server).all())) {
            Optional<TardisSavedData.Machine> m = CybermanLink.machine(server, t);
            if (m.isEmpty()) {
                continue;
            }
            if (Vortex.inVortex(t) || BlindFlight.flying(t)) {
                hold(server, m.get());
                continue;
            }
            CompoundTag tag = t.moduleData(CybermanLink.MODULE);
            if (!tag.contains(COURSE) || m.get().phase != TardisMaterialisation.Phase.IN_FLIGHT) {
                if (tag.contains(COURSE) && !m.get().travelling() && !m.get().procedure.active) {
                    tag.remove(COURSE); // the take-off was called off
                    t.setModuleData(CybermanLink.MODULE, tag);
                }
                continue;
            }
            CompoundTag course = tag.getCompound(COURSE);
            tag.remove(COURSE);
            t.setModuleData(CybermanLink.MODULE, tag);
            enter(server, t, m.get(), course);
        }
    }

    private static void enter(MinecraftServer server, TardisRecord t, TardisSavedData.Machine m, CompoundTag course) {
        Optional<ServerPlayer> pilot = Optional.ofNullable(server.getPlayerList().getPlayer(course.getUUID("pilot")));
        if (pilot.isEmpty()) {
            return; // the pilot left: their flight carries on as theirs
        }
        Optional<ResourceLocation> destination = course.contains("destination")
                ? Optional.of(ResourceLocation.parse(course.getString("destination"))) : Optional.empty();
        Optional<Direction> facing = course.contains("facing")
                ? Optional.of(Direction.from2DDataValue(course.getInt("facing"))) : Optional.empty();
        CybermanShell.fly(server, m); // ours to land from here
        m.procedure.reset();
        Flight.Outcome out = Vortex.depart(server, t, destination, BlockPos.of(course.getLong("pos")), facing, pilot);
        if (out.done()) {
            TardisRB.LOG.info("[cyberman] {} flies their flight down our vortex, piloted by {}", t.name(),
                    pilot.get().getName().getString());
        } else {
            out.problem().ifPresent(p -> pilot.get().displayClientMessage(p, true));
            m.manualFlight = true;
            m.landingRequested = true; // no vortex: their flight lands at our course
            TardisSavedData.get(server).setDirty();
            TardisRB.LOG.info("[cyberman] {} stays in their flight: {}", t.name(),
                    out.problem().map(c -> c.getString()).orElse(""));
        }
    }

    /** In our vortex (or flying blind) their machine stays in flight with no checklist and no landing of its own. */
    private static void hold(MinecraftServer server, TardisSavedData.Machine m) {
        if (m.procedure.active || m.landingRequested || m.phase != TardisMaterialisation.Phase.IN_FLIGHT) {
            if (m.phase == TardisMaterialisation.Phase.IN_FLIGHT || m.phase == TardisMaterialisation.Phase.LANDED) {
                m.procedure.reset();
                m.landingRequested = false;
                if (m.phase == TardisMaterialisation.Phase.LANDED) {
                    CybermanShell.fly(server, m);
                }
                TardisSavedData.get(server).setDirty();
            }
        }
    }
}
