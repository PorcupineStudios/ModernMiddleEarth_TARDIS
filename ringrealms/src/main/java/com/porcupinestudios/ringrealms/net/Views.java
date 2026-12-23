package com.porcupinestudios.ringrealms.net;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.LevelDef;
import com.porcupinestudios.ringrealms.def.PolicyDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.SubraceDef;
import com.porcupinestudios.ringrealms.rules.block.RuleBlocks;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import com.porcupinestudios.ringrealms.sim.Assign;
import com.porcupinestudios.ringrealms.sim.Building;
import com.porcupinestudios.ringrealms.sim.ColonySim;
import com.porcupinestudios.ringrealms.sim.Places;
import com.porcupinestudios.ringrealms.sim.Policies;
import com.porcupinestudios.ringrealms.state.BuildOrder;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.Room;
import com.porcupinestudios.ringrealms.state.Site;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/** Builds a {@link ColonyView} from a colony. */
public final class Views {
    private Views() {}

    public static ColonyView of(ServerLevel level, Colony colony, boolean owner, String problem) {
        long now = level.getServer().overworld().getGameTime();
        LevelDef l = Policies.level(colony);
        List<Colonist> living = colony.living();
        var entries = Policies.entries(colony.policies);
        int cx = entries.stream().mapToInt(e -> e.complexity()).sum();
        int pts = l.points() + entries.stream().mapToInt(e -> e.points()).sum();
        ColonyView.Head head = new ColonyView.Head(colony.id(), colony.name, colony.level, l.name(), living.size(),
                Assign.beds(colony), living.stream().mapToDouble(c -> c.mood).average().orElse(0),
                ColonySim.foodPoints(colony) / Math.max(1, ColonySim.foodPerDay(colony)), cx, l.complexity(), pts,
                problem == null ? "" : problem, owner);
        Map<String, Integer> stock = new LinkedHashMap<>();
        colony.stock.view().entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<ResourceLocation, Integer> e) -> -e.getValue()))
                .limit(48).forEach(e -> stock.put(e.getKey().toString(), e.getValue()));
        List<ColonyView.Person> people = new ArrayList<>();
        // newcomers waiting at the Hall come first, so the owner sees them (welcome / turn away on the detail panel)
        for (Colony.Applicant a : colony.applicants) {
            people.add(applicant(colony, a, now));
        }
        for (Colonist c : living) {
            people.add(person(colony, c, now));
        }
        List<ColonyView.Policy> policies = new ArrayList<>();
        Defs.POLICIES.entries().entrySet().stream().sorted(Comparator.comparing(
                (Map.Entry<ResourceLocation, PolicyDef> e) -> e.getValue().category())
                .thenComparing(e -> e.getValue().name())).forEach(e -> {
                    PolicyDef p = e.getValue();
                    policies.add(new ColonyView.Policy(e.getKey().toString(), p.name(), p.description(), p.category(),
                            p.complexity(), p.points(), p.minLevel(), colony.policies.contains(e.getKey())));
                });
        Map<String, Integer> blocks = new LinkedHashMap<>();
        for (String b : RuleBlocks.VALUES) {
            blocks.put(b, Defs.ruleBlockLevel(b));
        }
        for (String b : RuleBlocks.COMMANDS) {
            blocks.put(b, Defs.ruleBlockLevel(b));
        }
        List<String> places = new ArrayList<>();
        for (Room r : colony.rooms) {
            places.add(Places.title(colony, r.id(), r.type(), true) + " (" + r.floor() + " floor, " + r.beds().size()
                    + " beds, quality " + Math.round(r.quality()) + ")" + state(colony, r.id()));
        }
        for (Site s : colony.sites) {
            places.add(Places.title(colony, s.id, s.type, false) + " (" + s.cells.size() + " blocks"
                    + (s.crop == null ? "" : ", " + s.crop.getPath()) + ")" + state(colony, s.id));
        }
        List<ColonyView.Job> jobs = new ArrayList<>();
        Defs.JOBS.entries().entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<ResourceLocation, JobDef> e) -> e.getValue().priority()))
                .forEach(e -> jobs.add(new ColonyView.Job(e.getKey().toString(), e.getValue().name(),
                        (int) living.stream().filter(c -> e.getKey().equals(c.job)).count(),
                        Assign.wanted(colony, e.getKey(), e.getValue()))));
        List<String> builds = new ArrayList<>();
        for (BuildOrder b : colony.builds) {
            int total = Building.pieces(level, b).size();
            builds.add(b.source + " at " + b.anchor.toShortString() + ": " + total + " blocks, " + b.missing
                    + " waiting for materials");
        }
        long running = colony.machines.stream().filter(m -> m.running).count();
        if (!colony.machines.isEmpty()) {
            places.add("Machines: " + running + " running of " + colony.machines.size());
        }
        List<ColonyView.Project> research = new ArrayList<>();
        Defs.RESEARCH.entries().entrySet().stream().sorted(Comparator.comparing(
                (Map.Entry<ResourceLocation, com.porcupinestudios.ringrealms.def.ResearchDef> e) -> e.getValue().lane())
                .thenComparingInt(e -> e.getValue().tier()).thenComparing(e -> e.getValue().name())).forEach(e -> {
                    var r = e.getValue();
                    var st = com.porcupinestudios.ringrealms.sim.Research.status(level, colony, e.getKey());
                    research.add(new ColonyView.Project(e.getKey().toString(), r.name(), r.description(), r.lane(),
                            r.tier(), r.cost(), colony.research.progress.getOrDefault(e.getKey(), 0.0),
                            st.state().name(), st.reason()));
                });
        return new ColonyView(head, new ColonyView.Lists(stock, people, policies, RuleProgram.toJson(colony.programs),
                blocks, places, jobs, builds, research, justice(colony, now), caravans(level, colony, now)),
                new ColonyView.Hub(buildings(level, colony), steps(level, colony)),
                com.porcupinestudios.ringrealms.sim.ColonyJournal.latest(colony, JOURNAL_LINES));
    }

    /** The first-steps list, in order, each ticked when its condition holds for the colony. */
    public static List<ColonyView.Step> steps(ServerLevel level, Colony colony) {
        var ctx = com.porcupinestudios.ringrealms.sim.Research.context(level, colony);
        List<ColonyView.Step> out = new ArrayList<>();
        Defs.FIRST_STEPS.entries().entrySet().stream()
                .sorted(Comparator.comparingInt((Map.Entry<ResourceLocation,
                        com.porcupinestudios.ringrealms.def.FirstStepDef> e) -> e.getValue().order())
                        .thenComparing(e -> e.getKey().toString()))
                .forEach(e -> {
                    boolean done;
                    try {
                        done = e.getValue().done().test(ctx);
                    } catch (RuntimeException ex) {
                        done = false; // a pack's condition that can't judge a colony: shown, never ticked
                    }
                    out.add(new ColonyView.Step(e.getValue().text(), e.getValue().hint(), done));
                });
        return out;
    }

    /** Every building, broken ones first, then planned, then the rest by name. */
    public static List<ColonyView.BuildingRow> buildings(ServerLevel level, Colony colony) {
        List<ColonyView.BuildingRow> out = new ArrayList<>();
        for (Room r : colony.rooms) {
            List<String> people = new ArrayList<>();
            for (Colonist c : colony.living()) {
                if (c.home == r.id()) {
                    people.add(c.name() + ", lives here");
                }
            }
            workers(colony, r.type(), true, people);
            String summary = r.floor() + " floor, " + r.beds().size() + " beds, quality " + Math.round(r.quality())
                    + " (" + Defs.quality().level(r.quality()) + ")";
            out.add(row(colony, r.id(), r.type(), true, r.marker(), summary, people));
        }
        for (Site s : colony.sites) {
            List<String> people = new ArrayList<>();
            workers(colony, s.type, false, people);
            String summary = s.cells.size() + " blocks" + (s.crop == null ? "" : ", "
                    + s.crop.getPath().replace('_', ' '));
            out.add(row(colony, s.id, s.type, false, s.marker, summary, people));
        }
        colony.planned.forEach((plaque, key) -> {
            var c = com.porcupinestudios.ringrealms.sim.Planning.choice(level, colony, plaque, key);
            String name = c.map(com.porcupinestudios.ringrealms.sim.BuildingTypes.Choice::name).orElse(key);
            String next = c.map(ch -> ch.missing() + ". "
                    + com.porcupinestudios.ringrealms.sim.BuildingTypes.firstFix(ch).getString()).orElse("");
            out.add(new ColonyView.BuildingRow(name, name, "planned", next, List.of(), plaque.asLong()));
        });
        List<String> order = List.of("broken", "planned", "closed", "ok");
        out.sort(Comparator.comparingInt((ColonyView.BuildingRow b) -> order.indexOf(b.state()))
                .thenComparing(ColonyView.BuildingRow::name));
        return out;
    }

    private static void workers(Colony colony, ResourceLocation type, boolean room, List<String> people) {
        for (var e : Defs.JOBS.entries().entrySet()) {
            if (e.getValue().placeType().map(type::equals).orElse(false) && e.getValue().atRoom() == room) {
                for (Colonist c : colony.living()) {
                    if (e.getKey().equals(c.job)) {
                        people.add(c.name() + ", " + e.getValue().name());
                    }
                }
            }
        }
    }

    private static ColonyView.BuildingRow row(Colony colony, int id, ResourceLocation type, boolean room,
            net.minecraft.core.BlockPos plaque, String summary, List<String> people) {
        var pc = colony.control(id);
        String state = !pc.problem.isEmpty() ? "broken" : !pc.open ? "closed" : "ok";
        String detail = !pc.problem.isEmpty() ? pc.problem : summary;
        return new ColonyView.BuildingRow(Places.title(colony, id, type, room), Places.name(type, room), state,
                detail, people, plaque.asLong());
    }

    /** Journal entries the colony screen is sent. */
    public static final int JOURNAL_LINES = 40;

    static ColonyView.Caravans caravans(ServerLevel level, Colony colony, long now) {
        List<ColonyView.CaravanRow> rows = new ArrayList<>();
        for (var c : colony.caravans) {
            List<String> members = new ArrayList<>();
            c.members.forEach((id, role) -> colony.colonist(id).ifPresent(p -> members.add(p.name() + " (" + role
                    + ")")));
            String status;
            if (c.trip == null) {
                status = "home";
            } else if (!c.trip.back) {
                status = String.format(java.util.Locale.ROOT, "to %s, %.1f days left", c.trip.toName,
                        Math.max(0, c.trip.arrive - now) / (double) com.porcupinestudios.ringrealms.sim.ColonySim.DAY);
            } else {
                status = String.format(java.util.Locale.ROOT, "coming home from %s, %.1f days", c.trip.toName,
                        Math.max(0, c.trip.home - now) / (double) com.porcupinestudios.ringrealms.sim.ColonySim.DAY);
            }
            rows.add(new ColonyView.CaravanRow(c.name, members, c.trip == null ? c.animals.size()
                    : c.trip.animals.size(), status, c.lastProfit, c.trips, c.trip != null && !c.trip.report.isEmpty()
                    ? c.trip.report : c.lastReport));
        }
        List<ColonyView.Candidate> candidates = new ArrayList<>();
        for (var p : colony.living()) {
            if (!p.is(com.porcupinestudios.ringrealms.state.Colonist.FREE)) {
                continue;
            }
            String job = p.job == null ? "idle" : com.porcupinestudios.ringrealms.def.Defs.JOBS.entries()
                    .getOrDefault(p.job, null) == null ? p.job.getPath()
                    : com.porcupinestudios.ringrealms.def.Defs.JOBS.entries().get(p.job).name();
            candidates.add(new ColonyView.Candidate(p.id().toString(), p.name(), job,
                    com.porcupinestudios.ringrealms.sim.Caravans.of(colony, p.id()).map(c -> c.name).orElse("")));
        }
        List<String> dest = new ArrayList<>();
        for (Colony o : com.porcupinestudios.ringrealms.sim.Caravans.destinations(level, colony)) {
            var route = com.porcupinestudios.ringrealms.sim.TradeRoutes.route(level, colony, o);
            long leg = com.porcupinestudios.ringrealms.sim.Caravans.legTicks(level, colony, o, 0);
            String way = route.found() ? String.format(java.util.Locale.ROOT, " (%.1f days%s)",
                    leg / (double) com.porcupinestudios.ringrealms.sim.ColonySim.DAY,
                    route.roadShare() > 0 ? String.format(java.util.Locale.ROOT, ", %d%% road",
                            Math.round(route.roadShare() * 100)) : "")
                    : " (no way: " + route.why() + ")";
            dest.add(o.name + (com.porcupinestudios.ringrealms.sim.Market.closed(o) == null ? "" : " (no market)")
                    + way);
        }
        return new ColonyView.Caravans(rows, candidates, dest,
                com.porcupinestudios.ringrealms.sim.Caravans.packAnimals(level, colony).size());
    }

    private static ColonyView.Justice justice(Colony colony, long now) {
        List<ColonyView.CaseRow> rows = new ArrayList<>();
        List<com.porcupinestudios.ringrealms.state.Case> cases = new ArrayList<>(colony.justice.cases);
        cases.sort(Comparator.comparing((com.porcupinestudios.ringrealms.state.Case k) -> !k.open())
                .thenComparing(k -> -k.at));
        for (var k : cases) {
            String accused = colony.colonist(k.accused).map(Colonist::name).orElse("someone");
            String by = k.by == null ? "" : colony.colonist(k.by).map(Colonist::name).orElse("someone");
            String text = "#" + k.id + " " + k.crime + ": " + accused + " (" + k.evidence + " " + by + ", day "
                    + (k.at - colony.charter.founded()) / ColonySim.DAY + ")"
                    + (k.open() ? "" : " - " + k.status + (k.punishment.isEmpty() ? "" : ", " + k.punishment));
            rows.add(new ColonyView.CaseRow(k.id, text, k.open()));
        }
        List<ColonyView.Held> held = new ArrayList<>();
        for (Colonist c : colony.living()) {
            if (!c.is(Colonist.FREE)) {
                String until = c.statusUntil > 0 ? ", " + String.format("%.1f", (c.statusUntil - now)
                        / (double) ColonySim.DAY) + " days left" : "";
                held.add(new ColonyView.Held(c.id().toString(), c.name() + " - " + c.status + until));
            }
        }
        return new ColonyView.Justice(com.porcupinestudios.ringrealms.sim.Society.mode(colony), rows, held);
    }

    /** A place's state as the colony screen lists it: closed on its plaque, or needing mending. */
    private static String state(Colony colony, int id) {
        var pc = colony.control(id);
        return !pc.problem.isEmpty() ? " - not in use: " + pc.problem : !pc.open ? " - closed" : "";
    }

    /** A waiting newcomer as a people row: state {@code applicant}, the job column says when they join. */
    private static ColonyView.Person applicant(Colony colony, Colony.Applicant a, long now) {
        ColonyView.Person p = person(colony, a.colonist(), now);
        double days = Math.max(0, a.joinAt() - now) / (double) ColonySim.DAY;
        String when = days < 1 ? Math.round(days * 24) + "h" : String.format("%.1fd", days);
        return new ColonyView.Person(p.name(), p.race(), "Newcomer, joins in " + when, p.mood(), "applicant", 0,
                p.health(), p.age(), Map.of(), List.of(), p.skills(), p.social(), p.id());
    }

    private static ColonyView.Person person(Colony colony, Colonist c, long now) {
        String race = Defs.race(c.who.race()).map(RaceDef::name).orElse(c.who.race().toString());
        String sub = c.who.subrace().map(id -> Defs.SUBRACES.entries().get(id)).map(SubraceDef::name).orElse(null);
        String job = c.job == null ? "Idle" : Defs.JOBS.entries().containsKey(c.job)
                ? Defs.JOBS.entries().get(c.job).name() : c.job.toString();
        Map<String, Double> needs = new LinkedHashMap<>();
        // by the need's name, as the colonist card shows it (the client sorts them: a map loses its order)
        c.needs.forEach((key, st) -> {
            var d = Defs.NEEDS.entries().get(ResourceLocation.tryParse(key.contains(":") ? key : "ringrealms:" + key));
            needs.put(d == null ? key : d.name(), st.at(now, ColonySim.DAY));
        });
        List<String> thoughts = new ArrayList<>();
        for (var t : ColonySim.thoughts(colony, c, now)) {
            long v = Math.round(t.getValue());
            thoughts.add(t.getKey() + " " + (v > 0 ? "+" : "") + v);
        }
        StringBuilder skills = new StringBuilder();
        c.skills.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(4)
                .forEach(e -> skills.append(skills.isEmpty() ? "" : ", ").append(e.getKey()).append(' ')
                        .append(Math.round(e.getValue())).append("*".repeat(c.passion(e.getKey()))));
        StringBuilder social = new StringBuilder();
        for (ResourceLocation t : c.traits) {
            var def = Defs.TRAITS.entries().get(t);
            social.append(def == null ? t.getPath() : def.name()).append(", ");
        }
        if (!c.is(Colonist.FREE)) {
            social.append(c.status).append(", ");
        }
        social.append("morality ").append(String.format("%+.1f", c.morality)).append(", acclimated ")
                .append(Math.round(c.acclimation * 100)).append('%');
        return new ColonyView.Person(c.name(), sub == null ? race : sub + " (" + race + ")", job, c.mood, c.shownState(),
                c.starvation, c.health, (int) c.age(now, ColonySim.DAY), needs, thoughts, skills.toString(),
                social.toString(), c.id().toString());
    }

}
