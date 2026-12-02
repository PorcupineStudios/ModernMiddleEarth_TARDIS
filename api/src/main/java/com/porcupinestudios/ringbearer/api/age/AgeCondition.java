package com.porcupinestudios.ringbearer.api.age;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.ConditionContext;
import com.porcupinestudios.ringbearer.api.condition.ConditionType;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * {@code {"type": "ringbearer_api:age", "age": "<id>"}}: true while it is that age (or a part of it) where the context
 * is: the player's moment and place when there is a player (a time traveller in the past is in the past's age), else
 * the level's present. {@code "or_later": true} also takes any age of the same timeline that began after it.
 */
public record AgeCondition(ResourceLocation age, boolean orLater) implements Condition {
    public static final MapCodec<AgeCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("age").forGetter(AgeCondition::age),
            com.mojang.serialization.Codec.BOOL.optionalFieldOf("or_later", false).forGetter(AgeCondition::orLater))
            .apply(i, AgeCondition::new));

    @Override
    public ConditionType<?> type() {
        return Conditions.AGE.get();
    }

    @Override
    public boolean test(ConditionContext context) {
        Optional<ResourceLocation> now = context.player().isPresent() ? Ages.of(context.player().get())
                : Ages.at(context.level().getServer(), context.level().dimension(),
                        context.level().getServer().overworld().getGameTime());
        if (now.isEmpty()) {
            return false;
        }
        if (Ages.within(now.get(), age)) {
            return true;
        }
        if (!orLater) {
            return false;
        }
        // later = it (or its outermost part) first began after the asked age first began, in the same timeline
        var server = context.level().getServer();
        Optional<Age> asked = Ages.age(age);
        List<ResourceLocation> chain = Ages.chain(now.get());
        var askedAt = Ages.firstBegan(server, age);
        var nowAt = Ages.firstBegan(server, chain.get(chain.size() - 1));
        return asked.isPresent() && askedAt.isPresent() && nowAt.isPresent()
                && Ages.age(now.get()).map(a -> a.timeline().equals(asked.get().timeline())).orElse(false)
                && nowAt.getAsLong() > askedAt.getAsLong();
    }
}
