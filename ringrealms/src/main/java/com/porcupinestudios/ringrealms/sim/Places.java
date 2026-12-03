package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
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

    /** Marks the room a Room Marker stands in. Returns what happened, for the player. */
    public static Component markRoom(ServerLevel level, Colony colony, BlockPos marker) {
        colony.rooms.removeIf(r -> r.marker().equals(marker));
        RoomScan.Result scan = RoomScan.scan(level, marker);
        if (!scan.closed()) {
            return Component.translatable("ringrealms.room.not_room", scan.problem());
        }
        Optional<ResourceLocation> type = RoomScan.type(scan, t -> Research.unlocked(colony, "room", t));
        if (type.isEmpty()) {
            return Component.translatable("ringrealms.room.no_type", scan.floor());
        }
        Room room = new Room(colony.newPlaceId(), type.get(), marker, scan.min(), scan.max(), scan.floor(),
                scan.beds(), scan.doors(), RoomScan.quality(scan));
        colony.rooms.add(room);
        return Component.translatable("ringrealms.room.marked", name(type.get(), true), scan.floor(),
                scan.beds().size());
    }

    /** Marks the fenced site a Site Marker stands in. */
    public static Component markSite(ServerLevel level, Colony colony, BlockPos marker) {
        colony.sites.removeIf(s -> s.marker.equals(marker));
        SiteScan.Result scan = SiteScan.scan(level, marker);
        if (!scan.closed()) {
            return Component.translatable("ringrealms.site.not_site", scan.problem());
        }
        Optional<ResourceLocation> type = SiteScan.type(scan, t -> Research.unlocked(colony, "site", t));
        if (type.isEmpty()) {
            return Component.translatable("ringrealms.site.no_type", scan.floor().size());
        }
        List<Long> cells = scan.floor().stream().map(BlockPos::asLong).toList();
        Site site = new Site(colony.newPlaceId(), type.get(), marker, cells, SiteScan.crop(scan), 0, 0, 0);
        colony.sites.add(site);
        return Component.translatable("ringrealms.site.marked", name(type.get(), false), cells.size());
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
            RoomScan.Result scan = RoomScan.scan(level, r.marker());
            Optional<ResourceLocation> type = scan.closed() ? RoomScan.type(scan, t -> Research.unlocked(colony, "room", t)) : Optional.empty();
            colony.rooms.remove(r);
            type.ifPresent(t -> colony.rooms.add(new Room(r.id(), t, r.marker(), scan.min(), scan.max(), scan.floor(),
                    scan.beds(), scan.doors(), RoomScan.quality(scan))));
        }
        for (Site s : new ArrayList<>(colony.sites)) {
            if (!level.isLoaded(s.marker)) {
                continue;
            }
            SiteScan.Result scan = SiteScan.scan(level, s.marker);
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
