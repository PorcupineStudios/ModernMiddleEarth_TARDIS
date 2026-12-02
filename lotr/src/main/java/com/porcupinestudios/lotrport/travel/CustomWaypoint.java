package com.porcupinestudios.lotrport.travel;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * A waypoint a player made where they stood (LOTR's custom waypoints). Immutable; kept in {@link CustomWaypoints}.
 *
 * @param id number unique among its owner's waypoints (LOTR's started at 20000; ours at 1)
 * @param name the name the player gave it
 * @param dimension where it is (Middle-earth)
 * @param pos the block the player stood on when making it; travel lands on the nearest safe spot in that column
 * @param sharedWith fellowships (social group ids) it is shared with; their members may use it once they have been
 *        near it
 */
public record CustomWaypoint(int id, String name, ResourceKey<Level> dimension, BlockPos pos, List<UUID> sharedWith) {
    public static final Codec<CustomWaypoint> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(CustomWaypoint::id),
            Codec.STRING.fieldOf("name").forGetter(CustomWaypoint::name),
            ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(CustomWaypoint::dimension),
            BlockPos.CODEC.fieldOf("pos").forGetter(CustomWaypoint::pos),
            UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("shared_with", List.of())
                    .forGetter(CustomWaypoint::sharedWith))
            .apply(i, CustomWaypoint::new));

    public CustomWaypoint {
        sharedWith = List.copyOf(sharedWith);
    }

    public CustomWaypoint renamed(String newName) {
        return new CustomWaypoint(id, newName, dimension, pos, sharedWith);
    }

    public CustomWaypoint withShared(UUID fellowship, boolean add) {
        List<UUID> next = new ArrayList<>(sharedWith);
        next.remove(fellowship);
        if (add) {
            next.add(fellowship);
        }
        return new CustomWaypoint(id, name, dimension, pos, next);
    }

    public CustomWaypoint withSharedOnly(List<UUID> keep) {
        return new CustomWaypoint(id, name, dimension, pos, keep);
    }
}
