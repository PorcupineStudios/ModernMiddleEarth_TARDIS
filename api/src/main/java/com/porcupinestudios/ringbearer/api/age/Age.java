package com.porcupinestudios.ringbearer.api.age;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.condition.Condition;
import com.porcupinestudios.ringbearer.api.condition.Conditions;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

/**
 * One age of a timeline ({@code data/<ns>/ringbearer/ages/<id>.json}, reloads with {@code /reload}).
 *
 * <p>An age begins either at a time ({@code start}, in its timeline's time; before 0 is deep time, before the world's
 * first tick) or, with no {@code start}, when a story event begins it ({@link Ages#begin}: a quest, a boss falling, a
 * command). It lasts until a later age begins, or until {@code end}, after which its {@code parent} (if any) is the age
 * again. So "The Hundred Years' Winter" can be a part of "The Reign of the White Witch" and end when the Witch is beaten.
 *
 * <p>{@code traits} is open data for whatever later features want to know about an age (its sky, its peoples, which
 * structures stand, how rich the old ores are): each feature reads its own key with {@link #trait} and its own codec,
 * so adding a feature never changes this file.
 *
 * @param timeline the timeline it belongs to
 * @param name English name, until the lang file has {@code age.<ns>.<path>}
 * @param start when it begins, in timeline ticks; empty = begun by a story event
 * @param end when it ends, in timeline ticks (exclusive); empty = until a later age begins
 * @param parent the age it is a part of
 * @param order which of two ages beginning at the same time wins (higher)
 * @param announce tell the players in its dimensions when it begins
 * @param reachable who may travel into it (time travel reads this; default: anyone)
 * @param traits open data by feature id
 */
public record Age(ResourceLocation timeline, String name, OptionalLong start, OptionalLong end,
        Optional<ResourceLocation> parent, int order, boolean announce, Optional<Condition> reachable,
        Map<ResourceLocation, JsonElement> traits) {
    private static final Codec<OptionalLong> OPTIONAL_LONG = Codec.LONG.xmap(OptionalLong::of, OptionalLong::getAsLong);

    // lazy: the condition registry exists only in a running game (unit tests make ages without it)
    public static final Codec<Age> CODEC = Codec.lazyInitialized(() -> RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("timeline").forGetter(Age::timeline),
            Codec.STRING.optionalFieldOf("name", "").forGetter(Age::name),
            OPTIONAL_LONG.optionalFieldOf("start", OptionalLong.empty()).forGetter(Age::start),
            OPTIONAL_LONG.optionalFieldOf("end", OptionalLong.empty()).forGetter(Age::end),
            ResourceLocation.CODEC.optionalFieldOf("parent").forGetter(Age::parent),
            Codec.INT.optionalFieldOf("order", 0).forGetter(Age::order),
            Codec.BOOL.optionalFieldOf("announce", true).forGetter(Age::announce),
            Conditions.CODEC.optionalFieldOf("reachable").forGetter(Age::reachable),
            Codec.unboundedMap(ResourceLocation.CODEC, ExtraCodecs.JSON).optionalFieldOf("traits", Map.of())
                    .forGetter(Age::traits))
            .apply(i, Age::new)));

    /** Whether it begins at a time (else a story event begins it). */
    public boolean timed() {
        return start.isPresent();
    }

    /** A feature's data about this age, read with that feature's codec; empty when absent or unreadable. */
    public <T> Optional<T> trait(ResourceLocation feature, Codec<T> codec) {
        JsonElement json = traits.get(feature);
        return json == null ? Optional.empty() : codec.parse(JsonOps.INSTANCE, json).result();
    }

    public static Component name(ResourceLocation id, Age age) {
        return Component.translatableWithFallback("age." + id.getNamespace() + "." + id.getPath(),
                age.name().isEmpty() ? id.getPath() : age.name());
    }
}
