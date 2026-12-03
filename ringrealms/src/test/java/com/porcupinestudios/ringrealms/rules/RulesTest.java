package com.porcupinestudios.ringrealms.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.porcupinestudios.ringrealms.rules.block.RuleContext;
import com.porcupinestudios.ringrealms.rules.block.RuleProgram;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** The pure rules behind Phase 1: rolls, mood, starvation steps, the policy budget and rule programs. */
class RulesTest {
    private static final double[] STEPS = {1, 2, 4};

    @Test
    void starvationGoesMoodWorkBedDeath() {
        int step = Starvation.FED;
        step = Starvation.next(step, 0, true, STEPS, 1);
        assertEquals(Starvation.MOOD, step);
        assertEquals(Starvation.MOOD, Starvation.next(step, 0.5, true, STEPS, 1));
        step = Starvation.next(step, 1, true, STEPS, 1);
        assertEquals(Starvation.WORK, step);
        step = Starvation.next(step, 2, true, STEPS, 1);
        assertEquals(Starvation.BED, step);
        assertEquals(Starvation.BED, Starvation.next(step, 3.9, true, STEPS, 1));
        step = Starvation.next(step, 4, true, STEPS, 1);
        assertEquals(Starvation.DEAD, step);
        assertEquals(Starvation.DEAD, Starvation.next(step, 10, false, STEPS, 1));
    }

    @Test
    void fedColonistsRecoverAStepADay() {
        assertEquals(Starvation.BED, Starvation.next(Starvation.BED, 0.5, false, STEPS, 1));
        assertEquals(Starvation.WORK, Starvation.next(Starvation.BED, 1, false, STEPS, 1));
        assertEquals(Starvation.FED, Starvation.next(Starvation.MOOD, 1, false, STEPS, 1));
    }

    @Test
    void moodStacksAndClamps() {
        var died = new Mood.Held("died", -8, 2, 0.5);
        assertEquals(50 - 8 - 4, Mood.of(50, List.of(died, died, died)), 1e-9);
        assertEquals(0, Mood.of(10, List.of(new Mood.Held("x", -50, 1, 1))), 1e-9);
        assertEquals(100, Mood.of(90, List.of(new Mood.Held("x", 50, 1, 1))), 1e-9);
        assertEquals(Mood.Band.MAJOR_BREAK, Mood.band(5, 25, 10, 85));
        assertEquals(Mood.Band.MINOR_BREAK, Mood.band(20, 25, 10, 85));
        assertEquals(Mood.Band.CONTENT, Mood.band(50, 25, 10, 85));
        assertEquals(Mood.Band.INSPIRED, Mood.band(90, 25, 10, 85));
        assertEquals(0.75, Mood.chanceWithin(0.5, 2), 1e-9);
    }

    @Test
    void policyBudget() {
        var longHours = new PolicyBudget.Entry("long_hours", 1, 1, 1, "hours");
        var shortHours = new PolicyBudget.Entry("short_hours", 1, -1, 1, "hours");
        var festivals = new PolicyBudget.Entry("festivals", 1, -1, 2, "");
        var gardens = new PolicyBudget.Entry("gardens", 1, -1, 1, "");
        assertNull(PolicyBudget.check(List.of(longHours, gardens), 1, 3, 0));
        assertNotNull(PolicyBudget.check(List.of(longHours, shortHours), 1, 3, 1), "one per group");
        assertNotNull(PolicyBudget.check(List.of(festivals), 1, 3, 1), "level");
        assertNotNull(PolicyBudget.check(List.of(gardens), 1, 3, 0), "points");
        assertNotNull(PolicyBudget.check(List.of(longHours, gardens), 1, 1, 0), "complexity");
    }

    @Test
    void weightedRollFollowsWeights() {
        RandomSource random = RandomSource.create(1);
        int a = 0;
        for (int i = 0; i < 10_000; i++) {
            if (WeightedRoll.pick(List.of("a", "b"), s -> s.equals("a") ? 3 : 1, random).orElseThrow().equals("a")) {
                a++;
            }
        }
        assertTrue(a > 7_200 && a < 7_800, "a picked " + a);
        assertTrue(WeightedRoll.pick(List.of("a"), s -> 0, random).isEmpty());
        var r = WeightedRoll.raceThenSubrace(List.of("dwarf"), s -> 1, s -> List.<String>of(), s -> 1, random);
        assertEquals("dwarf", r.orElseThrow().getKey());
        assertTrue(r.orElseThrow().getValue().isEmpty());
    }

