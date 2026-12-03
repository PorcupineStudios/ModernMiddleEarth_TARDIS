package com.porcupinestudios.ringrealms.rules;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Stellaris-style policy budget (Aaron, 2026-12-02): a colony holds policies up to its level's complexity, and its
 * points (the level's plus every policy's, which may be negative) must stay at or above 0. Taking bad policies (which
 * give points) pays for good ones (which cost them).
 */
public final class PolicyBudget {
    private PolicyBudget() {}

    /** A policy as the budget sees it. */
    public record Entry(String id, int complexity, int points, int minLevel, String group) {}

    /** Why a set of policies is not allowed, or null when it is. */
    public static String check(Collection<Entry> policies, int level, int complexityCap, int basePoints) {
        int complexity = 0;
        int points = basePoints;
        Set<String> groups = new HashSet<>();
        for (Entry e : policies) {
            if (e.minLevel() > level) {
                return e.id() + " needs colony level " + e.minLevel();
            }
            if (e.group() != null && !e.group().isEmpty() && !groups.add(e.group())) {
                return "only one " + e.group() + " policy at a time";
            }
            complexity += e.complexity();
            points += e.points();
        }
        if (complexity > complexityCap) {
            return "too complex: " + complexity + " of " + complexityCap;
        }
        if (points < 0) {
            return "not enough policy points: " + points;
        }
        return null;
    }

    public static int complexity(Collection<Entry> policies) {
        return policies.stream().mapToInt(Entry::complexity).sum();
    }

    public static int points(Collection<Entry> policies, int basePoints) {
        return basePoints + policies.stream().mapToInt(Entry::points).sum();
    }
}
