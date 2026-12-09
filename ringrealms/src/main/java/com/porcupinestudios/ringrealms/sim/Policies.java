package com.porcupinestudios.ringrealms.sim;

import com.porcupinestudios.ringrealms.def.Defs;
import com.porcupinestudios.ringrealms.def.LevelDef;
import com.porcupinestudios.ringrealms.def.PolicyDef;
import com.porcupinestudios.ringrealms.rules.PolicyBudget;
import com.porcupinestudios.ringrealms.state.Colony;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** A colony's policies against its level: modifiers, budget, and taking or dropping one. */
public final class Policies {
    private Policies() {}

    /** The product of a named modifier over the colony's policies (1 when none set it). */
    public static double modifier(Colony colony, String key) {
        double m = Research.perk(colony, key);
        for (ResourceLocation id : colony.policies) {
            PolicyDef p = Defs.POLICIES.entries().get(id);
            if (p != null) {
                m *= p.modifiers().getOrDefault(key, 1.0);
            }
        }
        return m;
    }

    public static LevelDef level(Colony colony) {
        LevelDef best = new LevelDef(1, "Settlement", 0, java.util.Map.of(), 2, 1);
        for (LevelDef l : Defs.levels()) {
            if (l.level() <= colony.level) {
                best = l;
            }
        }
        return best;
    }

    public static List<PolicyBudget.Entry> entries(List<ResourceLocation> ids) {
        List<PolicyBudget.Entry> out = new ArrayList<>();
        for (ResourceLocation id : ids) {
            PolicyDef p = Defs.POLICIES.entries().get(id);
            if (p != null) {
                out.add(new PolicyBudget.Entry(id.toString(), p.complexity(), p.points(), p.minLevel(),
                        p.group().orElse("")));
            }
        }
        return out;
    }

    /** Why the colony can't hold these policies, or null. */
    public static String check(Colony colony, List<ResourceLocation> ids) {
        LevelDef l = level(colony);
        return PolicyBudget.check(entries(ids), colony.level, l.complexity(), l.points());
    }

    /** Takes the policy if off (dropping others of its group) or drops it if on. Returns why not, or null. */
    public static String toggle(Colony colony, ResourceLocation id) {
        PolicyDef def = Defs.POLICIES.entries().get(id);
        if (def == null) {
            return "no such policy";
        }
        if (!colony.policies.contains(id) && !Research.unlocked(colony, "policy", id)) {
            return "needs research first";
        }
        List<ResourceLocation> next = new ArrayList<>(colony.policies);
        if (!next.remove(id)) {
            def.group().ifPresent(g -> next.removeIf(o -> {
                PolicyDef od = Defs.POLICIES.entries().get(o);
                return od != null && od.group().filter(g::equals).isPresent();
            }));
            next.add(id);
        }
        String why = check(colony, next);
        if (why != null && next.contains(id)) {
            return why;
        }
        colony.policies.clear();
        colony.policies.addAll(next);
        return null;
    }

    /** Drops policies until the set fits (after a level loss or a data change), last taken first. */
    public static void fit(Colony colony) {
        while (!colony.policies.isEmpty() && check(colony, colony.policies) != null) {
            colony.policies.remove(colony.policies.size() - 1);
        }
    }
}
