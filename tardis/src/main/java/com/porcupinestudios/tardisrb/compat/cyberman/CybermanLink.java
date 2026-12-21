package com.porcupinestudios.tardisrb.compat.cyberman;

import com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriorDefinition;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisInteriors;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisPortals;
import com.sapphic.zetaverse.cybus.mod.tardis.TardisService;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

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
        Interiors.addHome(CybermanLink::home);
        Interiors.addForeign((server, tardis) -> linked(tardis));
        Interiors.addEntrance(CybermanLink::entrance);
        TardisManager.addSource(CybermanLink::adopt);
        com.porcupinestudios.tardisrb.door.Doors.addHost(new DoorHost());
        TimeTravel.addConsoleLocator(CybermanLink::console);
        PastWorlds.addTimeless(TardisDimensions::isInterior); // their interiors have no past, like ours
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            MinecraftServer server = e.getServer();
            guarded(server, "vortex", () -> CybermanVortex.tick(server));
            if (server.getTickCount() % 20 == 0) {
                guarded(server, "adopt", () -> adopt(server));
                guarded(server, "sync", () -> sync(server));
                guarded(server, "crash site", () -> CybermanCrashSite.claim(server));
            }
        });
    }

    private static long lastWarned = Long.MIN_VALUE;

    /**
     * Runs one of our per-tick jobs on their machines. Their mod is an alpha whose fields and methods change between
     * releases; a job that breaks on one logs (at most once a minute) and the server keeps running, instead of the
     * exception taking the whole server down every tick.
     */
    static void guarded(MinecraftServer server, String job, Runnable run) {
        try {
            run.run();
        } catch (RuntimeException | LinkageError e) {
            if (server.getTickCount() - lastWarned >= 1200 || lastWarned == Long.MIN_VALUE) {
                lastWarned = server.getTickCount();
                com.porcupinestudios.tardisrb.TardisRB.LOG.error("The Cyberman Mod link failed in its {} job", job, e);
            }
        }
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

    /**
     * Gives every player's box of theirs one of our records (made on first use otherwise), so commands, crews and
     * time travel know a TARDIS grown from their seed before anyone has stood in it. Wrecks nobody owns get theirs
     * from the crash site or the first time someone stands inside.
     */
    static void adopt(MinecraftServer server) {
        TardisManager manager = TardisManager.get(server);
        java.util.Set<UUID> linked = new java.util.HashSet<>();
        for (TardisRecord r : manager.all()) {
            if (linked(r)) {
                linked.add(machineId(r));
            }
        }
        for (TardisSavedData.Machine m : List.copyOf(TardisSavedData.get(server).machines.values())) {
            if (m.id != null && !linked.contains(m.id) && m.owner != null
                    && !m.owner.equals(CybermanCrashSite.NOBODY)) {
                record(server, m);
            }
        }
    }

    /** Where a player steps into a linked TARDIS: their arrival spot inside the door, whichever interior it has. */
    static Optional<Interiors.Entrance> entrance(MinecraftServer server, TardisRecord tardis) {
        Optional<TardisSavedData.Machine> m = machine(server, tardis).filter(x -> x.ready);
        if (m.isEmpty()) {
            return Optional.empty();
        }
        ServerLevel level;
        try {
            level = TardisDimensions.load(server, m.get());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        return Optional.of(new Interiors.Entrance(level, TardisPortals.arrival(level, m.get()),
                m.get().interiorYaw.orElse(m.get().heading)));
    }

    /**
     * Where our room code finds the interior of a linked TARDIS: their interior dimension, with our origin where the
     * console room's template put it (CybermanInteriors places the template's corner at their machine's origin). Their
     * own interiors (not ours) have none, so our rooms, Architect and Regenerator leave them alone.
     */
    static Optional<Interiors.Home> home(MinecraftServer server, TardisRecord tardis) {
        Optional<TardisSavedData.Machine> m = machine(server, tardis).filter(x -> x.ready);
        if (m.isEmpty()) {
            return Optional.empty();
        }
        Optional<TardisInteriorDefinition> def = TardisInteriors.find(server.registryAccess(), m.get().interiorId)
                .filter(d -> d.template().type().equals(CybermanInteriors.TYPE));
        Optional<StructureTemplate> room = def.flatMap(d -> server.getStructureManager()
                .get(d.template().resolvedLocation()));
        if (room.isEmpty()) {
            return Optional.empty();
        }
        ServerLevel level;
        try {
            level = TardisDimensions.load(server, m.get());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        BlockPos origin = m.get().origin.subtract(Interiors.offset(room.get()));
        BlockPos spawn = BlockPos.containing(TardisPortals.arrival(level, m.get()));
        return Optional.of(new Interiors.Home(level, origin, spawn, def.get().template().resolvedLocation()));
    }

    /** Their doors, for our code that opens and shuts a TARDIS's doors. */
    private static final class DoorHost implements com.porcupinestudios.tardisrb.door.Doors.Host {
        @Override
        public boolean handles(MinecraftServer server, TardisRecord tardis) {
            return machine(server, tardis).isPresent();
        }

        @Override
        public boolean isOpen(MinecraftServer server, TardisRecord tardis) {
            return machine(server, tardis).map(m -> m.open).orElse(false);
        }

        @Override
        public boolean setOpen(MinecraftServer server, TardisRecord tardis, boolean open) {
            TardisSavedData.Machine m = machine(server, tardis).orElseThrow();
            if (m.open == open) {
                return true;
            }
            if (open && (m.travelling() || !m.ready)) {
                return false;
            }
            TardisService.open(server, m, open);
            return m.open == open;
        }
    }

    private static Optional<TardisRecord> at(ServerLevel level, BlockPos pos) {
        if (!TardisDimensions.isInterior(level.dimension())) {
            return Optional.empty();
        }
        // their interiors may share one dimension, a cell each: the machine whose origin is nearest owns the spot
        MinecraftServer server = level.getServer();
        TardisSavedData.Machine best = null;
        double bestDist = Double.MAX_VALUE;
        for (TardisSavedData.Machine m : TardisSavedData.get(server).machines.values()) {
            if (m.ready && level.dimension().equals(m.interiorDimension) && m.origin != null) {
                double dx = m.origin.getX() + 24 - pos.getX(); // their cells' middle, as their border uses
                double dz = m.origin.getZ() + 24 - pos.getZ();
                double d = dx * dx + dz * dz;
                if (d < bestDist) {
                    best = m;
                    bestDist = d;
                }
            }
        }
        return best == null ? Optional.empty() : Optional.of(record(server, best));
    }

    /**
     * Copies where each linked box has landed into its record (their flight moves it; ours never does). A box that
     * landed somewhere new has arrived: everyone in its interior goes to the moment our console aimed at, as after our
     * own flights ({@link TimeTravel#arrive}).
     */
    static void sync(MinecraftServer server) {
        for (TardisRecord r : List.copyOf(TardisManager.get(server).all())) {
            guarded(server, "sync of " + r.name(), () -> syncOne(server, r));
        }
    }

    private static void syncOne(MinecraftServer server, TardisRecord r) {
        Optional<TardisSavedData.Machine> m = machine(server, r);
        m.ifPresent(x -> {
            holdDestination(server, x);
            CybermanCrew.sync(r, x);
            CybermanHull.sync(server, r, x);
        });
        Optional<GlobalPos> at = m.flatMap(CybermanLink::landed);
        if (at.isEmpty() || r.location().equals(at)) {
            return;
        }
        Optional<GlobalPos> from = r.location();
        r.setLocation(at);
        if (from.isPresent()) {
            // their flight landed it: our arrival (time travel, and anything else listening) as after our flights
            NeoForge.EVENT_BUS.post(new com.porcupinestudios.tardisrb.event.JumpEvent.Arrived(r, from.get(),
                    at.get()));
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
        BlockPos pos = BlockPos.of(tag.getLong(CONSOLE));
        return machine(server, tardis).map(m -> server.getLevel(m.interiorDimension))
                .filter(level -> level.isLoaded(pos)) // never load their interior just to read our console
                .map(level -> level.getBlockEntity(pos))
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
