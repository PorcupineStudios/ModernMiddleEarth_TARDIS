package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.ResearchDef;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.ResearchState;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

/**
 * Research (phase 2): scholars turn labour and items into points for the colony's queued projects; finished projects
 * unlock what they name and add their perks. Anything named in some project's {@code unlocks} is locked until then.
 */
public final class Research {
    /** Points from one scholar this step: who made them and how many. */
    public record Contribution(ResourceLocation race, double points) {}

    /** Where a project stands for a colony. */
    public enum State {
        DONE, QUEUED, AVAILABLE, BLOCKED, CLOSED
    }

    public record Status(State state, String reason) {}

    private static Map<ResourceLocation, ResearchDef> cachedFor;
    private static Set<String> cachedLocked = Set.of();

    private Research() {}

    /** Everything some project unlocks (locked until a colony finishes one of them). */
    public static Set<String> lockedByAny() {
        Map<ResourceLocation, ResearchDef> all = Defs.RESEARCH.entries();
        if (all != cachedFor) {
            Set<String> out = new HashSet<>();
            all.values().forEach(r -> out.addAll(r.unlocks()));
            cachedLocked = Set.copyOf(out);
            cachedFor = all;
        }
        return cachedLocked;
    }

    /** Whether the colony may use this ({@code job:<id>}, {@code room:<id>}, {@code policy:<id>}...). */
    public static boolean unlocked(Colony colony, String key) {
        if (!lockedByAny().contains(key)) {
            return true;
        }
        for (ResourceLocation id : colony.research.done) {
            ResearchDef r = Defs.RESEARCH.entries().get(id);
            if (r != null && r.unlocks().contains(key)) {
                return true;
            }
        }
        return false;
    }

    public static boolean unlocked(Colony colony, String kind, ResourceLocation id) {
        return unlocked(colony, kind + ":" + id);
    }

    /** The product of a modifier over finished projects' perks (1 when none has it). */
    public static double perk(Colony colony, String key) {
        double m = 1;
        for (ResourceLocation id : colony.research.done) {
            ResearchDef r = Defs.RESEARCH.entries().get(id);
            if (r != null) {
                m *= r.perks().getOrDefault(key, 1.0);
            }
        }
        return m;
    }

    /** Whether a finished project closes this one (or this one closes a finished one): a fork already taken. */
    private static boolean closed(Colony colony, ResourceLocation id, ResearchDef def) {
        for (ResourceLocation done : colony.research.done) {
            if (def.excludes().contains(done)) {
                return true;
            }
            ResearchDef d = Defs.RESEARCH.entries().get(done);
            if (d != null && d.excludes().contains(id)) {
                return true;
            }
        }
        return false;
    }

    public static Status status(ServerLevel level, Colony colony, ResourceLocation id) {
        ResearchDef def = Defs.RESEARCH.entries().get(id);
        if (def == null) {
            return new Status(State.BLOCKED, "no such research");
        }
        ResearchState rs = colony.research;
        if (rs.done.contains(id)) {
            return new Status(State.DONE, "");
        }
        if (closed(colony, id, def)) {
            return new Status(State.CLOSED, "the colony took another path");
        }
        String why = blocked(level, colony, def);
        if (why != null) {
            return new Status(State.BLOCKED, why);
        }
        return new Status(rs.queue.contains(id) ? State.QUEUED : State.AVAILABLE, "");
    }

    /** Why the project can't be worked yet, or null. */
    private static String blocked(ServerLevel level, Colony colony, ResearchDef def) {
        for (ResourceLocation r : def.requires()) {
            if (!colony.research.done.contains(r)) {
                ResearchDef rd = Defs.RESEARCH.entries().get(r);
                return "needs " + (rd == null ? r.toString() : rd.name());
            }
        }
        if (colony.level < def.minLevel()) {
            return "needs colony level " + def.minLevel();
        }
        if (def.prestige() > 0 && level != null
                && Prestige.get(level.getServer()).of(colony.charter.owner()) < def.prestige()) {
            return "needs " + def.prestige() + " prestige";
        }
        if (def.milestone().isPresent() && level != null && !def.milestone().get().test(context(level, colony))) {
            return "its milestone isn't reached";
        }
        return null;
    }

    public static ConditionContext context(ServerLevel level, Colony colony) {
        return new ConditionContext(level, Optional.empty(), Map.of(RingRealms.MOD_ID, colony));
    }

    /** Adds a project to the end of the queue. Returns why not, or null. */
    public static String queue(ServerLevel level, Colony colony, ResourceLocation id) {
        Status s = status(level, colony, id);
        if (s.state() == State.DONE || s.state() == State.QUEUED) {
            return null;
        }
        if (s.state() == State.CLOSED || Defs.RESEARCH.entries().get(id) == null) {
            return s.reason();
        }
        // a blocked project may wait in the queue for its prerequisites, but never for a closed fork
        colony.research.queue.add(id);
        return null;
    }

