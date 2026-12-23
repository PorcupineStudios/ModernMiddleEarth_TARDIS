package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.JobDef;
import com.porcupinestudios.ringrealms.def.NeedDef;
import com.porcupinestudios.ringrealms.def.RaceDef;
import com.porcupinestudios.ringrealms.def.SubraceDef;
import com.porcupinestudios.ringrealms.rules.WeightedRoll;
import com.porcupinestudios.ringrealms.state.Colonist;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.state.NeedState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/**
 * Making newcomers: the race by weight times every bias, then the subrace (a second roll), then stats, skills,
 * passions and a name. Other mods add biases (who rules the land, the founder's alignment, prestige) with
 * {@link #addBias}.
 */
public final class Recruit {
    public static final List<String> STATS = List.of("strength", "intelligence", "charisma", "wisdom", "dexterity");

    /** A recruitment bias: a factor on a race's weight for this colony (1 = no change). */
    @FunctionalInterface
    public interface Bias {
        double factor(ServerLevel level, Colony colony, ResourceLocation race);
    }

    private static final List<Bias> BIASES = new CopyOnWriteArrayList<>();

    private Recruit() {}

    public static void addBias(Bias bias) {
        BIASES.add(bias);
    }

    /**
     * A new colonist for the colony, or empty when no race is loaded: the race by its weight times every bias and
     * its peoples' nearness ({@link #nearness}), then the subrace by its weight times its own nearness. A race is as near as its nearest people.
     */
    public static Optional<Colonist> roll(ServerLevel level, Colony colony, long now, RandomSource random) {
        List<Map.Entry<ResourceLocation, RaceDef>> races = new ArrayList<>(Defs.RACES.entries().entrySet());
        races.sort(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)));
        Map<ResourceLocation, Double> near = nearness(colony);
        var pick = WeightedRoll.raceThenSubrace(races, e -> {
                    double w = e.getValue().weight() * raceNearness(e.getKey(), near);
                    for (Bias b : BIASES) {
                        w *= Math.max(0, b.factor(level, colony, e.getKey()));
                    }
                    return w;
                }, e -> Defs.subracesOf(e.getKey()),
                e -> e.getValue().weight() * near.getOrDefault(e.getKey(), 1.0), random);
        return pick.map(p -> make(p.getKey().getKey(), p.getKey().getValue(),
                p.getValue().map(Map.Entry::getKey), p.getValue().map(Map.Entry::getValue), colony, now, random));
    }

    /**
     * Each subrace's nearness to the colony ({@code rules/HomeDistance} on the nearest of its homes in the colony's
     * world; a subrace without homes uses its race's other subraces' homes). A subrace whose homes are all in other
     * worlds, or that has none at all, gets 1: distance changes nothing there.
     */
    public static Map<ResourceLocation, Double> nearness(Colony colony) {
        var im = Defs.settings().immigration();
        Map<ResourceLocation, List<SubraceDef.Home>> byRace = new HashMap<>();
        for (SubraceDef s : Defs.SUBRACES.entries().values()) {
            byRace.computeIfAbsent(s.race(), k -> new ArrayList<>()).addAll(s.homes());
        }
        Map<ResourceLocation, Double> out = new HashMap<>();
        for (Map.Entry<ResourceLocation, SubraceDef> e : Defs.SUBRACES.entries().entrySet()) {
            List<SubraceDef.Home> homes = e.getValue().homes().isEmpty()
                    ? byRace.getOrDefault(e.getValue().race(), List.of()) : e.getValue().homes();
            double best = Double.MAX_VALUE;
            for (SubraceDef.Home h : homes) {
                if (h.dimension().equals(colony.charter.dimension())) {
                    double dx = h.x() - colony.hall().getX();
                    double dz = h.z() - colony.hall().getZ();
                    best = Math.min(best, Math.sqrt(dx * dx + dz * dz));
                }
            }
            out.put(e.getKey(), best == Double.MAX_VALUE ? 1.0
                    : com.porcupinestudios.ringrealms.rules.HomeDistance.factor(best, im.homeNear(), im.homeHalf(),
                            im.homeFloor()));
        }
        return out;
    }

    /**
     * A race's nearness: that of its nearest people (a race is as near as its closest home); 1 for a race without
     * subraces.
     */
    static double raceNearness(ResourceLocation race, Map<ResourceLocation, Double> near) {
        double best = -1;
        for (Map.Entry<ResourceLocation, SubraceDef> e : Defs.subracesOf(race)) {
            best = Math.max(best, near.getOrDefault(e.getKey(), 1.0));
        }
        return best < 0 ? 1 : best;
    }

    /** Each trait by its chance, in id order, one per group. */
    static void rollTraits(Colonist c, RandomSource random) {
        java.util.Set<String> groups = new java.util.HashSet<>();
        List<Map.Entry<ResourceLocation, com.porcupinestudios.ringrealms.def.TraitDef>> traits =
                new ArrayList<>(Defs.TRAITS.entries().entrySet());
        traits.sort(Map.Entry.comparingByKey(Comparator.comparing(ResourceLocation::toString)));
        for (var e : traits) {
            var t = e.getValue();
            if (t.group().map(groups::contains).orElse(false) || random.nextDouble() >= t.chance()) {
                continue;
            }
            c.traits.add(e.getKey());
            t.group().ifPresent(groups::add);
        }
    }

    /** A newcomer who is already somebody ({@code sim/Towns}, {@code sim/Taken}); empty if their race is gone. */
    static Optional<Colonist> known(Colonist.Who who, Colony colony, long now, RandomSource random) {
        return Defs.race(who.race()).map(race -> {
            Colonist like = make(who.race(), race, who.subrace(), who.subrace().map(Defs.SUBRACES.entries()::get),
                    colony, now, random);
            Colonist c = new Colonist(who, like.skills, like.morality);
            c.traits.addAll(like.traits);
            c.needs.putAll(like.needs);
            return c;
        });
    }

    public static Colonist make(ResourceLocation raceId, RaceDef race, Optional<ResourceLocation> subraceId,
            Optional<SubraceDef> subrace, Colony colony, long now, RandomSource random) {
        Map<String, Integer> stats = new HashMap<>();
        for (String s : STATS) {
            RaceDef.StatRange r = race.stats().getOrDefault(s, new RaceDef.StatRange(5, 15));
            stats.put(s, r.min() + random.nextInt(Math.max(1, r.max() - r.min() + 1)));
        }
        Set<String> skills = new HashSet<>();
        for (JobDef j : Defs.JOBS.entries().values()) {
            skills.add(j.skill());
        }
        Map<String, Integer> passions = new HashMap<>();
        Map<String, Double> skillLevels = new HashMap<>();
        for (String skill : skills.stream().sorted().toList()) {
            double chance = race.passions().getOrDefault(skill, 0.0);
            int passion = 0;
            if (random.nextDouble() < chance) {
                passion = random.nextDouble() < 0.25 ? 2 : 1;
            } else if (random.nextDouble() < 0.02) {
                passion = 1; // the rare outlier
            }
            if (passion > 0) {
                passions.put(skill, passion);
            }
            int bonus = subrace.map(s -> s.skillBonus().getOrDefault(skill, 0)).orElse(0);
            skillLevels.put(skill, (double) random.nextInt(4) + 2 * passion + bonus);
        }
        List<String> names = subrace.filter(s -> !s.names().isEmpty()).map(SubraceDef::names)
                .orElse(race.extra().names());
        String name = names.isEmpty() ? "Settler " + (colony.colonists.size() + 1)
                : names.get(random.nextInt(names.size()));
        long born = now - (long) (race.adultAge() + random.nextInt(Math.max(1, race.adultAge()))) * ColonySim.DAY;
        int skins = subrace.filter(s -> !s.skins().isEmpty()).map(s -> s.skins().size()).orElse(race.skins().size());
        Colonist.Who who = new Colonist.Who(UUID.randomUUID(), name, raceId, subraceId, born, stats, passions,
                skins == 0 ? 0 : random.nextInt(skins));
        double morality = Math.max(-1, Math.min(1, race.extra().morality() + (random.nextDouble() - 0.5) * 0.2));
        Colonist c = new Colonist(who, skillLevels, morality);
        rollTraits(c, random);
        for (Map.Entry<ResourceLocation, NeedDef> e : Defs.NEEDS.entries().entrySet()) {
            if (e.getValue().appliesTo(raceId)) {
                c.needs.put(e.getKey().getPath(), new NeedState(e.getValue().start(), now, 0));
            }
        }
        return c;
    }
}
