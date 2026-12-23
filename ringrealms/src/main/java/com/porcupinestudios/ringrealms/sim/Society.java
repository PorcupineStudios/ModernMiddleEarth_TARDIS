package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.JusticeSettings;
import com.porcupinestudios.ringrealms.def.PolicyDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.RelationDef;
import com.porcupinestudios.ringrealms.def.Settings;
import com.porcupinestudios.ringrealms.def.TraitDef;
import com.porcupinestudios.ringrealms.rules.Mood;
import com.porcupinestudios.ringrealms.rules.Prejudice;
import com.porcupinestudios.ringrealms.state.Case;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.JusticeState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * Phase 3: people among people. Each step moves morality and acclimation, lets those who hate each other quarrel
 * (and fight), lets the unhappy steal, desert and escape, brings crimes to light through guards and witnesses (some
 * corrupt, some lying), judges open cases as the colony's justice policy says and carries out the sentences.
 */
public final class Society {
    public static final String THEFT = "theft";
    public static final String ASSAULT = "assault";
    public static final String MURDER = "murder";
    public static final String DESERTION = "desertion";
    public static final String ESCAPE = "escape";

    public static final String OWNER = "owner";
    public static final String MAGISTRATE = "magistrate";
    public static final String COURT = "court";
    public static final String MOB = "mob";

    private static Map<ResourceLocation, RelationDef> cachedFor;
    private static Map<Pair, RelationDef> index = Map.of();

    private Society() {}

    private static ResourceLocation id(String path) {
        return RingRealms.id(path);
    }

    // ---- opinions

    private record Pair(ResourceLocation from, ResourceLocation to) {}

    private static Map<Pair, RelationDef> relations() {
        Map<ResourceLocation, RelationDef> all = Defs.RELATIONS.entries();
        if (all != cachedFor) {
            Map<Pair, RelationDef> out = new HashMap<>();
            for (RelationDef r : all.values()) {
                out.put(new Pair(r.from(), r.to()), r);
            }
            index = out;
            cachedFor = all;
        }
        return index;
    }

    /** The relation file for a's people toward b's: the most specific of subrace and race pairs. */
    public static Optional<RelationDef> relation(Colonist a, Colonist b) {
        Map<Pair, RelationDef> rel = relations();
        if (rel.isEmpty()) {
            return Optional.empty();
        }
        ResourceLocation as = a.who.subrace().orElse(null);
        ResourceLocation bs = b.who.subrace().orElse(null);
        ResourceLocation ar = a.who.race();
        ResourceLocation br = b.who.race();
        RelationDef r = null;
        if (as != null && bs != null) {
            r = rel.get(new Pair(as, bs));
        }
        if (r == null && as != null) {
            r = rel.get(new Pair(as, br));
        }
        if (r == null && bs != null) {
            r = rel.get(new Pair(ar, bs));
        }
        if (r == null) {
            r = rel.get(new Pair(ar, br));
        }
        return Optional.ofNullable(r);
    }

    /** What {@code a} thinks of {@code b}'s people (-100 to 100). */
    public static double opinion(Colonist a, Colonist b) {
        return relation(a, b).map(r -> Prejudice.opinion(r.opinion(), r.lasting(), a.acclimation, a.trait("bigotry")))
                .orElse(0.0);
    }

    public static boolean hates(Colonist a, Colonist b, Settings s) {
        return opinion(a, b) < s.justice().friction().hateBelow();
    }

    /** Thoughts from a colonist's place among others: hated housemates and workmates, prison, slavery. */
    public static List<ResourceLocation> thoughts(Colony colony, Colonist c, Settings s) {
        List<ResourceLocation> out = new ArrayList<>();
        switch (c.status) {
            case Colonist.PRISONER -> out.add(id("imprisoned"));
            case Colonist.SLAVE -> out.add(id("enslaved"));
            case Colonist.LABOUR -> out.add(id("forced_labour_sentence"));
            default -> { }
        }
        for (Colonist o : colony.colonists) {
            boolean home = c.home >= 0 && o.home == c.home;
            boolean work = c.job != null && c.job.equals(o.job);
            if (o == c || !o.present() || !(home || work) || !hates(c, o, s)) {
                continue;
            }
            if (home) {
                out.add(id("lives_with_hated"));
            }
            if (work) {
                out.add(id("works_with_hated"));
            }
        }
        return out;
    }

