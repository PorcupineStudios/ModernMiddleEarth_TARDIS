package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** A colony's research: points put into each project, the finished ones and the queue the scholars work through. */
public final class ResearchState {
    public static final Codec<ResearchState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("progress", Map.of())
                    .forGetter(r -> r.progress),
            ResourceLocation.CODEC.listOf().optionalFieldOf("done", List.of()).forGetter(r -> r.done),
            ResourceLocation.CODEC.listOf().optionalFieldOf("queue", List.of()).forGetter(r -> r.queue),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.DOUBLE).optionalFieldOf("item_carry", Map.of())
                    .forGetter(r -> r.itemCarry))
            .apply(i, ResearchState::new));

    public final Map<ResourceLocation, Double> progress;
    public final List<ResourceLocation> done;
    public final List<ResourceLocation> queue;
    /** Fractions of items owed for points already made (paid when they add up to a whole item). */
    public final Map<ResourceLocation, Double> itemCarry;

    public ResearchState(Map<ResourceLocation, Double> progress, List<ResourceLocation> done,
            List<ResourceLocation> queue, Map<ResourceLocation, Double> itemCarry) {
        this.progress = new HashMap<>(progress);
        this.done = new ArrayList<>(done);
        this.queue = new ArrayList<>(queue);
        this.itemCarry = new HashMap<>(itemCarry);
    }

    public ResearchState() {
        this(Map.of(), List.of(), List.of(), Map.of());
    }
}
