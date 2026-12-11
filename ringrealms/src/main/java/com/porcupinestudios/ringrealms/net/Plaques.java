package com.porcupinestudios.ringrealms.net;

import com.porcupinestudios.ringrealms.def.SiteTypeDef;
import com.porcupinestudios.ringrealms.def.CategoryDef;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.RoomTypeDef;
import com.porcupinestudios.ringrealms.sim.Assign;
import com.porcupinestudios.ringrealms.sim.BuildingTypes;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.PlaceControl;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import com.porcupinestudios.ringrealms.world.RoomQuality;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** The Building Plaque screen on the server: its view, and the changes it asks for. */
public final class Plaques {
    private Plaques() {}

    /** Every building type for the screen's tabs, measured against what stands around the plaque. */
    static List<PlaqueView.Type> types(ServerLevel level, Colony colony, BlockPos plaque) {
        List<PlaqueView.Type> out = new ArrayList<>();
        var rs = Places.scanRoom(level, plaque);
        var ss = Places.scanSite(level, plaque);
        java.util.Map<SiteTypeDef.Bridge, com.porcupinestudios.ringrealms.world.SiteScan.Result> bridges =
                new java.util.HashMap<>();
        for (BuildingTypes.Choice c : BuildingTypes.all(colony, rs, t -> t.bridge().isEmpty() ? ss
                : bridges.computeIfAbsent(t.bridge().get(),
                        b -> com.porcupinestudios.ringrealms.world.BridgeScan.scan(level, plaque, b, t.maxArea())))) {
            double quality = c.quality().map(RoomQuality.Score::total).orElse(-1.0);
            List<PlaqueView.Points> parts = c.quality().map(q -> q.parts().stream()
                    .map(p -> new PlaqueView.Points(p.text(), true, p.points())).toList()).orElse(List.of());
            List<PlaqueView.Points> optional = c.quality().map(q -> q.features().stream()
                    .map(f -> new PlaqueView.Points(f.text(), f.has(), f.points())).toList()).orElse(List.of());
            out.add(new PlaqueView.Type(c.key(), c.name(), c.category().toString(), c.description(),
                    c.icon().map(ResourceLocation::toString).orElse(""), c.lock(),
                    c.reqs().stream().map(r -> new PlaqueView.Req(r.text(), r.ok(), r.fix(), r.at())).toList(),
                    quality, parts, optional));
        }
        return out;
    }

    static List<PlaqueView.Tab> tabs(List<PlaqueView.Type> types) {
        List<PlaqueView.Tab> out = new ArrayList<>();
        for (PlaqueView.Type t : types) {
            if (out.stream().noneMatch(x -> x.id().equals(t.tab()))) {
                ResourceLocation id = ResourceLocation.parse(t.tab());
                CategoryDef c = Defs.CATEGORIES.entries().get(id);
                out.add(new PlaqueView.Tab(t.tab(), c == null ? id.getPath() : c.name(),
                        c == null ? "" : c.icon().map(ResourceLocation::toString).orElse("")));
            }
        }
        return out;
    }

    static List<PlaqueView.Level> levels() {
        return Defs.quality().levels().stream().map(l -> new PlaqueView.Level(l.name(), l.from())).toList();
    }

    public static PlaqueView view(ServerLevel level, Colony colony, BlockPos plaque, boolean owner, String problem) {
        Optional<Room> room = colony.rooms.stream().filter(r -> r.marker().equals(plaque)).findFirst();
        Optional<Site> site = colony.sites.stream().filter(s -> s.marker.equals(plaque)).findFirst();
        String p = problem == null ? "" : problem;
        List<PlaqueView.Type> types = owner ? types(level, colony, plaque) : List.of();
        List<PlaqueView.Tab> tabs = tabs(types);
        if (room.isEmpty() && site.isEmpty()) {
            return new PlaqueView(colony.id(), plaque, colony.name, owner, p, "none", "", "", true, List.of(), false,
                    0, -1, List.of(), List.of(), List.of(), "", tabs, types, levels(), false,
                    colony.planned.getOrDefault(plaque, ""), false);
        }
        int id = room.map(Room::id).orElseGet(() -> site.get().id);
        PlaceControl pc = colony.control(id);
        if (p.isEmpty() && !pc.problem.isEmpty()) {
            p = "Not in use: " + pc.problem + ". Mend it and it is back in use by itself.";
        }
        ResourceLocation type = room.map(Room::type).orElseGet(() -> site.get().type);
        List<String> facts = new ArrayList<>();
        boolean home = false;
        int fits = 0;
        List<String> workers = new ArrayList<>();
        List<String> residents = new ArrayList<>();
        List<Map.Entry<ResourceLocation, JobDef>> jobs = Defs.JOBS.entries().entrySet().stream()
                .filter(e -> e.getValue().placeType().map(type::equals).orElse(false)
                        && e.getValue().atRoom() == room.isPresent())
                .sorted(Map.Entry.comparingByKey()).toList();
        if (room.isPresent()) {
            Room r = room.get();
            RoomTypeDef t = Defs.ROOMS.entries().get(r.type());
            home = t != null && t.home();
            facts.add(r.floor() + " floor blocks, quality " + Math.round(r.quality()) + " ("
                    + Defs.quality().level(r.quality()) + ")");
            facts.add(count(r.beds().size(), "bed") + ", " + count(r.doors().size(), "door"));
            for (Colonist c : colony.living()) {
                if (c.home == r.id()) {
                    residents.add(c.name() + ", " + race(c.who.race()));
                }
            }
            fits = jobs.isEmpty() ? 0 : Assign.ROOM_WORKERS;
        } else {
            Site s = site.get();
            facts.add(s.cells.size() + " blocks inside the fence");
            if (s.crop != null) {
                facts.add("Growing " + s.crop.getPath().replace('_', ' '));
            }
            for (var e : jobs) {
                fits += (int) Math.ceil(s.cells.size() / Math.max(1.0, e.getValue().perWorker()));
            }
        }
        for (var e : jobs) {
            for (Colonist c : colony.living()) {
                if (e.getKey().equals(c.job)) {
                    workers.add(c.name() + ", " + e.getValue().name());
                }
            }
        }
        if (!jobs.isEmpty() && workers.isEmpty()) {
            workers.add("Nobody yet (" + jobs.stream().map(e -> e.getValue().name()).reduce((a, b) -> a + ", " + b)
                    .orElse("") + ")");
        }
        List<PlaqueView.Race> races = new ArrayList<>();
        Defs.RACES.entries().entrySet().stream().sorted(Comparator.comparing(e -> e.getValue().name()))
                .forEach(e -> races.add(new PlaqueView.Race(e.getKey().toString(), e.getValue().name(),
                        pc.mayLive(e.getKey()))));
        return new PlaqueView(colony.id(), plaque, colony.name, owner, p, room.isPresent() ? "room" : "site",
                Places.name(type, room.isPresent()), pc.name, pc.open, facts, home, fits, pc.maxWorkers, workers,
                residents, races, Places.typeKey(colony, plaque).orElse(""), tabs, types, levels(),
                room.isPresent() && com.porcupinestudios.ringrealms.sim.Market.isMarket(room.get().type()), "", false);
    }

