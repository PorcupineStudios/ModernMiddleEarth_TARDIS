package com.porcupinestudios.ringrealms.rules;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToDoubleFunction;
import net.minecraft.util.RandomSource;

/**
 * Weighted picks. Recruitment rolls twice: the race first (each race's weight times the colony's biases), then the
 * subrace among that race's subraces. A race with ten subraces is still one entry in the first roll.
 */
public final class WeightedRoll {
    private WeightedRoll() {}

    public static <T> Optional<T> pick(List<T> options, ToDoubleFunction<T> weight, RandomSource random) {
        double total = 0;
        for (T o : options) {
            total += Math.max(0, weight.applyAsDouble(o));
        }
        if (total <= 0) {
            return Optional.empty();
        }
        double r = random.nextDouble() * total;
        for (T o : options) {
            r -= Math.max(0, weight.applyAsDouble(o));
            if (r < 0) {
                return Optional.of(o);
            }
        }
        return Optional.of(options.get(options.size() - 1));
    }

    /** The two-step roll: a race by weight, then one of its subraces by weight (none if it has none). */
    public static <R, S> Optional<Map.Entry<R, Optional<S>>> raceThenSubrace(List<R> races, ToDoubleFunction<R> raceWeight,
            java.util.function.Function<R, List<S>> subraces, ToDoubleFunction<S> subraceWeight, RandomSource random) {
        return pick(races, raceWeight, random).map(r -> Map.entry(r, pick(subraces.apply(r), subraceWeight, random)));
    }
}
