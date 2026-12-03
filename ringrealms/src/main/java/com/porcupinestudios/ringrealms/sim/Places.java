package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.PlaceControl;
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
        Optional<Integer> existing = placeId(colony, plaque);
        RoomScan.Result room = scanRoom(level, plaque);
        Component why;
        if (room.closed()) {
            Optional<ResourceLocation> type = RoomScan.type(room, t -> Research.unlocked(colony, "room", t));
            if (type.isPresent()) {
                // measuring again keeps the place's id, so its plaque settings stay
                int id = forget(colony, plaque, existing);
                colony.rooms.add(new Room(id, type.get(), plaque, room.min(), room.max(), room.floor(),
                        room.beds(), room.doors(), RoomScan.quality(room)));
                return Component.translatable("ringrealms.room.marked", name(type.get(), true), room.floor(),
                        room.beds().size());
            }
            why = Component.translatable("ringrealms.room.no_type", room.floor());
        } else {
            SiteScan.Result site = scanSite(level, plaque);
            if (site.closed()) {
                Optional<ResourceLocation> type = SiteScan.type(site, t -> Research.unlocked(colony, "site", t));
                if (type.isPresent()) {
                    int id = forget(colony, plaque, existing);
                    List<Long> cells = site.floor().stream().map(BlockPos::asLong).toList();
                    colony.sites.add(new Site(id, type.get(), plaque, cells, SiteScan.crop(site), 0, 0, 0));
                    return Component.translatable("ringrealms.site.marked", name(type.get(), false), cells.size());
                }
                why = Component.translatable("ringrealms.site.no_type", site.floor().size());
            } else {
                why = Component.translatable("ringrealms.plaque.nothing", room.problem(), site.problem());
            }
        }
        // a registered building that no longer measures is kept, unused, until it is mended
        existing.ifPresent(id -> colony.edit(id).problem = why.getString());
        return why;
    }

    /** Takes the plaque's old room or site away; returns the id the new one keeps. */
    private static int forget(Colony colony, BlockPos plaque, Optional<Integer> existing) {
        colony.rooms.removeIf(r -> r.marker().equals(plaque));
        colony.sites.removeIf(s -> s.marker.equals(plaque));
        int id = existing.orElseGet(colony::newPlaceId);
        PlaceControl pc = colony.controls.get(id);
        if (pc != null) {
            pc.problem = "";
        }
        return id;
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

    /** The id of the room or site a plaque registered. */
    public static Optional<Integer> placeId(Colony colony, BlockPos plaque) {
        for (Room r : colony.rooms) {
            if (r.marker().equals(plaque)) {
                return Optional.of(r.id());
            }
        }
        for (Site s : colony.sites) {
            if (s.marker.equals(plaque)) {
                return Optional.of(s.id);
            }
        }
        return Optional.empty();
    }

    /** What a place is called: its plaque name, else its type's name. */
    public static String title(Colony colony, int id, ResourceLocation type, boolean room) {
        String n = colony.control(id).name;
        return n.isEmpty() ? name(type, room) : n;
    }

    public static String name(ResourceLocation type, boolean room) {
        if (room) {
            var t = Defs.ROOMS.entries().get(type);
            return t == null ? type.toString() : t.name();
        }
        var t = Defs.SITES.entries().get(type);
        return t == null ? type.toString() : t.name();
    }

    /**
     * Measures every loaded room and site again. One that no longer fits its type keeps its place but gets a problem
     * (unused until mended); one whose plaque is gone is forgotten; one reaching into unloaded chunks waits.
     */
    public static void recheck(ServerLevel level, Colony colony) {
        for (Room r : new ArrayList<>(colony.rooms)) {
            if (!level.isLoaded(r.marker())) {
                continue;
            }
            if (!(level.getBlockState(r.marker()).getBlock() instanceof PlaqueBlock)) {
                unmark(colony, r.marker());
                continue;
            }
            RoomScan.Result scan = scanRoom(level, r.marker());
            if (scan.unloaded()) {
                continue;
            }
            Optional<ResourceLocation> type = scan.closed()
                    ? RoomScan.type(scan, t -> Research.unlocked(colony, "room", t)) : Optional.empty();
            if (type.isEmpty()) {
                colony.edit(r.id()).problem = scan.closed() ? "nothing in it makes it a known room" : scan.problem();
                continue;
            }
            colony.rooms.set(colony.rooms.indexOf(r), new Room(r.id(), type.get(), r.marker(), scan.min(), scan.max(),
                    scan.floor(), scan.beds(), scan.doors(), RoomScan.quality(scan)));
            clearProblem(colony, r.id());
        }
        for (Site s : new ArrayList<>(colony.sites)) {
            if (!level.isLoaded(s.marker)) {
                continue;
            }
            if (!(level.getBlockState(s.marker).getBlock() instanceof PlaqueBlock)) {
                unmark(colony, s.marker);
                continue;
            }
            SiteScan.Result scan = scanSite(level, s.marker);
            if (scan.unloaded()) {
                continue;
            }
            Optional<ResourceLocation> type = scan.closed()
                    ? SiteScan.type(scan, t -> Research.unlocked(colony, "site", t)) : Optional.empty();
            if (type.isEmpty()) {
                colony.edit(s.id).problem = scan.closed() ? "nothing in it makes it a known site" : scan.problem();
                continue;
            }
            s.type = type.get();
            s.cells = scan.floor().stream().map(BlockPos::asLong).toList();
            SiteScan.crop(scan).ifPresent(c -> s.crop = c);
            clearProblem(colony, s.id);
        }
    }

    private static void clearProblem(Colony colony, int id) {
        PlaceControl pc = colony.controls.get(id);
        if (pc != null) {
            pc.problem = "";
        }
    }

    /** Forgets a room or site whose plaque was broken, with its settings and what its work left over. */
    public static boolean unmark(Colony colony, BlockPos marker) {
        placeId(colony, marker).ifPresent(id -> {
            colony.controls.remove(id);
            colony.vars.keySet().removeIf(k -> k.startsWith("_site:" + id + ":"));
        });
        return colony.rooms.removeIf(r -> r.marker().equals(marker)) | colony.sites.removeIf(s -> s.marker.equals(marker));
    }
}
