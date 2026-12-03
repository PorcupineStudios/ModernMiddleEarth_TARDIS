package com.porcupinestudios.ringrealms.state;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * A marked room: found by a room fill from its Room Marker.
 *
 * @param quality 0-100 from size (to a cap) and quality blocks (beauty for its residents' race comes on top)
 */
public record Room(int id, ResourceLocation type, BlockPos marker, BlockPos min, BlockPos max, int floor,
        List<BlockPos> beds, List<BlockPos> doors, double quality) {
    public static final Codec<Room> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(Room::id),
            ResourceLocation.CODEC.fieldOf("type").forGetter(Room::type),
            BlockPos.CODEC.fieldOf("marker").forGetter(Room::marker),
            BlockPos.CODEC.fieldOf("min").forGetter(Room::min),
            BlockPos.CODEC.fieldOf("max").forGetter(Room::max),
            Codec.INT.fieldOf("floor").forGetter(Room::floor),
            BlockPos.CODEC.listOf().optionalFieldOf("beds", List.of()).forGetter(Room::beds),
            BlockPos.CODEC.listOf().optionalFieldOf("doors", List.of()).forGetter(Room::doors),
            Codec.DOUBLE.optionalFieldOf("quality", 0.0).forGetter(Room::quality))
            .apply(i, Room::new));

    public BlockPos center() {
        return new BlockPos((min.getX() + max.getX()) / 2, min.getY(), (min.getZ() + max.getZ()) / 2);
    }
}
