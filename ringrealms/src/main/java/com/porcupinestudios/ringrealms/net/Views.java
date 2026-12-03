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
                blocks, places, jobs, builds, research));
    }

    /** A place's state as the colony screen lists it: closed on its plaque, or needing mending. */
    private static String state(Colony colony, int id) {
        var pc = colony.control(id);
        return !pc.problem.isEmpty() ? " - not in use: " + pc.problem : !pc.open ? " - closed" : "";
    }

    private static ColonyView.Person person(Colony colony, Colonist c, long now) {
        String race = Defs.race(c.who.race()).map(RaceDef::name).orElse(c.who.race().toString());
        String sub = c.who.subrace().map(id -> Defs.SUBRACES.entries().get(id)).map(SubraceDef::name).orElse(null);
        String job = c.job == null ? "Idle" : Defs.JOBS.entries().containsKey(c.job)
                ? Defs.JOBS.entries().get(c.job).name() : c.job.toString();
        Map<String, Double> needs = new LinkedHashMap<>();
        c.needs.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(e -> needs.put(e.getKey(), e.getValue().at(now, ColonySim.DAY)));
        List<String> thoughts = new ArrayList<>();
        for (var t : ColonySim.thoughts(colony, c, now)) {
            long v = Math.round(t.getValue());
            thoughts.add(t.getKey() + " " + (v > 0 ? "+" : "") + v);
        }
        StringBuilder skills = new StringBuilder();
        c.skills.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(4)
                .forEach(e -> skills.append(skills.isEmpty() ? "" : ", ").append(e.getKey()).append(' ')
                        .append(Math.round(e.getValue())).append("*".repeat(c.passion(e.getKey()))));
        return new ColonyView.Person(c.name(), sub == null ? race : sub + " (" + race + ")", job, c.mood, c.state,
                c.starvation, c.health, (int) c.age(now, ColonySim.DAY), needs, thoughts, skills.toString());
    }

}
