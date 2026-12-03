package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * A settlement level ({@code ringrealms/level/<id>.json}). Every level runs the same systems; a level only unlocks
 * things: policy complexity and points, rule blocks, (later) buildings and research.
 *
 * @param level its number (1 = just founded)
 * @param name shown name ("Hamlet")
 * @param population fewest living colonists
 * @param rooms fewest rooms of each type (room type id -> count)
 * @param complexity how much policy complexity the colony can hold
 * @param points policy points it starts with (good policies cost points, bad ones give them)
 */
public record LevelDef(int level, String name, int population, Map<ResourceLocation, Integer> rooms, int complexity,
        int points) {
    public static final Codec<LevelDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("level").forGetter(LevelDef::level),
            Codec.STRING.fieldOf("name").forGetter(LevelDef::name),
            Codec.INT.optionalFieldOf("population", 0).forGetter(LevelDef::population),
            Codec.unboundedMap(ResourceLocation.CODEC, Codec.INT).optionalFieldOf("rooms", Map.of())
                    .forGetter(LevelDef::rooms),
            Codec.INT.fieldOf("complexity").forGetter(LevelDef::complexity),
            Codec.INT.fieldOf("points").forGetter(LevelDef::points))
            .apply(i, LevelDef::new));
}
