package com.porcupinestudios.ringbearer.api.age;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One world's history ({@code data/<ns>/ringbearer/timelines/<id>.json}, reloads with {@code /reload}): the dimensions
 * that share it and how its time runs. Ages ({@link Age}) belong to a timeline.
 *
 * @param name English name, until the lang file has {@code timeline.<ns>.<path>}
 * @param dimensions the dimensions in this history (a past world of one counts too)
 * @param fallback this timeline also covers every dimension no other timeline lists
 * @param rate timeline ticks per game tick (2 = time there runs twice as fast)
 * @param offset the timeline's time at game tick 0 (a world that starts in its 1000th year)
 * @param yearTicks timeline ticks in one of its years, for "year N of the age"; 0 shows no years
 */
public record Timeline(String name, List<ResourceLocation> dimensions, boolean fallback, double rate, long offset,
        long yearTicks) {
    public static final Codec<Timeline> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name", "").forGetter(Timeline::name),
            ResourceLocation.CODEC.listOf().optionalFieldOf("dimensions", List.of()).forGetter(Timeline::dimensions),
            Codec.BOOL.optionalFieldOf("fallback", false).forGetter(Timeline::fallback),
            Codec.doubleRange(1e-9, 1e9).optionalFieldOf("rate", 1.0).forGetter(Timeline::rate),
            Codec.LONG.optionalFieldOf("offset", 0L).forGetter(Timeline::offset),
            Codec.LONG.optionalFieldOf("year_ticks", 0L).forGetter(Timeline::yearTicks))
            .apply(i, Timeline::new));

    public TimelineClock linearClock() {
        return new TimelineClock.Linear(rate, offset);
    }

    public static Component name(ResourceLocation id, Timeline t) {
        return Component.translatableWithFallback("timeline." + id.getNamespace() + "." + id.getPath(),
                t.name().isEmpty() ? id.getPath() : t.name());
    }
}
