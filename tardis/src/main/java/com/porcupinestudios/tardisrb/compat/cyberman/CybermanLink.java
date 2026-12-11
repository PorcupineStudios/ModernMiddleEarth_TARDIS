package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.block.ConsoleBlockEntity;
import com.porcupinestudios.tardisrb.interior.Interiors;
import com.porcupinestudios.tardisrb.time.PastWorlds;
import com.porcupinestudios.tardisrb.time.TimeTravel;
import java.util.List;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisDimensions;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisMaterialisation;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisSavedData;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * One of our TARDIS records for each of The Cyberman Mod's TARDISes (phase 2, docs/plans/cyberman-addon.md), so our
 * repairs, energy, research and console work on a TARDIS whose exterior, door and flight are theirs. The link is kept in
 * the record ({@code moduleData("cybermanmod").machine}); their machine is the truth for where the box stands, copied
 * into the record each second while it is landed.
 */
public final class CybermanLink {

    static final String MODULE = "cybermanmod";
    private static final String MACHINE = "machine";
    private static final String CONSOLE = "console";

    private CybermanLink() {}

    static void register() {
        Interiors.addLocator(CybermanLink::at);
        TimeTravel.addConsoleLocator(CybermanLink::console);
        PastWorlds.addTimeless(TardisDimensions::isInterior); // their interiors have no past, like ours
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                sync(e.getServer());
                CybermanCrashSite.claim(e.getServer());
            }
        });
    }

    /** Their machine this record stands for, if it is linked to one. */
    public static Optional<TardisSavedData.Machine> machine(MinecraftServer server, TardisRecord tardis) {
        CompoundTag tag = tardis.moduleData(MODULE);
        return tag.hasUUID(MACHINE) ? Optional.ofNullable(TardisSavedData.get(server).machines.get(tag.getUUID(MACHINE)))
                : Optional.empty();
    }

    /** Links one of our records (the crash-site wreck) to their machine. */
    static void link(TardisRecord tardis, TardisSavedData.Machine machine) {
        CompoundTag tag = tardis.moduleData(MODULE);
        tag.putUUID(MACHINE, machine.id);
        tardis.setModuleData(MODULE, tag);
        landed(machine).ifPresent(at -> tardis.setLocation(Optional.of(at)));
    }

    /** Our record for their machine, made the first time it is asked for. */
    static TardisRecord record(MinecraftServer server, TardisSavedData.Machine machine) {
        TardisManager manager = TardisManager.get(server);
        for (TardisRecord r : manager.all()) {
            CompoundTag tag = r.moduleData(MODULE);
            if (tag.hasUUID(MACHINE) && tag.getUUID(MACHINE).equals(machine.id)) {
                return r;
            }
        }
        TardisRecord made = manager.create(server, "TARDIS " + machine.serial, Optional.ofNullable(machine.owner));
        CompoundTag tag = new CompoundTag();
        tag.putUUID(MACHINE, machine.id);
        made.setModuleData(MODULE, tag);
        landed(machine).ifPresent(at -> made.setLocation(Optional.of(at)));
        return made;
    }

    private static Optional<TardisRecord> at(ServerLevel level, BlockPos pos) {
        if (!TardisDimensions.isInterior(level.dimension())) {
            return Optional.empty();
        }
        MinecraftServer server = level.getServer();
        for (TardisSavedData.Machine m : TardisSavedData.get(server).machines.values()) {
            if (m.ready && level.dimension().equals(m.interiorDimension)) {
                return Optional.of(record(server, m));
            }
        }
        return Optional.empty();
    }

    /**
     * Copies where each linked box has landed into its record (their flight moves it; ours never does). A box that
     * landed somewhere new has arrived: everyone in its interior goes to the moment our console aimed at, as after our
     * own flights ({@link TimeTravel#arrive}).
     */
    static void sync(MinecraftServer server) {
        for (TardisRecord r : List.copyOf(TardisManager.get(server).all())) {
            Optional<TardisSavedData.Machine> m = machine(server, r);
            m.ifPresent(x -> holdDestination(server, x));
            Optional<GlobalPos> at = m.flatMap(CybermanLink::landed);
            if (at.isEmpty() || r.location().equals(at)) {
                continue;
            }
            boolean moved = r.location().isPresent();
            r.setLocation(at);
            if (moved) {
                ServerLevel inside = server.getLevel(m.get().interiorDimension);
                List<ServerPlayer> aboard = inside == null ? List.of() : List.copyOf(inside.players());
                TimeTravel.arrive(server, r, aboard);
            }
        }
    }

    /** A past their box is setting off for or flying to stays open though nobody stands in it yet. */
    static void holdDestination(MinecraftServer server, TardisSavedData.Machine m) {
        boolean underWay = m.travelling() || m.procedure.active;
        for (var key : new net.minecraft.resources.ResourceKey<?>[] {m.selectedDimension, m.targetDimension}) {
            if (underWay && key != null) {
                @SuppressWarnings("unchecked")
                var level = (net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>) key;
                if (PastWorlds.isPast(level)) {
                    PastWorlds.hold(level, TimeTravel.now(server) + 200);
                }
            }
        }
    }

    /** Remembers where our console stands in their interior (time travel reads its time controls). */
    static void rememberConsole(TardisRecord tardis, BlockPos pos) {
        CompoundTag tag = tardis.moduleData(MODULE);
        if (!tag.contains(CONSOLE) || tag.getLong(CONSOLE) != pos.asLong()) {
            tag.putLong(CONSOLE, pos.asLong());
            tardis.setModuleData(MODULE, tag);
        }
    }

    private static Optional<ConsoleBlockEntity> console(MinecraftServer server, TardisRecord tardis) {
        CompoundTag tag = tardis.moduleData(MODULE);
        if (!tag.contains(CONSOLE)) {
            return Optional.empty();
        }
        return machine(server, tardis).map(m -> server.getLevel(m.interiorDimension))
                .map(level -> level.getBlockEntity(BlockPos.of(tag.getLong(CONSOLE))))
                .filter(ConsoleBlockEntity.class::isInstance).map(ConsoleBlockEntity.class::cast);
    }

    private static Optional<GlobalPos> landed(TardisSavedData.Machine m) {
        return m.ready && m.phase == TardisMaterialisation.Phase.LANDED && m.dimension != null && m.exterior != null
                ? Optional.of(GlobalPos.of(m.dimension, m.exterior)) : Optional.empty();
    }

    static boolean linked(TardisRecord tardis) {
        return tardis.moduleData(MODULE).hasUUID(MACHINE);
    }

    static UUID machineId(TardisRecord tardis) {
        return tardis.moduleData(MODULE).getUUID(MACHINE);
    }
}