    @Test
    void workSpeedGrowsWithSkillAndStat() {
        assertTrue(WorkMath.speed(0, 20, 10, 20) < WorkMath.speed(20, 20, 10, 20));
        assertTrue(WorkMath.speed(10, 20, 0, 20) < WorkMath.speed(10, 20, 20, 20));
    }

    /** A rule context over plain maps. */
    private static final class Ctx implements RuleContext {
        final Map<String, Double> readings = new HashMap<>();
        final Map<ResourceLocation, Double> stock = new HashMap<>();
        final Map<String, Double> vars = new HashMap<>();
        final Map<ResourceLocation, Integer> quotas = new HashMap<>();
        final Map<ResourceLocation, Integer> targets = new HashMap<>();

        public double read(String name) {
            return readings.getOrDefault(name, 0.0);
        }

        public double stock(ResourceLocation item) {
            return stock.getOrDefault(item, 0.0);
        }

        public double get(String var) {
            return vars.getOrDefault(var, 0.0);
        }

        public void setVar(String var, double value) {
            vars.put(var, value);
        }

        public void setQuota(ResourceLocation job, int count) {
            quotas.put(job, count);
        }

        public void setTarget(ResourceLocation item, int count) {
            targets.put(item, count);
        }
    }

    private static final String BREAD_RULE = """
            [{"name": "Bread", "every_periods": 2, "body": [
              {"type": "set_var", "name": "want", "value": {"type": "math", "op": "*",
                "a": {"type": "read", "name": "population"}, "b": {"type": "num", "value": 2}}},
              {"type": "set_target", "item": "minecraft:bread", "value": {"type": "get", "name": "want"}},
              {"type": "if", "cond": {"type": "logic", "op": "and",
                  "a": {"type": "compare", "op": "<", "a": {"type": "stock", "item": "minecraft:bread"},
                        "b": {"type": "get", "name": "want"}},
                  "b": {"type": "not", "a": {"type": "compare", "op": "=", "a": {"type": "num", "value": 1},
                        "b": {"type": "num", "value": 0}}}},
               "then": [{"type": "set_quota", "job": "ringrealms:cook", "value": {"type": "num", "value": 2}}],
               "else": [{"type": "set_quota", "job": "ringrealms:cook", "value": {"type": "num", "value": 0}}]}
            ]}]""";

    @Test
    void ruleProgramRunsAndRoundTrips() {
        List<RuleProgram> programs = RuleProgram.fromJson(BREAD_RULE).getOrThrow();
        assertEquals(1, programs.size());
        assertEquals(2, programs.get(0).everyPeriods());
        ResourceLocation bread = ResourceLocation.withDefaultNamespace("bread");
        ResourceLocation cook = ResourceLocation.fromNamespaceAndPath("ringrealms", "cook");
        Ctx ctx = new Ctx();
        ctx.readings.put("population", 10.0);
        ctx.stock.put(bread, 5.0);
        programs.get(0).run(ctx);
        assertEquals(20, ctx.targets.get(bread));
        assertEquals(2, ctx.quotas.get(cook));
        ctx.stock.put(bread, 50.0);
        programs.get(0).run(ctx);
        assertEquals(0, ctx.quotas.get(cook));
        // export, import, same program
        List<RuleProgram> again = RuleProgram.fromJson(RuleProgram.toJson(programs)).getOrThrow();
        assertEquals(programs, again);
        assertTrue(programs.get(0).blocks().contains("set_quota"));
    }

    @Test
    void badJsonIsRefused() {
        assertTrue(RuleProgram.fromJson("{not json").error().isPresent());
        assertTrue(RuleProgram.fromJson("[{\"name\": \"x\", \"body\": [{\"type\": \"explode\"}]}]").error().isPresent());
    }
}