    // ---- the step

    public static void step(ServerLevel level, Colony colony, long now, double days, Settings s, RandomSource random) {
        if (days <= 0) {
            return;
        }
        JusticeSettings j = s.justice();
        sentences(colony, now);
        drift(colony, days, j);
        List<Colonist> guards = workers(colony, "guard");
        double peace = Math.pow(1 - j.friction().peacePerGuard(), guards.size());
        double crimeFactor = peace * Policies.modifier(colony, "crime");
        friction(level, colony, now, days, s, random, peace / Math.max(0.05, Policies.modifier(colony, "cohesion")));
        crimes(level, colony, now, days, s, random, crimeFactor);
        judge(level, colony, now, s, random);
        tidy(colony, now, j);
    }

    /** Working colonists whose job does this work (guard, judge, handle). */
    public static List<Colonist> workers(Colony colony, String work) {
        List<Colonist> out = new ArrayList<>();
        for (Colonist c : colony.colonists) {
            if (c.alive && c.job != null && c.working()) {
                JobDef def = Defs.JOBS.entries().get(c.job);
                if (def != null && def.work().equals(work)) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    private static void sentences(Colony colony, long now) {
        for (Colonist c : colony.colonists) {
            if (c.alive && (c.is(Colonist.PRISONER) || c.is(Colonist.LABOUR)) && now >= c.statusUntil) {
                c.status = Colonist.FREE;
                c.statusUntil = 0;
            }
        }
    }

    /** Morality pulled toward the race's and pushed by policies and traits; acclimation grows. */
    private static void drift(Colony colony, double days, JusticeSettings j) {
        double policyPush = 0;
        for (ResourceLocation p : colony.policies) {
            PolicyDef def = Defs.POLICIES.entries().get(p);
            if (def != null) {
                policyPush += def.moralityPerDay();
            }
        }
        double acclimate = Policies.modifier(colony, "acclimation");
        for (Colonist c : colony.colonists) {
            if (!c.alive) {
                continue;
            }
            RaceDef race = Defs.race(c.who.race()).orElse(null);
            double natural = race == null ? 0 : race.extra().morality();
            double resistance = race == null ? 0.5 : race.extra().corruptionResistance();
            double push = policyPush;
            for (ResourceLocation t : c.traits) {
                TraitDef def = Defs.TRAITS.entries().get(t);
                if (def != null) {
                    push += def.moralityPerDay();
                }
            }
            c.morality = Prejudice.morality(c.morality, natural, j.friction().moralityPullPerDay(), push, resistance,
                    days);
            c.acclimation = Math.min(1, c.acclimation + j.friction().acclimationPerDay() * days
                    * c.trait("acclimation") * acclimate);
        }
    }

    // ---- friction

    private static void friction(ServerLevel level, Colony colony, long now, double days, Settings s,
            RandomSource random, double peace) {
        JusticeSettings.Friction f = s.justice().friction();
        Map<String, List<Colonist>> groups = new HashMap<>();
        for (Colonist c : colony.colonists) {
            if (!c.present() || c.is(Colonist.PRISONER)) {
                continue;
            }
            if (c.home >= 0) {
                groups.computeIfAbsent("home:" + c.home, k -> new ArrayList<>()).add(c);
            }
            if (c.job != null) {
                groups.computeIfAbsent("job:" + c.job, k -> new ArrayList<>()).add(c);
            }
        }
        Set<UUID> quarrelled = new HashSet<>();
        List<String> keys = new ArrayList<>(groups.keySet());
        keys.sort(Comparator.naturalOrder());
        for (String key : keys) {
            List<Colonist> g = groups.get(key);
            for (int i = 0; i < g.size(); i++) {
                for (int k = i + 1; k < g.size(); k++) {
                    Colonist a = g.get(i);
                    Colonist b = g.get(k);
                    if (!a.alive || !b.alive || quarrelled.contains(a.id()) || quarrelled.contains(b.id())) {
                        continue;
                    }
                    double ab = opinion(a, b);
                    double ba = opinion(b, a);
                    double worst = Math.min(ab, ba);
                    if (worst >= f.hateBelow()) {
                        continue;
                    }
                    double perDay = f.quarrelPerDay() * (-worst / 100.0) * peace;
                    if (random.nextDouble() < Mood.chanceWithin(perDay, days)) {
                        quarrelled.add(a.id());
                        quarrelled.add(b.id());
                        Colonist attacker = ab <= ba ? a : b;
                        quarrel(level, colony, attacker, attacker == a ? b : a, now, s, random);
                    }
                }
            }
        }
    }

    /** Two who hate each other quarrel; some quarrels come to blows, and an evil hand may kill. */
    public static void quarrel(ServerLevel level, Colony colony, Colonist attacker, Colonist victim, long now,
            Settings s, RandomSource random) {
        JusticeSettings.Friction f = s.justice().friction();
        ColonySim.remember(attacker, id("quarrel"), now);
        ColonySim.remember(victim, id("quarrel"), now);
        Events.log(level.getServer(), colony, Events.QUARREL, attacker, victim.name());
        if (random.nextDouble() >= f.assaultShare()) {
            return;
        }
        ColonySim.remember(victim, id("assaulted"), now);
        boolean murder = attacker.morality < 0 && random.nextDouble() < f.murderShare();
        victim.health = Math.max(0, victim.health - f.assaultDamage());
        if (murder || victim.health <= 0) {
            ColonySim.die(level, colony, victim, now, "murdered by " + attacker.name());
            report(level, colony, MURDER, attacker, victim, Map.of(), now, s, random);
        } else {
            report(level, colony, ASSAULT, attacker, victim, Map.of(), now, s, random);
        }
    }

    // ---- crimes

    private static void crimes(ServerLevel level, Colony colony, long now, double days, Settings s,
            RandomSource random, double crimeFactor) {
        JusticeSettings.Crime cr = s.justice().crime();
        List<Colonist> handlers = workers(colony, "handle");
        long slaves = colony.colonists.stream().filter(c -> c.alive && c.is(Colonist.SLAVE)).count();
        double watched = 0;
        if (slaves > 0) {
            double perHandler = handlers.isEmpty() ? 0 : Defs.JOBS.entries().get(handlers.get(0).job).perWorker();
            watched = Math.min(1, handlers.size() * perHandler / slaves);
        }
        for (Colonist c : new ArrayList<>(colony.colonists)) {
            if (!c.present()) {
                continue;
            }
            // escapes: prisoners past the guards, slaves past their handlers
            if (c.is(Colonist.PRISONER) || c.is(Colonist.SLAVE)) {
                double perDay = cr.escapePerDay() * (c.is(Colonist.SLAVE) ? 1 - watched : crimeFactor);
                if (random.nextDouble() < Mood.chanceWithin(perDay, days)) {
                    escape(level, colony, c, now, s, random);
                    continue;
                }
                if (c.is(Colonist.PRISONER)) {
                    continue;
                }
            }
            double crime = c.trait("crime") * crimeFactor;
            if (c.mood < cr.desertMoodBelow() && !c.is(Colonist.SLAVE)) {
                double perDay = cr.desertPerDay() * (cr.desertMoodBelow() - c.mood) / cr.desertMoodBelow() * crime;
                if (random.nextDouble() < Mood.chanceWithin(perDay, days)) {
                    desert(level, colony, c, now, s, random);
                    continue;
                }
            }
            if (c.mood < cr.moodBelow()) {
                double perDay = cr.theftPerDay() * (cr.moodBelow() - c.mood) / cr.moodBelow()
                        * Math.max(0, 1 - c.morality) * crime;
                if (random.nextDouble() < Mood.chanceWithin(perDay, days)) {
                    steal(level, colony, c, now, s, random);
                }
            }
            if (c.morality < 0 && random.nextDouble() < Mood.chanceWithin(cr.falseWitnessPerDay() * -c.morality,
                    days)) {
                falseWitness(level, colony, c, now, s, random);
            }
        }
    }

    /** A theft from the stores: up to {@code steal_max} of one item, kept by the thief until caught. */
    public static void steal(ServerLevel level, Colony colony, Colonist thief, long now, Settings s,
            RandomSource random) {
        List<Map.Entry<ResourceLocation, Integer>> items = new ArrayList<>(colony.stock.view().entrySet());
        if (items.isEmpty()) {
            return;
        }
        items.sort(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)));
        var pick = items.get(random.nextInt(items.size()));
        int n = colony.stock.take(pick.getKey(), Math.min(pick.getValue(), Math.max(1, s.justice().crime().stealMax())));
        if (n <= 0) {
            return;
        }
        thief.loot.merge(pick.getKey(), n, Integer::sum);
        report(level, colony, THEFT, thief, null, Map.of(pick.getKey(), n), now, s, random);
    }

    private static void desert(ServerLevel level, Colony colony, Colonist c, long now, Settings s,
            RandomSource random) {
        // only a guard at the gate stops a deserter; a witness just watches them go
        if (caughtByGuard(level, colony, DESERTION, c, null, Map.of(), now, s, random)) {
            return;
        }
        leave(level, colony, c, now, "deserted");
    }

    private static void escape(ServerLevel level, Colony colony, Colonist c, long now, Settings s,
            RandomSource random) {
        if (caughtByGuard(level, colony, ESCAPE, c, null, Map.of(), now, s, random)) {
            return;
        }
        leave(level, colony, c, now, "escaped");
    }

    /** Gone from the colony (deserted, escaped, exiled): not dead, but not theirs any more. */
    static void leave(ServerLevel level, Colony colony, Colonist c, long now, String why) {
        c.alive = false;
        c.died = now;
        c.cause = why;
        c.job = null;
        c.home = -1;
        Events.log(level.getServer(), colony, Events.LEFT, c, why);
    }

    private static void falseWitness(ServerLevel level, Colony colony, Colonist liar, long now, Settings s,
            RandomSource random) {
        List<Colonist> hated = colony.colonists.stream().filter(o -> o != liar && o.present()
                && !o.is(Colonist.PRISONER) && hates(liar, o, s)).toList();
        if (hated.isEmpty()) {
            return;
        }
        Colonist target = hated.get(random.nextInt(hated.size()));
        open(level, colony, THEFT, target, null, null, "witness", liar, Map.of(), now);
    }

    // ---- catching crime

    /** Whether an official takes a bribe: only the evil do, by the corruption setting, their race and traits. */
    public static boolean bribed(Colonist official, Settings s, RandomSource random) {
        if (official.morality >= 0) {
            return false;
        }
        double resistance = Defs.race(official.who.race()).map(r -> r.extra().corruptionResistance()).orElse(0.5);
        double p = s.justice().crime().corruption() * (1 - resistance) * -official.morality
                * official.trait("corruptibility");
        return random.nextDouble() < p;
    }

    private static boolean caughtByGuard(ServerLevel level, Colony colony, String crime, Colonist culprit,
            Colonist victim, Map<ResourceLocation, Integer> loot, long now, Settings s, RandomSource random) {
        List<Colonist> guards = workers(colony, "guard");
        guards.remove(culprit);
        if (guards.isEmpty() || random.nextDouble() >= Prejudice.any(s.justice().crime().guardCatch(), guards.size())) {
            return false;
        }
        Colonist g = guards.get(random.nextInt(guards.size()));
        if (bribed(g, s, random)) {
            return false;
        }
        open(level, colony, crime, culprit, culprit, victim, "guard", g, loot, now);
        return true;
    }

    /** A crime is done: guards may catch it, else a witness may see it; either may be bribed to keep quiet. */
    public static void report(ServerLevel level, Colony colony, String crime, Colonist culprit, Colonist victim,
            Map<ResourceLocation, Integer> loot, long now, Settings s, RandomSource random) {
        Events.log(level.getServer(), colony, Events.CRIME, culprit, crime);
        if (caughtByGuard(level, colony, crime, culprit, victim, loot, now, s, random)) {
            return;
        }
        List<Colonist> others = colony.colonists.stream().filter(o -> o.present() && o != culprit && o != victim
                && !o.is(Colonist.PRISONER)).toList();
        if (others.isEmpty() || random.nextDouble() >= s.justice().crime().witnessCatch()) {
            return;
        }
        Colonist w = others.get(random.nextInt(others.size()));
        if (bribed(w, s, random)) {
            return;
        }
        open(level, colony, crime, culprit, culprit, victim, "witness", w, loot, now);
    }

    /** Opens a case. {@code culprit} null: a false accusation. */
    public static Case open(ServerLevel level, Colony colony, String crime, Colonist accused, Colonist culprit,
            Colonist victim, String evidence, Colonist by, Map<ResourceLocation, Integer> loot, long now) {
        JusticeState js = colony.justice;
        Case k = new Case(js.nextCase++, crime, accused.id(), culprit == null ? null : culprit.id(),
                victim == null ? null : victim.id(), evidence, by == null ? null : by.id(), now, loot);
        js.cases.add(k);
        return k;
    }

    // ---- judging

    /** How the colony judges now: the first policy that says, else the owner by hand. */
    public static String mode(Colony colony) {
        for (ResourceLocation p : colony.policies) {
            PolicyDef def = Defs.POLICIES.entries().get(p);
            if (def != null && def.justice().isPresent()) {
                return def.justice().get();
            }
        }
        return OWNER;
    }

    /** The punishment for a crime: the first policy that names one, else the settings' default. */
    public static String punishment(Colony colony, String crime, Settings s) {
        for (ResourceLocation p : colony.policies) {
            PolicyDef def = Defs.POLICIES.entries().get(p);
            if (def != null && def.punishments().containsKey(crime)) {
                return def.punishments().get(crime);
            }
        }
        return s.justice().sentences().punishments().getOrDefault(crime, "fine");
    }

    private static void judge(ServerLevel level, Colony colony, long now, Settings s, RandomSource random) {
        String mode = mode(colony);
        List<Colonist> judges = new ArrayList<>(workers(colony, "judge"));
        judges.sort(Comparator.comparingDouble((Colonist c) -> -c.skill(Defs.JOBS.entries().get(c.job).skill())));
        for (Case k : new ArrayList<>(colony.justice.open())) {
            Colonist accused = colony.colonist(k.accused).filter(c -> c.alive).orElse(null);
            if (accused == null) {
                k.status = Case.DROPPED;
                continue;
            }
            switch (mode) {
                case MAGISTRATE -> verdict(level, colony, k, true, null, now, s);
                case MOB -> verdict(level, colony, k, true, "lynch", now, s);
                case COURT -> {
                    if (!judges.isEmpty()) {
                        verdict(level, colony, k, court(k, judges.get(0), s, random), null, now, s);
                    }
                }
                default -> { }
            }
        }
    }

    /** A judge's verdict: a bribed judge acquits the guilty; else right by skill, wrong otherwise. */
    public static boolean court(Case k, Colonist judge, Settings s, RandomSource random) {
        boolean truth = k.isTrue();
        if (truth && bribed(judge, s, random)) {
            return false;
        }
        JobDef job = Defs.JOBS.entries().get(judge.job);
        double skill = job == null ? 0 : judge.skill(job.skill());
        double right = Math.min(0.99, s.justice().crime().judgeBase() + s.justice().crime().judgePerSkill() * skill);
        return random.nextDouble() < right ? truth : !truth;
    }

    /**
     * Closes a case. Guilty: the loot goes back to the stores and the punishment is carried out ({@code forced}
     * overrides the policy's: "lynch" for a mob).
     */
    public static void verdict(ServerLevel level, Colony colony, Case k, boolean guilty, String forced, long now,
            Settings s) {
        k.status = guilty ? Case.GUILTY : Case.INNOCENT;
        Colonist accused = colony.colonist(k.accused).orElse(null);
        Events.log(level.getServer(), colony, Events.VERDICT, accused, k.crime + ": " + k.status);
        if (!guilty || accused == null || !accused.alive) {
            return;
        }
        accused.loot.forEach(colony.stock::add);
        accused.loot.clear();
        String p = forced != null ? forced : punishment(colony, k.crime, s);
        k.punishment = punish(level, colony, accused, k.crime, p, now, s);
    }

    /** Carries out a punishment; returns the one done (prison falls back to labour without a free cell). */
    public static String punish(ServerLevel level, Colony colony, Colonist c, String crime, String punishment,
            long now, Settings s) {
        double days = s.justice().sentences().days().getOrDefault(crime, 3.0);
        switch (punishment) {
            case "prison" -> {
                if (freeCells(colony, s) <= 0) {
                    return punish(level, colony, c, crime, "labour", now, s);
                }
                c.status = Colonist.PRISONER;
                c.statusUntil = now + (long) (days * ColonySim.DAY);
                c.job = null;
                c.home = -1;
            }
            case "labour" -> {
                if (!c.is(Colonist.SLAVE)) {
                    c.status = Colonist.LABOUR;
                    c.statusUntil = now + (long) (days * ColonySim.DAY);
                }
            }
            case "exile" -> leave(level, colony, c, now, "exiled");
            case "enslave" -> {
                c.status = Colonist.SLAVE;
                c.statusUntil = 0;
            }
            case "execute", "lynch" -> {
                ColonySim.die(level, colony, c, now, punishment.equals("lynch") ? "lynched" : "executed");
                for (Colonist o : colony.colonists) {
                    if (!o.alive) {
                        continue;
                    }
                    if (o.morality > 0.2) {
                        ColonySim.remember(o, id(punishment.equals("lynch") ? "lynching" : "execution_grief"), now);
                    } else if (o.morality < -0.2) {
                        ColonySim.remember(o, id("execution_relish"), now);
                    }
                }
            }
            default -> {
                ColonySim.remember(c, id("fined"), now);
                return "fine";
            }
        }
        return punishment;
    }

    /** Cell beds not taken: cells are the settings' room type, one prisoner a bed. */
    public static int freeCells(Colony colony, Settings s) {
        ResourceLocation cell = s.justice().sentences().cell();
        int beds = colony.openRooms().stream().filter(r -> r.type().equals(cell)).mapToInt(r -> r.beds().size()).sum();
        long held = colony.colonists.stream().filter(c -> c.alive && c.is(Colonist.PRISONER)).count();
        return (int) (beds - held);
    }

    /** Frees a prisoner, labourer or slave (the owner's mercy). */
    public static boolean free(Colony colony, UUID id) {
        Colonist c = colony.colonist(id).filter(x -> x.alive).orElse(null);
        if (c == null || c.is(Colonist.FREE)) {
            return false;
        }
        c.status = Colonist.FREE;
        c.statusUntil = 0;
        return true;
    }

    /** Old open cases are dropped; judged ones beyond the last few leave the colony's records. */
    private static void tidy(Colony colony, long now, JusticeSettings j) {
        long maxAge = (long) (j.crime().caseDays() * ColonySim.DAY);
        for (Case k : colony.justice.cases) {
            if (k.open() && now - k.at > maxAge) {
                k.status = Case.DROPPED;
            }
        }
        List<Case> closed = colony.justice.cases.stream().filter(k -> !k.open()).toList();
        int extra = closed.size() - JusticeState.KEEP_JUDGED;
        for (int i = 0; i < extra; i++) {
            colony.justice.cases.remove(closed.get(i));
        }
    }
}
