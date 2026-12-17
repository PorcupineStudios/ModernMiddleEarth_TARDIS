package com.porcupinestudios.stormlight.entity;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

/**
 * How chulls grow ({@code growth} in {@code data/stormlight_archive/creature/chull.json}): six stages from cremling-sized
 * larva to elder, each a molt apart. The time in each stage grows about threefold, so the early molts come quickly
 * and the last take many in-game weeks of the chull being near players (it only grows while it ticks). Being fed
 * lately speeds growth, crowding slows it, and no help ever makes it more than {@code cap} times faster. Every chull
 * has a hidden potential, the last stage it can ever reach: most stop as adults, few become great, and only a few in a
 * hundred can become elders. Calves often take after a parent. Elders drop the great gemhearts.
 */
public final class ChullGrowth {
    /** One stage: its name, height (blocks), health, armour, and ticks of growth until it molts (0: the last). */
    public record Stage(String name, float height, float health, float armor, long ticks) {}

    /** A gemheart a chull of at least {@code stage} drops, with a chance. */
    public record Gemheart(int stage, ResourceLocation item, float chance) {}

    public final List<Stage> stages = new ArrayList<>();
    public final float fedSpeed;
    public final long fedTicks;
    public final float cap;
    public final double crowdRadius;
    public final int crowdCount;
    public final float crowdFactor;
    /** Weights of the potential (the stage it stops at), indexed by stage number. */
    public final float[] potentialWeights;
    public final float inheritChance;
    /** Weights of a wild chull's stage, indexed by stage number. */
    public final float[] wildStageWeights;
    public final float plainsElderBoost;
    public final int moltTicks;
    public final int softTicks;
    public final float softArmor;
    public final int breedFromStage;
    public final List<Gemheart> gemhearts = new ArrayList<>();

    ChullGrowth(JsonObject g) {
        for (JsonElement e : g.getAsJsonArray("stages")) {
            JsonObject o = e.getAsJsonObject();
            stages.add(new Stage(o.get("name").getAsString(), o.get("height").getAsFloat(), o.get("health").getAsFloat(),
                    o.get("armor").getAsFloat(), o.get("ticks").getAsLong()));
        }
        JsonObject sp = g.getAsJsonObject("speed");
        fedSpeed = sp.get("fed").getAsFloat();
        fedTicks = sp.get("fed_ticks").getAsLong();
        cap = sp.get("cap").getAsFloat();
        JsonObject cr = g.getAsJsonObject("crowding");
        crowdRadius = cr.get("radius").getAsDouble();
        crowdCount = cr.get("count").getAsInt();
        crowdFactor = cr.get("factor").getAsFloat();
        potentialWeights = weights(g.getAsJsonObject("potential_weights"));
        inheritChance = g.get("inherit_chance").getAsFloat();
        wildStageWeights = weights(g.getAsJsonObject("wild_stage_weights"));
        plainsElderBoost = g.get("plains_elder_boost").getAsFloat();
        moltTicks = g.get("molt_ticks").getAsInt();
        softTicks = g.get("soft_ticks").getAsInt();
        softArmor = g.get("soft_armor").getAsFloat();
        breedFromStage = g.get("breed_from_stage").getAsInt();
        for (JsonElement e : g.getAsJsonArray("gemhearts")) {
            JsonObject o = e.getAsJsonObject();
            gemhearts.add(new Gemheart(o.get("stage").getAsInt(), ResourceLocation.parse(o.get("item").getAsString()),
                    o.get("chance").getAsFloat()));
        }
    }

    private float[] weights(JsonObject o) {
        float[] w = new float[stages.size() + 1];
        for (var e : o.entrySet()) {
            w[Integer.parseInt(e.getKey())] = e.getValue().getAsFloat();
        }
        return w;
    }

    public int maxStage() {
        return stages.size();
    }

    /** A stage by number (1 = cremling). */
    public Stage stage(int n) {
        return stages.get(Math.max(1, Math.min(n, stages.size())) - 1);
    }

    /** How much faster than normal it grows now: fed lately, crowded, never above the cap. */
    public float speed(boolean fed, int neighbours) {
        float s = fed ? fedSpeed : 1f;
        if (neighbours >= crowdCount) {
            s *= crowdFactor;
        }
        return Math.min(s, cap);
    }

    /** A potential for a new chull. */
    public int rollPotential(RandomSource random) {
        return rollPotential(false, random);
    }

    /** A wild potential; on the Shattered Plains the two biggest are {@code plains_elder_boost} times likelier. */
    public int rollPotential(boolean plains, RandomSource random) {
        float[] w = potentialWeights.clone();
        if (plains) {
            for (int s = maxStage() - 1; s < w.length; s++) {
                w[s] *= plainsElderBoost;
            }
        }
        return pick(w, random, 1);
    }

    /** A calf's potential: often a parent's (either one), otherwise rolled afresh. */
    public int inheritPotential(int a, int b, RandomSource random) {
        if (random.nextFloat() < inheritChance) {
            return random.nextBoolean() ? a : b;
        }
        return rollPotential(random);
    }

    /** A wild chull's stage, no higher than its potential; elders are commoner on the Shattered Plains. */
    public int rollWildStage(int potential, boolean plains, RandomSource random) {
        float[] w = wildStageWeights.clone();
        for (int s = 1; s < w.length; s++) {
            if (s > potential) {
                w[s] = 0;
            } else if (plains && s >= maxStage() - 1) {
                w[s] *= plainsElderBoost;
            }
        }
        return pick(w, random, Math.min(potential, 1));
    }

    private static int pick(float[] w, RandomSource random, int fallback) {
        float total = 0;
        for (float x : w) {
            total += x;
        }
        if (total <= 0) {
            return fallback;
        }
        float r = random.nextFloat() * total;
        for (int i = 1; i < w.length; i++) {
            r -= w[i];
            if (r < 0) {
                return i;
            }
        }
        return w.length - 1;
    }
}
