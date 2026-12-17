package com.porcupinestudios.ringrealms.sim;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.ringbearer.api.condition.ConditionType;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import com.porcupinestudios.ringrealms.RingRealms;
import com.porcupinestudios.ringrealms.state.Colonies;
import com.porcupinestudios.ringrealms.state.Colony;
import com.porcupinestudios.ringrealms.def.Defs;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Colony conditions for the shared condition registry (research milestones, and anything else that asks about a
 * colony). The colony is the one in {@code extra.ringrealms}, else the nearest one to the player.
 */
public final class ColonyConditions {
    private static final DeferredRegister<ConditionType<?>> TYPES =
            DeferredRegister.create(Conditions.REGISTRY_KEY, RingRealms.MOD_ID);

    public static final DeferredHolder<ConditionType<?>, ConditionType<ColonyLevel>> COLONY_LEVEL =
            TYPES.register("colony_level", () -> new ConditionType<>(ColonyLevel.CODEC));
    public static final DeferredHolder<ConditionType<?>, ConditionType<Population>> POPULATION =
            TYPES.register("population", () -> new ConditionType<>(Population.CODEC));
    public static final DeferredHolder<ConditionType<?>, ConditionType<ResearchDone>> RESEARCH_DONE =
            TYPES.register("research_done", () -> new ConditionType<>(ResearchDone.CODEC));

    public static final DeferredHolder<ConditionType<?>, ConditionType<HasBuilding>> HAS_BUILDING =
            TYPES.register("has_building", () -> new ConditionType<>(HasBuilding.CODEC));
    public static final DeferredHolder<ConditionType<?>, ConditionType<BedsForAll>> BEDS_FOR_ALL =
            TYPES.register("beds_for_all", () -> new ConditionType<>(BedsForAll.CODEC));
    public static final DeferredHolder<ConditionType<?>, ConditionType<JobHeld>> JOB_HELD =
            TYPES.register("job_held", () -> new ConditionType<>(JobHeld.CODEC));
    public static final DeferredHolder<ConditionType<?>, ConditionType<FoodDays>> FOOD_DAYS =
            TYPES.register("food_days", () -> new ConditionType<>(FoodDays.CODEC));
    public static final DeferredHolder<ConditionType<?>, ConditionType<Researching>> RESEARCHING =
            TYPES.register("researching", () -> new ConditionType<>(Researching.CODEC));
    public static final DeferredHolder<ConditionType<?>, ConditionType<HasPolicy>> HAS_POLICY =
            TYPES.register("has_policy", () -> new ConditionType<>(HasPolicy.CODEC));

    private ColonyConditions() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    static Optional<Colony> colony(ConditionContext ctx) {
        if (ctx.extra().get(RingRealms.MOD_ID) instanceof Colony c) {
            return Optional.of(c);
        }
        return ctx.player().flatMap(p -> Colonies.get(ctx.level().getServer()).near(ctx.level().dimension(),
                p.blockPosition(), Defs.settings().sim().colonyRadius()));
    }

    /** {@code {"type": "ringrealms:colony_level", "min": 2}}. */
    public record ColonyLevel(int min) implements Condition {
        static final MapCodec<ColonyLevel> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("min").forGetter(ColonyLevel::min)).apply(i, ColonyLevel::new));

        @Override
        public ConditionType<?> type() {
            return COLONY_LEVEL.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> c.level >= min).orElse(false);
        }
    }

    /** {@code {"type": "ringrealms:population", "min": 15}}: living colonists. */
    public record Population(int min) implements Condition {
        static final MapCodec<Population> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("min").forGetter(Population::min)).apply(i, Population::new));

        @Override
        public ConditionType<?> type() {
            return POPULATION.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> c.living().size() >= min).orElse(false);
        }
    }

    /** {@code {"type": "ringrealms:research_done", "research": "ringrealms:letters"}}. */
    public record ResearchDone(ResourceLocation research) implements Condition {
        static final MapCodec<ResearchDone> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("research").forGetter(ResearchDone::research))
                .apply(i, ResearchDone::new));

        @Override
        public ConditionType<?> type() {
            return RESEARCH_DONE.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> c.research.done.contains(research)).orElse(false);
        }
    }

    /**
     * {@code {"type": "ringrealms:has_building", "types": ["room:ringrealms:house", "site:ringrealms:farm"],
     * "count": 1}}: buildings of any of these types, registered, in use and not needing mending.
     */
    public record HasBuilding(java.util.List<String> types, int count) implements Condition {
        static final MapCodec<HasBuilding> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.listOf().fieldOf("types").forGetter(HasBuilding::types),
                Codec.INT.optionalFieldOf("count", 1).forGetter(HasBuilding::count)).apply(i, HasBuilding::new));

        @Override
        public ConditionType<?> type() {
            return HAS_BUILDING.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> c.openRooms().stream()
                    .filter(r -> types.contains(BuildingTypes.key(true, r.type()))).count()
                    + c.openSites().stream().filter(s -> types.contains(BuildingTypes.key(false, s.type))).count()
                    >= count).orElse(false);
        }
    }

    /** {@code {"type": "ringrealms:beds_for_all"}}: a bed in a home for every living colonist. */
    public record BedsForAll() implements Condition {
        static final MapCodec<BedsForAll> CODEC = MapCodec.unit(BedsForAll::new);

        @Override
        public ConditionType<?> type() {
            return BEDS_FOR_ALL.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> !c.living().isEmpty() && Assign.beds(c) >= c.living().size()).orElse(false);
        }
    }

    /** {@code {"type": "ringrealms:job_held", "job": "ringrealms:farmer", "count": 1}}: colonists doing that job. */
    public record JobHeld(ResourceLocation job, int count) implements Condition {
        static final MapCodec<JobHeld> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("job").forGetter(JobHeld::job),
                Codec.INT.optionalFieldOf("count", 1).forGetter(JobHeld::count)).apply(i, JobHeld::new));

        @Override
        public ConditionType<?> type() {
            return JOB_HELD.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> c.living().stream().filter(p -> job.equals(p.job)).count() >= count)
                    .orElse(false);
        }
    }

    /** {@code {"type": "ringrealms:food_days", "min": 3}}: days the stores' food feeds everyone. */
    public record FoodDays(double min) implements Condition {
        static final MapCodec<FoodDays> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.DOUBLE.fieldOf("min").forGetter(FoodDays::min)).apply(i, FoodDays::new));

        @Override
        public ConditionType<?> type() {
            return FOOD_DAYS.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> ColonySim.foodPoints(c) / Math.max(1, ColonySim.foodPerDay(c)) >= min)
                    .orElse(false);
        }
    }

    /** {@code {"type": "ringrealms:researching"}}: a research project queued or finished. */
    public record Researching() implements Condition {
        static final MapCodec<Researching> CODEC = MapCodec.unit(Researching::new);

        @Override
        public ConditionType<?> type() {
            return RESEARCHING.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> !c.research.queue.isEmpty() || !c.research.done.isEmpty()).orElse(false);
        }
    }

    /** {@code {"type": "ringrealms:has_policy", "count": 1}}: policies in force. */
    public record HasPolicy(int count) implements Condition {
        static final MapCodec<HasPolicy> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("count", 1).forGetter(HasPolicy::count)).apply(i, HasPolicy::new));

        @Override
        public ConditionType<?> type() {
            return HAS_POLICY.get();
        }

        @Override
        public boolean test(ConditionContext ctx) {
            return colony(ctx).map(c -> c.policies.size() >= count).orElse(false);
        }
    }
}
