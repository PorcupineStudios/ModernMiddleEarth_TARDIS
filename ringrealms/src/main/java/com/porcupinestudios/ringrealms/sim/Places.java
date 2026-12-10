package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.PlaceControl;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import com.porcupinestudios.ringrealms.world.PlaqueBlock;
import com.porcupinestudios.ringrealms.world.RoomQuality;
import com.porcupinestudios.ringrealms.world.RoomScan;
import com.porcupinestudios.ringrealms.world.BridgeScan;
import com.porcupinestudios.ringrealms.world.SiteScan;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Rooms and work sites: registering them as the type chosen on their plaque, and measuring them again. */
public final class Places {
    private Places() {}

    /** What choosing a type did: registered it, or the reason not. */
    public record Outcome(boolean ok, Component message) {}

    /**
     * Makes the building behind a plaque the chosen type ({@code room:<id>} or {@code site:<id>}), if the colony may
     * have it and the building meets its requirements. A building already registered here keeps its id and settings
     * (and stays as it was when the new type doesn't fit). Returns what happened.
     */
    public static Outcome choose(ServerLevel level, Colony colony, BlockPos plaque, String key) {
        Optional<Integer> existing = placeId(colony, plaque);
        boolean room = key.startsWith("room:");
        RoomScan.Result rs = room ? scanRoom(level, plaque) : null;
        SiteScan.Result ss = room ? null : scanSite(level, plaque, siteType(key));
        Optional<BuildingTypes.Choice> c = BuildingTypes.choice(colony, key, rs, ss);
        if (c.isEmpty()) {
            return new Outcome(false, Component.translatable("ringrealms.plaque.no_such_type", key));
        }
        BuildingTypes.Choice ch = c.get();
        if (!ch.available()) {
            return new Outcome(false, ch.lock());
        }
        if (!ch.fits()) {
            return new Outcome(false, Component.translatable("ringrealms.plaque.not_yet", ch.name(), ch.missing()));
        }
        int id = forget(colony, plaque, existing);
        if (room) {
            colony.rooms.add(new Room(id, ch.id(), plaque, rs.min(), rs.max(), rs.floor(), rs.beds(), rs.doors(),
                    RoomQuality.of(rs, Defs.ROOMS.entries().get(ch.id())).total()));
            return new Outcome(true, Component.translatable("ringrealms.room.marked", ch.name(), rs.floor(),
                    rs.beds().size()));
        }
        List<Long> cells = ss.floor().stream().map(BlockPos::asLong).toList();
        colony.sites.add(new Site(id, ch.id(), plaque, cells, SiteScan.crop(ss), 0, 0, 0));
        return new Outcome(true, Component.translatable("ringrealms.site.marked", ch.name(), cells.size()));
    }

    /**
     * Measures a registered building again as its own type. One that no longer meets it is kept, unused, with the
     * problem until it is mended.
     */
    public static Component mark(ServerLevel level, Colony colony, BlockPos plaque) {
        Optional<String> key = typeKey(colony, plaque);
        if (key.isEmpty()) {
            return Component.translatable("ringrealms.plaque.choose_first");
        }
        Outcome r = choose(level, colony, plaque, key.get());
        if (!r.ok()) {
            colony.edit(placeId(colony, plaque).orElseThrow()).problem = r.message().getString();
        }
        return r.message();
    }

