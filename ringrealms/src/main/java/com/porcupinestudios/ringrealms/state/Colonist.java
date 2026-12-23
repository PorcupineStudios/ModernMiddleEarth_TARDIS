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
import net.minecraft.world.item.ItemStack;

/**
 * One colonist, kept as data whether or not a body walks for them. Bodies ({@code body/ColonistEntity}) only point at
 * a colonist by id.
 */
public final class Colonist {
    /** Who they are: set at arrival. */
    public record Who(UUID id, String name, ResourceLocation race, Optional<ResourceLocation> subrace, long born,
            Map<String, Integer> stats, Map<String, Integer> passions, int skin) {
        public static final MapCodec<Who> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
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

    /**
     * Phase 3: who they are among others and before the law (a group of its own; codecs hold at most 16 fields).
     *
     * @param traits rolled at arrival ({@code ringrealms/trait})
     * @param acclimation 0 a newcomer holding their home faction's views, 1 fully of the colony's
     * @param status free, prisoner, labour (a forced labour sentence) or slave
     * @param statusUntil when a prison or labour sentence ends
     * @param loot what they stole and still hold
     */
    public record Social(List<ResourceLocation> traits, double acclimation, String status, long statusUntil,
            Map<ResourceLocation, Integer> loot) {
        static final MapCodec<Social> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.listOf().optionalFieldOf("traits", List.of()).forGetter(Social::traits),
                Codec.DOUBLE.optionalFieldOf("acclimation", 0.0).forGetter(Social::acclimation),
                Codec.STRING.optionalFieldOf("status", FREE).forGetter(Social::status),
                Codec.LONG.optionalFieldOf("status_until", 0L).forGetter(Social::statusUntil),
                Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("loot", Map.of())
                        .forGetter(Social::loot))
                .apply(i, Social::new));
    }

    /** Whether they live, and when and how they died (a group of its own; flattened, so saves read the same). */
    record Life(boolean alive, long died, String cause) {
        static final MapCodec<Life> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.BOOL.optionalFieldOf("alive", true).forGetter(Life::alive),
                Codec.LONG.optionalFieldOf("died", 0L).forGetter(Life::died),
                Codec.STRING.optionalFieldOf("cause", "").forGetter(Life::cause))
                .apply(i, Life::new));
    }

    /**
     * Kept away from their life by something outside the colony (sim/Taken): asleep in a pod, aboard a ship.
     *
     * @param reason lang key of what the colony is told
     * @param since when it began; their needs stand still from then
     * @param secret the colony doesn't know, and shows them as if nothing were wrong
     */
    public record Held(String reason, long since, boolean secret) {
        static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("reason").forGetter(Held::reason),
                Codec.LONG.fieldOf("since").forGetter(Held::since),
                Codec.BOOL.optionalFieldOf("secret", false).forGetter(Held::secret))
                .apply(i, Held::new));
    }

    /** Inventory slots: armour (head, chest, legs, feet), the tool hand, the off hand, then the pack. */
    public static final int HEAD = 0;
    public static final int CHEST = 1;
    public static final int LEGS = 2;
    public static final int FEET = 3;
    public static final int MAIN_HAND = 4;
    public static final int OFF_HAND = 5;
    public static final int PACK = 6;
    public static final int PACK_SIZE = 9;
    public static final int INVENTORY_SIZE = PACK + PACK_SIZE;

    public static final String FREE = "free";
    public static final String PRISONER = "prisoner";
    public static final String LABOUR = "labour";
    public static final String SLAVE = "slave";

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
            Life.CODEC.forGetter(c -> new Life(c.alive, c.died, c.cause)),
            Social.CODEC.forGetter(c -> new Social(c.traits, c.acclimation, c.status, c.statusUntil, c.loot)),
            ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("inventory", List.of()).forGetter(c -> c.inventory),
            Held.CODEC.optionalFieldOf("held").forGetter(c -> Optional.ofNullable(c.held)))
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
    public final List<ResourceLocation> traits;
    public double acclimation;
    /** free, prisoner, labour or slave ({@link Social}). */
    public String status;
    public long statusUntil;
    public final Map<ResourceLocation, Integer> loot;
    /** What they wear and carry, {@link #INVENTORY_SIZE} slots (empty stacks where nothing is). */
    public final List<ItemStack> inventory;
    /** Set while something outside the colony has them, else null ({@link Held}). */
    public Held held;
    /** Not saved: the mood worked out at the last step. */
    public transient double mood = 50;

    private Colonist(Who who, Map<String, Double> skills, Map<String, NeedState> needs, List<Memory> memories,
            double health, int starvation, long starvationSince, Optional<ResourceLocation> job, int home, String state,
            long stateUntil, double morality, Life life, Social social, List<ItemStack> inventory, Optional<Held> held) {
        this.held = held.orElse(null);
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
        this.alive = life.alive();
        this.died = life.died();
        this.cause = life.cause();
        this.traits = new ArrayList<>(social.traits());
        this.acclimation = social.acclimation();
        this.status = social.status();
        this.statusUntil = social.statusUntil();
        this.loot = new HashMap<>(social.loot());
        this.inventory = new ArrayList<>();
        for (int i = 0; i < INVENTORY_SIZE; i++) {
            this.inventory.add(i < inventory.size() ? inventory.get(i).copy() : ItemStack.EMPTY);
        }
    }

    public Colonist(Who who, Map<String, Double> skills, double morality) {
        this(who, skills, Map.of(), List.of(), 100, 0, 0, Optional.empty(), -1, "ok", 0, morality,
                new Life(true, 0, ""), new Social(List.of(), 0, FREE, 0, Map.of()), List.of(), Optional.empty());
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

    /** Alive and in the colony: not held somewhere ({@link Held}). */
    public boolean present() {
        return alive && held == null;
    }

    /** Their state as the colony sees it: "missing" once it knows that something has them. */
    public String shownState() {
        return held != null && !held.secret() ? "missing" : state;
    }

    public boolean working() {
        return present() && starvation < 3 && !state.equals("sick") && !state.equals("sulk") && !state.equals("wander")
                && !state.equals("away") && !status.equals(PRISONER);
    }

    public boolean is(String s) {
        return status.equals(s);
    }

    /** A trait-made factor (bigotry, acclimation, crime, corruptibility): the product over their traits. */
    public double trait(String key) {
        double m = 1;
        for (ResourceLocation t : traits) {
            var def = com.porcupinestudios.ringrealms.def.Defs.TRAITS.entries().get(t);
            if (def != null) {
                m *= def.modifiers().getOrDefault(key, 1.0);
            }
        }
        return m;
    }
}
