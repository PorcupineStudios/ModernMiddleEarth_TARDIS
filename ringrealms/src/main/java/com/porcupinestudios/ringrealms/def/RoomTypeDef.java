package com.porcupinestudios.ringrealms.def;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * A room type ({@code ringrealms/room/<id>.json}): a room marked with a Room Marker is measured by a room fill and
 * becomes the best fitting type whose requirements it meets (highest {@code rank}).
 *
 * @param name shown name
 * @param kind {@code home} (people sleep there), {@code work} (a job is worked there) or {@code common} (meals, leisure)
 * @param minFloor fewest floor cells
 * @param requires blocks (or {@code #tags}) and how many of each the room needs
 * @param rank which type wins when several fit (higher wins)
 * @param leisure for common rooms: recreation it gives a visitor an hour
 */
public record RoomTypeDef(String name, String kind, int minFloor, List<Requirement> requires, int rank, double leisure) {
    public static final Codec<RoomTypeDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(RoomTypeDef::name),
            Codec.STRING.optionalFieldOf("kind", "work").forGetter(RoomTypeDef::kind),
            Codec.INT.optionalFieldOf("min_floor", 4).forGetter(RoomTypeDef::minFloor),
            Requirement.CODEC.listOf().optionalFieldOf("requires", List.of()).forGetter(RoomTypeDef::requires),
            Codec.INT.optionalFieldOf("rank", 0).forGetter(RoomTypeDef::rank),
            Codec.DOUBLE.optionalFieldOf("leisure", 0.0).forGetter(RoomTypeDef::leisure))
            .apply(i, RoomTypeDef::new));

    /** {@code block} is a block id or {@code #tag}. */
    public record Requirement(String block, int count) {
        public static final Codec<Requirement> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("block").forGetter(Requirement::block),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Requirement::count))
                .apply(i, Requirement::new));

        public boolean isTag() {
            return block.startsWith("#");
        }

        public ResourceLocation id() {
            return ResourceLocation.parse(isTag() ? block.substring(1) : block);
        }
    }

    public boolean home() {
        return kind.equals("home");
    }
}
