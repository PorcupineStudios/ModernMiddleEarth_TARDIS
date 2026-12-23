package com.porcupinestudios.stormlight.radiant;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.BuiltinConditions;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.ringbearer.api.condition.ConditionType;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import com.porcupinestudios.stormlight.StormlightArchive;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Radiants' condition types in the shared registry, so quests, the story engine and Ideals ask the same questions:
 * {@code stormlight_archive:deed}, {@code :radiant}, {@code :standing}, {@code :spoken_truths}. All are false without a
 * player.
 */
public final class RadiantConditions {
    private static final DeferredRegister<ConditionType<?>> TYPES =
            DeferredRegister.create(Conditions.REGISTRY_KEY, StormlightArchive.MOD_ID);

    /** A deed done {@code count} times: since the last Ideal, or {@code ever}. */
    public record Deed(String deed, int count, boolean ever) implements Condition {
        static final MapCodec<Deed> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("deed").forGetter(Deed::deed),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Deed::count),
                Codec.BOOL.optionalFieldOf("ever", false).forGetter(Deed::ever)).apply(i, Deed::new));

        @Override
        public ConditionType<?> type() {
            return DEED.get();
        }

        @Override
        public boolean test(ConditionContext context) {
            return context.player().map(p -> Radiant.data(p).count(deed, ever) >= count).orElse(false);
        }
    }

    /** Bonded, to {@code order} if given, with the gifts of at least {@code ideal} working. */
    public record Bonded(Optional<ResourceLocation> order, int ideal) implements Condition {
        static final MapCodec<Bonded> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("order").forGetter(Bonded::order),
                Codec.INT.optionalFieldOf("ideal", 0).forGetter(Bonded::ideal)).apply(i, Bonded::new));

        @Override
        public ConditionType<?> type() {
            return RADIANT.get();
        }

        @Override
        public boolean test(ConditionContext context) {
            return context.player().map(p -> {
                ResourceLocation mine = Radiant.order(p);
                return mine != null && (order.isEmpty() || order.get().equals(mine)) && Radiant.ideal(p) >= ideal;
            }).orElse(false);
        }
    }

    /** Standing with a people of spren between {@code min} and {@code max}. */
    public record StandingIs(ResourceLocation people, int min, int max) implements Condition {
        static final MapCodec<StandingIs> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("people").forGetter(StandingIs::people),
                Codec.INT.optionalFieldOf("min", Standing.MIN).forGetter(StandingIs::min),
                Codec.INT.optionalFieldOf("max", Standing.MAX).forGetter(StandingIs::max)).apply(i, StandingIs::new));

        @Override
        public ConditionType<?> type() {
            return STANDING.get();
        }

        @Override
        public boolean test(ConditionContext context) {
            return context.player().map(p -> {
                int s = Standing.get(p, people);
                return s >= min && s <= max;
            }).orElse(false);
        }
    }

    /** At least this many failures owned up to, ever. */
    public record Truths(int count) implements Condition {
        static final MapCodec<Truths> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("count", 1).forGetter(Truths::count)).apply(i, Truths::new));

        @Override
        public ConditionType<?> type() {
            return TRUTHS.get();
        }

        @Override
        public boolean test(ConditionContext context) {
            return context.player().map(p -> Radiant.data(p).spokenTruths() >= count).orElse(false);
        }
    }

    static final DeferredHolder<ConditionType<?>, ConditionType<Deed>> DEED =
            TYPES.register("deed", () -> new ConditionType<>(Deed.CODEC));
    static final DeferredHolder<ConditionType<?>, ConditionType<Bonded>> RADIANT =
            TYPES.register("radiant", () -> new ConditionType<>(Bonded.CODEC));
    static final DeferredHolder<ConditionType<?>, ConditionType<StandingIs>> STANDING =
            TYPES.register("standing", () -> new ConditionType<>(StandingIs.CODEC));
    static final DeferredHolder<ConditionType<?>, ConditionType<Truths>> TRUTHS =
            TYPES.register("spoken_truths", () -> new ConditionType<>(Truths.CODEC));

    private RadiantConditions() {}

    static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    /** The deeds a condition asks for, however deep in alls and anys: what a quest shows as its progress. */
    static List<Deed> deeds(Condition condition) {
        List<Deed> out = new ArrayList<>();
        collect(condition, out);
        return out;
    }

    private static void collect(Condition c, List<Deed> out) {
        if (c instanceof Deed d) {
            out.add(d);
        } else if (c instanceof BuiltinConditions.All all) {
            all.conditions().forEach(x -> collect(x, out));
        } else if (c instanceof BuiltinConditions.Any any) {
            any.conditions().forEach(x -> collect(x, out));
        }
    }
}
