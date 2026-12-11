package com.porcupinestudios.tardisrb.compat.cyberman;

import com.porcupinestudios.tardisrb.core.TardisManager;
import com.porcupinestudios.tardisrb.core.TardisRecord;
import com.porcupinestudios.tardisrb.interior.Interiors;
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

    private CybermanLink() {}

    static void register() {
        Interiors.addLocator(CybermanLink::at);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 20 == 0) {
                sync(e.getServer());
            }
        });
    }

    /** Their machine this record stands for, if it is linked to one. */
    public static Optional<TardisSavedData.Machine> machine(MinecraftServer server, TardisRecord tardis) {
        CompoundTag tag = tardis.moduleData(MODULE);
        return tag.hasUUID(MACHINE) ? Optional.ofNullable(TardisSavedData.get(server).machines.get(tag.getUUID(MACHINE)))
                : Optional.empty();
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

    /** Copies where each linked box has landed into its record (their flight moves it; ours never does). */
    static void sync(MinecraftServer server) {
        for (TardisRecord r : TardisManager.get(server).all()) {
            machine(server, r).flatMap(CybermanLink::landed).ifPresent(at -> {
                if (!r.location().equals(Optional.of(at))) {
                    r.setLocation(Optional.of(at));
                }
            });
        }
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
