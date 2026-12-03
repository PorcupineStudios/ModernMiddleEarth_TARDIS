package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import com.porcupinestudios.ringrealms.world.PlaqueBlock;
import com.porcupinestudios.ringrealms.world.RoomScan;
import com.porcupinestudios.ringrealms.world.SiteScan;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Rooms and work sites: registering them from markers, and measuring them again. */
public final class Places {
    private Places() {}

    /**
     * Registers the room or fenced site a Building Plaque belongs to: a room if any of the plaque's measuring points
     * ({@link PlaqueBlock#starts}) is in a closed room of a known type, else a fenced site. Returns what happened.
     */
    public static Component mark(ServerLevel level, Colony colony, BlockPos plaque) {
        colony.rooms.removeIf(r -> r.marker().equals(plaque));
        colony.sites.removeIf(s -> s.marker.equals(plaque));
        RoomScan.Result room = scanRoom(level, plaque);
        if (room.closed()) {
            Optional<ResourceLocation> type = RoomScan.type(room, t -> Research.unlocked(colony, "room", t));
            if (type.isEmpty()) {
                return Component.translatable("ringrealms.room.no_type", room.floor());
            }
            colony.rooms.add(new Room(colony.newPlaceId(), type.get(), plaque, room.min(), room.max(), room.floor(),
                    room.beds(), room.doors(), RoomScan.quality(room)));
            return Component.translatable("ringrealms.room.marked", name(type.get(), true), room.floor(),
                    room.beds().size());
        }
        SiteScan.Result site = scanSite(level, plaque);
        if (!site.closed()) {
            return Component.translatable("ringrealms.plaque.nothing", room.problem(), site.problem());
        }
        Optional<ResourceLocation> type = SiteScan.type(site, t -> Research.unlocked(colony, "site", t));
        if (type.isEmpty()) {
            return Component.translatable("ringrealms.site.no_type", site.floor().size());
        }
        List<Long> cells = site.floor().stream().map(BlockPos::asLong).toList();
        colony.sites.add(new Site(colony.newPlaceId(), type.get(), plaque, cells, SiteScan.crop(site), 0, 0, 0));
        return Component.translatable("ringrealms.site.marked", name(type.get(), false), cells.size());
    }

    /** The room behind a plaque: the first closed one from its measuring points, else the first try. */
    static RoomScan.Result scanRoom(ServerLevel level, BlockPos plaque) {
        RoomScan.Result first = null;
        for (BlockPos start : PlaqueBlock.starts(level, plaque)) {
            RoomScan.Result r = RoomScan.scan(level, start);
            if (r.closed()) {
                return r;
            }
            first = first == null ? r : first;
        }
        return first;
    }

    static SiteScan.Result scanSite(ServerLevel level, BlockPos plaque) {
        SiteScan.Result first = null;
        for (BlockPos start : PlaqueBlock.starts(level, plaque)) {
            SiteScan.Result r = SiteScan.scan(level, start);
            if (r.closed()) {
                return r;
            }
            first = first == null ? r : first;
        }
        return first;
    }

    public static String name(ResourceLocation type, boolean room) {
        if (room) {
            var t = Defs.ROOMS.entries().get(type);
            return t == null ? type.toString() : t.name();
        }
        var t = Defs.SITES.entries().get(type);
        return t == null ? type.toString() : t.name();
    }

    /** Measures every loaded room and site again; ones that no longer fit any type are dropped. */
    public static void recheck(ServerLevel level, Colony colony) {
        for (Room r : new ArrayList<>(colony.rooms)) {
            if (!level.isLoaded(r.marker())) {
                continue;
            }
            RoomScan.Result scan = scanRoom(level, r.marker());
            Optional<ResourceLocation> type = scan.closed() ? RoomScan.type(scan, t -> Research.unlocked(colony, "room", t)) : Optional.empty();
            colony.rooms.remove(r);
            type.ifPresent(t -> colony.rooms.add(new Room(r.id(), t, r.marker(), scan.min(), scan.max(), scan.floor(),
                    scan.beds(), scan.doors(), RoomScan.quality(scan))));
        }
        for (Site s : new ArrayList<>(colony.sites)) {
            if (!level.isLoaded(s.marker)) {
                continue;
            }
            SiteScan.Result scan = scanSite(level, s.marker);
            Optional<ResourceLocation> type = scan.closed() ? SiteScan.type(scan, t -> Research.unlocked(colony, "site", t)) : Optional.empty();
            if (type.isEmpty()) {
                colony.sites.remove(s);
                continue;
            }
            s.type = type.get();
            s.cells = scan.floor().stream().map(BlockPos::asLong).toList();
            SiteScan.crop(scan).ifPresent(c -> s.crop = c);
        }
    }

    /** Forgets a room or site whose marker was broken. */
    public static boolean unmark(Colony colony, BlockPos marker) {
        return colony.rooms.removeIf(r -> r.marker().equals(marker)) | colony.sites.removeIf(s -> s.marker.equals(marker));
    }
}