    public static void unqueue(Colony colony, ResourceLocation id) {
        colony.research.queue.remove(id);
    }

    /**
     * Puts a step's scholar points into the queue: each scholar's points go to the first queued project they may
     * work (a race project only takes its race's scholars), paid for in the tier's items from the stores.
     */
    public static void work(ServerLevel level, Colony colony, List<Contribution> work, long now) {
        double speed = perk(colony, "research_speed") * Policies.modifier(colony, "research_speed");
        for (Contribution c : work) {
            double points = c.points() * speed;
            for (ResourceLocation id : new ArrayList<>(colony.research.queue)) {
                if (points <= 1e-9) {
                    break;
                }
                ResearchDef def = Defs.RESEARCH.entries().get(id);
                if (def == null || status(level, colony, id).state() != State.QUEUED
                        || def.race().isPresent() && !def.race().get().equals(c.race())) {
                    continue;
                }
                double need = def.cost() - colony.research.progress.getOrDefault(id, 0.0);
                double put = pay(colony, def.tier(), Math.min(points, need));
                if (put <= 0) {
                    continue; // the stores lack this tier's items
                }
                points -= put;
                add(level, colony, id, def, put, now);
            }
        }
        colony.research.queue.removeIf(id -> {
            Status s = status(level, colony, id);
            return s.state() == State.DONE || s.state() == State.CLOSED;
        });
    }

    /** Points from outside the scholars (a looted library, a trade): to the first queued project open to anyone. */
    public static double addPoints(ServerLevel level, Colony colony, double points, long now) {
        double left = points;
        for (ResourceLocation id : new ArrayList<>(colony.research.queue)) {
            ResearchDef def = Defs.RESEARCH.entries().get(id);
            if (left <= 0 || def == null || def.race().isPresent()
                    || status(level, colony, id).state() != State.QUEUED) {
                continue;
            }
            double put = Math.min(left, def.cost() - colony.research.progress.getOrDefault(id, 0.0));
            left -= put;
            add(level, colony, id, def, put, now);
        }
        return points - left;
    }

    /** Takes the items for up to {@code points} points; returns the points paid for. */
    static double pay(Colony colony, int tier, double points) {
        Map<ResourceLocation, Double> cost = Defs.researchCost(tier);
        double can = points;
        for (Map.Entry<ResourceLocation, Double> e : cost.entrySet()) {
            if (e.getValue() <= 0) {
                continue;
            }
            double carry = colony.research.itemCarry.getOrDefault(e.getKey(), 0.0);
            double affordable = (colony.stock.count(e.getKey()) + 0.999 - carry) / e.getValue();
            can = Math.min(can, Math.max(0, affordable));
        }
        if (can <= 0) {
            return 0;
        }
        for (Map.Entry<ResourceLocation, Double> e : cost.entrySet()) {
            double owed = colony.research.itemCarry.getOrDefault(e.getKey(), 0.0) + can * e.getValue();
            int whole = (int) Math.floor(owed + 1e-6); // 120 x 0.05 adds up to 5.9999...
            colony.stock.take(e.getKey(), whole);
            colony.research.itemCarry.put(e.getKey(), Math.max(0, owed - whole));
        }
        return can;
    }

    private static void add(ServerLevel level, Colony colony, ResourceLocation id, ResearchDef def, double points,
            long now) {
        double p = colony.research.progress.getOrDefault(id, 0.0) + points;
        if (p >= def.cost() - 1e-6) {
            finish(level, colony, id, def);
        } else {
            colony.research.progress.put(id, p);
        }
    }

    /**
     * Creative override: finishes a project at once, with any unfinished projects it requires, ignoring points, items,
     * level, prestige and milestones. Returns why not (a fork the colony already closed), or null.
     */
    public static String finishNow(ServerLevel level, Colony colony, ResourceLocation id) {
        ResearchDef def = Defs.RESEARCH.entries().get(id);
        if (def == null) {
            return "No such research.";
        }
        if (colony.research.done.contains(id)) {
            return null;
        }
        if (closed(colony, id, def)) {
            return "The colony took another path.";
        }
        for (ResourceLocation r : def.requires()) {
            String why = finishNow(level, colony, r);
            if (why != null) {
                return why;
            }
        }
        finish(level, colony, id, def);
        return null;
    }

    /** Marks a project done (also for commands and tests). */
    public static void finish(ServerLevel level, Colony colony, ResourceLocation id, ResearchDef def) {
        if (colony.research.done.contains(id)) {
            return;
        }
        colony.research.done.add(id);
        colony.research.progress.remove(id);
        colony.research.queue.remove(id);
        if (level != null) {
            Events.log(level.getServer(), colony, Events.RESEARCH, null, id.toString());
        }
    }
}
