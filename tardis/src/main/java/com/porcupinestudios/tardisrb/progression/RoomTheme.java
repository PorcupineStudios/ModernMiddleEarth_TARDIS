package com.porcupinestudios.tardisrb.progression;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What an interior theme builds rooms and corridors from ({@code tardis/theme/<id>.json}; Kayla 2026-12-17: "each theme
 * to have its own room and corridor theme ... some blocks be analogous with each other so its a simple 1 for 1 swap
 * rather than a complete custom design for each theme. with some overrides in place so we have the option to have
 * fully custom room themes"). Read by {@code interior/Themes}.
 * <ul>
 * <li>{@code blocks}: block slot -> block state ({@code "create:weathered_iron_block"},
 * {@code "minecraft:waxed_copper_bulb[lit=true]"}). The slots are the base theme's (tuning
 * {@code interior.base_theme}): every room template and the hull are built in the base theme's blocks, and each block
 * that fills a slot there is swapped for this theme's block of the same slot as it is placed, its properties (facing,
 * half, waterlogged) carried over where the new block has them and the state here doesn't set them.</li>
 * <li>{@code parent}: a theme whose slots, rooms and hull this one takes where it gives none.</li>
 * <li>{@code rooms}: room id -> a structure built for this theme, placed as it is (no swap): a fully custom room. It
 * must be the size of the room's own template, so rooms stay where they are when the theme changes.</li>
 * <li>{@code hull}: a whole hull (walls, floor, ceiling, lights, duct) used as given for this theme's corridors,
 * shells and ducts instead of swapping the base hull: fully custom corridors.</li>
 * </ul>
 */
public record RoomTheme(Optional<String> name, Optional<ResourceLocation> parent, Map<String, String> blocks,
        Map<ResourceLocation, ResourceLocation> rooms, Optional<Hull> hull) {
    public static final Codec<RoomTheme> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("name").forGetter(RoomTheme::name),
            ResourceLocation.CODEC.optionalFieldOf("parent").forGetter(RoomTheme::parent),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("blocks", Map.of())
                    .forGetter(RoomTheme::blocks),
            Codec.unboundedMap(ResourceLocation.CODEC, ResourceLocation.CODEC).optionalFieldOf("rooms", Map.of())
                    .forGetter(RoomTheme::rooms),
            Hull.CODEC.optionalFieldOf("hull").forGetter(RoomTheme::hull))
            .apply(i, RoomTheme::new));

    /** A theme that changes nothing (a missing theme reads as this). */
    public static final RoomTheme NONE = new RoomTheme(Optional.empty(), Optional.empty(), Map.of(), Map.of(),
            Optional.empty());
}