    /**
     * The screen for planning the plaque in a player's hand: every type measured where they stand
     * ({@code plaque} is their position, not a plaque).
     */
    public static PlaqueView plan(ServerLevel level, Colony colony, BlockPos at) {
        List<PlaqueView.Type> types = types(level, colony, at);
        return new PlaqueView(colony.id(), at, colony.name, true, "", "none", "", "", true, List.of(), false, 0, -1,
                List.of(), List.of(), List.of(), "", tabs(types), types, levels(), false, "", true);
    }

    private static String race(ResourceLocation id) {
        return Defs.race(id).map(RaceDef::name).orElse(id.getPath());
    }

    /**
     * Applies one change from the screen. {@code action}: choose (arg: a type key, registers or changes the type),
     * measure, forget, rename (arg: name, empty = the type's),
     * open (arg: true/false), workers (arg: limit, -1 = none), race (arg: race id, toggles it; "all" clears).
     * Returns a problem, or null.
     */
    public static String apply(ServerLevel level, Colony colony, BlockPos plaque, String action, String arg) {
        if (action.equals("choose")) {
            Places.Outcome o = Places.choose(level, colony, plaque, arg);
            if (!o.ok()) {
                return o.message().getString();
            }
            Assign.homes(colony);
            Assign.jobs(colony);
            return null;
        }
        if (action.equals("plan_here")) {
            return com.porcupinestudios.ringrealms.sim.Planning.plan(level, colony, plaque, arg);
        }
        if (action.equals("measure")) {
            if (Places.placeId(colony, plaque).isEmpty()) {
                return null; // the view measures every type again
            }
            Places.mark(level, colony, plaque);
            String problem = colony.control(Places.placeId(colony, plaque).get()).problem;
            return problem.isEmpty() ? null : problem;
        }
        Optional<Integer> id = Places.placeId(colony, plaque);
        if (id.isEmpty()) {
            return "Nothing is registered here.";
        }
        switch (action) {
            case "forget" -> Places.unmark(colony, plaque);
            case "rename" -> {
                String n = arg.strip();
                if (n.length() > 32) {
                    return "A name is at most 32 letters.";
                }
                colony.edit(id.get()).name = n;
            }
            case "open" -> colony.edit(id.get()).open = Boolean.parseBoolean(arg);
            case "workers" -> {
                int n;
                try {
                    n = Integer.parseInt(arg);
                } catch (NumberFormatException e) {
                    return "Not a number.";
                }
                colony.edit(id.get()).maxWorkers = Math.max(-1, Math.min(64, n));
            }
            case "race" -> {
                PlaceControl pc = colony.edit(id.get());
                if (arg.equals("all")) {
                    pc.races.clear();
                    break;
                }
                ResourceLocation race = ResourceLocation.tryParse(arg);
                if (race == null || !Defs.RACES.entries().containsKey(race)) {
                    return "No such race.";
                }
                if (pc.races.isEmpty()) {
                    // from "anyone": everyone but this race
                    Defs.RACES.entries().keySet().stream().filter(r -> !r.equals(race)).forEach(pc.races::add);
                } else if (!pc.races.remove(race)) {
                    pc.races.add(race);
                }
                if (pc.races.isEmpty() || pc.races.size() == Defs.RACES.entries().size()) {
                    pc.races.clear();
                }
            }
            default -> {
                return "Unknown action.";
            }
        }
        Assign.homes(colony);
        Assign.jobs(colony);
        return null;
    }

    /** "1 bed", "2 beds". */
    private static String count(int n, String thing) {
        return n + " " + thing + (n == 1 ? "" : "s");
    }
}