    /** The registered building's type key ({@code room:<id>} or {@code site:<id>}). */
    public static Optional<String> typeKey(Colony colony, BlockPos plaque) {
        for (Room r : colony.rooms) {
            if (r.marker().equals(plaque)) {
                return Optional.of(BuildingTypes.key(true, r.type()));
            }
        }
        for (Site s : colony.sites) {
            if (s.marker.equals(plaque)) {
                return Optional.of(BuildingTypes.key(false, s.type));
            }
        }
        return Optional.empty();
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
    public static RoomScan.Result scanRoom(ServerLevel level, BlockPos plaque) {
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

    private static SiteTypeDef siteType(String key) {
        ResourceLocation id = key.startsWith("site:") ? ResourceLocation.tryParse(key.substring(5)) : null;
        return id == null ? null : Defs.SITES.entries().get(id);
    }

    /** The site at the plaque as this type sees it: a bridge's deck, else the fenced field. */
    public static SiteScan.Result scanSite(ServerLevel level, BlockPos plaque, SiteTypeDef type) {
        if (type != null && type.bridge().isPresent()) {
            return BridgeScan.scan(level, plaque, type.bridge().get(), Math.max(type.maxArea(), 1));
        }
        return scanSite(level, plaque);
    }

    public static SiteScan.Result scanSite(ServerLevel level, BlockPos plaque) {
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
            recheckRoom(level, colony, r);
        }
        for (Site s : new ArrayList<>(colony.sites)) {
            recheckSite(level, colony, s);
        }
        Planning.attemptAll(level, colony);
    }

    /** Measures one registered building again (its id), as {@link #recheck} does; false if it isn't there. */
    public static boolean recheck(ServerLevel level, Colony colony, int id) {
        for (Room r : new ArrayList<>(colony.rooms)) {
            if (r.id() == id) {
                recheckRoom(level, colony, r);
                return true;
            }
        }
        for (Site s : new ArrayList<>(colony.sites)) {
            if (s.id == id) {
                recheckSite(level, colony, s);
                return true;
            }
        }
        return false;
    }

    private static void recheckRoom(ServerLevel level, Colony colony, Room r) {
        if (!level.isLoaded(r.marker())) {
            return;
        }
        if (!(level.getBlockState(r.marker()).getBlock() instanceof PlaqueBlock)) {
            unmark(colony, r.marker());
            return;
        }
        RoomScan.Result scan = scanRoom(level, r.marker());
        if (scan.unloaded()) {
            return;
        }
        RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
        if (t == null) {
            colony.edit(r.id()).problem = "its type " + r.type() + " no longer exists";
            return;
        }
        BuildingTypes.Choice ch = BuildingTypes.room(colony, r.type(), t, scan);
        if (!ch.available() || !ch.fits()) {
            colony.edit(r.id()).problem = ch.available() ? ch.missing() : ch.lock().getString();
            return;
        }
        colony.rooms.set(colony.rooms.indexOf(r), new Room(r.id(), r.type(), r.marker(), scan.min(), scan.max(),
                scan.floor(), scan.beds(), scan.doors(), RoomQuality.of(scan, t).total()));
        clearProblem(colony, r.id());
    }

    private static void recheckSite(ServerLevel level, Colony colony, Site s) {
        if (!level.isLoaded(s.marker)) {
            return;
        }
        if (!(level.getBlockState(s.marker).getBlock() instanceof PlaqueBlock)) {
            unmark(colony, s.marker);
            return;
        }
        SiteTypeDef t = Defs.SITES.entries().get(s.type);
        if (t == null) {
            colony.edit(s.id).problem = "its type " + s.type + " no longer exists";
            return;
        }
        if (t.dig().isPresent()) {
            // a quarry's ground is meant to go: it keeps the shape it was registered with, only locks apply
            var lock = BuildingTypes.lock(colony, "site", s.type, t.policies(), t.minLevel());
            if (lock != null && !lock.getString().isEmpty()) {
                colony.edit(s.id).problem = lock.getString();
            } else {
                clearProblem(colony, s.id);
            }
            return;
        }
        SiteScan.Result scan = scanSite(level, s.marker, t);
        if (scan.unloaded()) {
            return;
        }
        BuildingTypes.Choice ch = BuildingTypes.site(colony, s.type, t, scan);
        if (!ch.available() || !ch.fits()) {
            colony.edit(s.id).problem = ch.available() ? ch.missing() : ch.lock().getString();
            return;
        }
        s.cells = scan.floor().stream().map(BlockPos::asLong).toList();
        SiteScan.crop(scan).ifPresent(c -> s.crop = c);
        clearProblem(colony, s.id);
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
