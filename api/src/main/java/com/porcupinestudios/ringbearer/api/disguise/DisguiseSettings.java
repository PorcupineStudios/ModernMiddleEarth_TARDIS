package com.porcupinestudios.ringbearer.api.disguise;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.porcupinestudios.ringbearer.api.RingBearerApi;
import java.util.List;

/**
 * {@code data/<ns>/ringbearer/disguise/settings.json}, merged across mods.
 *
 * @param strip saved data that never shapes a look and is left out of a copy (where it is, what it remembers...)
 * @param maxBytes a copy bigger than this keeps only its type
 * @param perceptionTicks how often mobs near a disguised creature look it over; 0 turns it off
 * @param perceptionRange how far away they notice what it looks like
 * @param witnessRange a hunter this close that sees the change happen isn't fooled by it
 */
public record DisguiseSettings(List<String> strip, int maxBytes, int perceptionTicks, double perceptionRange,
        double witnessRange) {
    static final DisguiseSettings EMPTY = new DisguiseSettings(List.of(), 8192, 20, 16, 6);

    private static final Codec<DisguiseSettings> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().optionalFieldOf("strip", List.of()).forGetter(DisguiseSettings::strip),
            Codec.INT.optionalFieldOf("max_bytes", 8192).forGetter(DisguiseSettings::maxBytes),
            Codec.INT.optionalFieldOf("perception_ticks", 20).forGetter(DisguiseSettings::perceptionTicks),
            Codec.DOUBLE.optionalFieldOf("perception_range", 16.0).forGetter(DisguiseSettings::perceptionRange),
            Codec.DOUBLE.optionalFieldOf("witness_range", 6.0).forGetter(DisguiseSettings::witnessRange))
            .apply(i, DisguiseSettings::new));

    static DisguiseSettings read(JsonObject json) {
        return CODEC.parse(JsonOps.INSTANCE, json)
                .resultOrPartial(e -> RingBearerApi.LOG.error("[disguise] settings: {}", e)).orElse(EMPTY);
    }
}
