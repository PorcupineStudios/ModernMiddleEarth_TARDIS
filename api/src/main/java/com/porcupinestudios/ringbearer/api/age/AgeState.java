package com.porcupinestudios.ringbearer.api.age;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * What ages cannot work out from data and time (saved data {@code ringbearer_ages}, {@code dataVersion} 1): the story
 * events that began or closed an age (a few per world: each is one line) and the age each timeline was last announced
 * in. Every moment's age is computed from these and the data, so nothing is kept per tick.
 */
final class AgeState extends SavedData {
    static final String FILE = "ringbearer_ages";
    static final int DATA_VERSION = 1;

    /** A story event: an age began ({@code begin}) or closed at a game tick. */
    record Mark(long tick, ResourceLocation age, boolean begin) {
        static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("tick").forGetter(Mark::tick),
                ResourceLocation.CODEC.fieldOf("age").forGetter(Mark::age),
                Codec.BOOL.fieldOf("begin").forGetter(Mark::begin))
                .apply(i, Mark::new));
    }

    static final Factory<AgeState> FACTORY = new Factory<>(AgeState::new, AgeState::load, null);

    final List<Mark> marks = new ArrayList<>();
    /** Timeline -> the age last announced ("" = none). */
    final Map<ResourceLocation, String> announced = new HashMap<>();

    void mark(Mark m) {
        marks.add(m);
        marks.sort(java.util.Comparator.comparingLong(Mark::tick));
        setDirty();
    }

    void truncateAfter(long tick) {
        if (marks.removeIf(m -> m.tick() > tick)) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("dataVersion", DATA_VERSION);
        Mark.CODEC.listOf().encodeStart(NbtOps.INSTANCE, marks).result().ifPresent(t -> tag.put("marks", t));
        CompoundTag a = new CompoundTag();
        announced.forEach((k, v) -> a.putString(k.toString(), v));
        tag.put("announced", a);
        return tag;
    }

    static AgeState load(CompoundTag tag, HolderLookup.Provider registries) {
        AgeState s = new AgeState();
        // dataVersion 1 is the first format; later versions migrate here
        Mark.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("marks")).result().ifPresent(s.marks::addAll);
        CompoundTag a = tag.getCompound("announced");
        for (String k : a.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(k);
            if (id != null) {
                s.announced.put(id, a.getString(k));
            }
        }
        return s;
    }
}
