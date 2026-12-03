package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;

/**
 * One colonist, kept as data whether or not a body walks for them. Bodies ({@code body/ColonistEntity}) only point at
 * a colonist by id.
 */
public final class Colonist {
    /** Who they are: set at arrival. */
    public record Who(UUID id, String name, ResourceLocation race, Optional<ResourceLocation> subrace, long born,
            Map<String, Integer> stats, Map<String, Integer> passions, int skin) {
        static final MapCodec<Who> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Who::id),
                Codec.STRING.fieldOf("name").forGetter(Who::name),
                ResourceLocation.CODEC.fieldOf("race").forGetter(Who::race),
                ResourceLocation.CODEC.optionalFieldOf("subrace").forGetter(Who::subrace),
                Codec.LONG.fieldOf("born").forGetter(Who::born),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("stats").forGetter(Who::stats),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("passions", Map.of())
                        .forGetter(Who::passions),
                Codec.INT.optionalFieldOf("skin", 0).forGetter(Who::skin))
                .apply(i, Who::new));
    }

    public static final Codec<Colonist> CODEC = RecordCodecBuilder.create(i -> i.group(
            Who.CODEC.forGetter(c -> c.who),
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).optionalFieldOf("skills", Map.of()).forGetter(c -> c.skills),
            Codec.unboundedMap(Codec.STRING, NeedState.CODEC).optionalFieldOf("needs", Map.of())
                    .forGetter(c -> c.needs),
            Memory.CODEC.listOf().optionalFieldOf("memories", List.of()).forGetter(c -> c.memories),
            Codec.DOUBLE.optionalFieldOf("health", 100.0).forGetter(c -> c.health),
            Codec.INT.optionalFieldOf("starvation", 0).forGetter(c -> c.starvation),
            Codec.LONG.optionalFieldOf("starvation_since", 0L).forGetter(c -> c.starvationSince),
            ResourceLocation.CODEC.optionalFieldOf("job").forGetter(c -> Optional.ofNullable(c.job)),
            Codec.INT.optionalFieldOf("home", -1).forGetter(c -> c.home),
            Codec.STRING.optionalFieldOf("state", "ok").forGetter(c -> c.state),
            Codec.LONG.optionalFieldOf("state_until", 0L).forGetter(c -> c.stateUntil),
            Codec.DOUBLE.optionalFieldOf("morality", 0.0).forGetter(c -> c.morality),
            Codec.BOOL.optionalFieldOf("alive", true).forGetter(c -> c.alive),
            Codec.LONG.optionalFieldOf("died", 0L).forGetter(c -> c.died),
            Codec.STRING.optionalFieldOf("cause", "").forGetter(c -> c.cause))
            .apply(i, Colonist::new));

    public final Who who;
    public final Map<String, Double> skills;
    public final Map<String, NeedState> needs;
    public final List<Memory> memories;
    public double health;
    /** Starvation step ({@code rules/Starvation}). */
    public int starvation;
    /** When the current starvation step (or recovery from it) began. */
    public long starvationSince;
    public ResourceLocation job;
    /** The home room id, -1 = none. */
    public int home;
    /** ok, sulk, binge, wander (breaks), inspired, sick (bed-bound). */
    public String state;
    public long stateUntil;
    public double morality;
    public boolean alive;
    public long died;
    public String cause;
    /** Not saved: the mood worked out at the last step. */
    public transient double mood = 50;

    private Colonist(Who who, Map<String, Double> skills, Map<String, NeedState> needs, List<Memory> memories,
            double health, int starvation, long starvationSince, Optional<ResourceLocation> job, int home, String state,
            long stateUntil, double morality, boolean alive, long died, String cause) {
        this.who = who;
        this.skills = new HashMap<>(skills);
        this.needs = new HashMap<>(needs);
        this.memories = new ArrayList<>(memories);
        this.health = health;
        this.starvation = starvation;
        this.starvationSince = starvationSince;
        this.job = job.orElse(null);
        this.home = home;
        this.state = state;
        this.stateUntil = stateUntil;
        this.morality = morality;
        this.alive = alive;
        this.died = died;
        this.cause = cause;
    }

    public Colonist(Who who, Map<String, Double> skills, double morality) {
        this(who, skills, Map.of(), List.of(), 100, 0, 0, Optional.empty(), -1, "ok", 0, morality, true, 0, "");
    }

    public UUID id() {
        return who.id();
    }

    public String name() {
        return who.name();
    }

    public int stat(String stat) {
        return who.stats().getOrDefault(stat, 10);
    }

    public double skill(String skill) {
        return skills.getOrDefault(skill, 0.0);
    }

    public int passion(String skill) {
        return who.passions().getOrDefault(skill, 0);
    }

    /** Age in years (one day is one year). */
    public double age(long now, long dayTicks) {
        return (now - who.born()) / (double) dayTicks;
    }

    public boolean working() {
        return alive && starvation < 3 && !state.equals("sick") && !state.equals("sulk") && !state.equals("wander");
    }
}
